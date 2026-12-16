package com.pickle.memowidget.data

import com.pickle.memowidget.model.MemoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object DriveWebhookClient {

    suspend fun testConnection(webhookUrl: String, secret: String): Result<String> = withContext(Dispatchers.IO) {
        if (webhookUrl.isBlank() || secret.isBlank()) {
            return@withContext Result.failure(IllegalStateException("웹훅 URL과 시크릿 토큰을 입력해 주세요."))
        }
        try {
            val sep = if (webhookUrl.contains("?")) "&" else "?"
            val encoded = URLEncoder.encode(secret.trim(), "UTF-8")
            val body = httpGetFollowRedirects("${webhookUrl.trim()}${sep}secret=$encoded")
            val json = JSONObject(body)
            if (json.optBoolean("ok", false) && json.optBoolean("authorized", false)) {
                Result.success("연결 성공 (${json.optString("serverTime", "OK")})")
            } else {
                Result.failure(RuntimeException("인증 실패: ${json.optString("error", body)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertMemo(webhookUrl: String, secret: String, memo: MemoItem): Result<Unit> {
        val payload = JSONObject().apply {
            put("secret", secret.trim())
            put("source", "android")
            put("action", "upsert")
            put("category", MemoRepository.GEM_WORK_CATEGORY)
            put("memo", memoToWebhookJson(memo))
        }
        return postPayload(webhookUrl, payload)
    }

    suspend fun deleteMemo(webhookUrl: String, secret: String, memoId: String): Result<Unit> {
        val payload = JSONObject().apply {
            put("secret", secret.trim())
            put("source", "android")
            put("action", "delete")
            put("category", MemoRepository.GEM_WORK_CATEGORY)
            put("memoId", memoId)
        }
        return postPayload(webhookUrl, payload)
    }

    suspend fun syncAll(
        webhookUrl: String,
        secret: String,
        memos: List<MemoItem>,
        deletedIds: List<String> = emptyList(),
        replaceAll: Boolean = false
    ): Result<Unit> {
        val arr = JSONArray()
        memos.forEach { arr.put(memoToWebhookJson(it)) }
        val delArr = JSONArray()
        deletedIds.forEach { delArr.put(it) }

        val payload = JSONObject().apply {
            put("secret", secret.trim())
            put("source", "android")
            put("action", "sync_all")
            put("category", MemoRepository.GEM_WORK_CATEGORY)
            put("replaceAll", replaceAll)
            put("memos", arr)
            put("deletedIds", delArr)
        }
        return postPayload(webhookUrl, payload)
    }

    private fun memoToWebhookJson(memo: MemoItem): JSONObject = JSONObject().apply {
        put("id", memo.id)
        put("content", memo.content)
        put("dateIso", memo.dateIso)
        put("timeText", memo.timeText)
        put("repeatRule", memo.repeatRule)
        put("createdAtIso", memo.createdAtIso)
        put("updatedAtIso", memo.updatedAtIso)
        put("completedAtIso", memo.completedAtIso ?: "")
        put("isStarred", memo.isStarred)
        put("isDone", memo.isDone)
        put("isDeleted", memo.isDeleted)
        put("subItems", JSONArray().apply {
            memo.subItems.forEach { put(it.toJson()) }
        })
    }

    private suspend fun postPayload(webhookUrl: String, payload: JSONObject): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (webhookUrl.isBlank() || payload.optString("secret").isBlank()) {
                return@withContext Result.failure(IllegalStateException("드라이브 웹훅 설정이 비어 있습니다."))
            }

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(webhookUrl.trim()).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload.toString())
                    writer.flush()
                }

                val code = conn.responseCode
                val body = if (code in 301..303) {
                    val redirectUrl = conn.getHeaderField("Location")
                        ?: return@withContext Result.failure(RuntimeException("GAS 리다이렉트 URL 누락"))
                    httpGetFollowRedirects(redirectUrl)
                } else {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.let { s ->
                        BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
                    } ?: ""
                }

                if (body.isBlank()) {
                    return@withContext Result.failure(RuntimeException("GAS 응답이 비어 있습니다 (HTTP $code)"))
                }

                val json = JSONObject(body)
                if (json.optBoolean("ok", false)) {
                    Result.success(Unit)
                } else {
                    Result.failure(RuntimeException("GAS 오류: ${json.optString("error", body)}"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                conn?.disconnect()
            }
        }

    private fun httpGetFollowRedirects(urlStr: String, maxHops: Int = 5): String {
        var currentUrl = urlStr
        repeat(maxHops) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 15_000
                }
                val code = conn.responseCode
                if (code in 301..303) {
                    currentUrl = conn.getHeaderField("Location")
                        ?: throw RuntimeException("리다이렉트 Location 누락")
                } else {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    return stream?.let { s ->
                        BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
                    } ?: throw RuntimeException("HTTP $code 응답 본문 없음")
                }
            } finally {
                conn?.disconnect()
            }
        }
        throw RuntimeException("리다이렉트 횟수 초과")
    }
}
