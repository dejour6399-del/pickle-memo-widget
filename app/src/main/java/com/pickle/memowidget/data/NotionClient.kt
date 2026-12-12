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
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object NotionClient {

    private const val NOTION_VERSION = "2022-06-28"

    suspend fun createMemoPage(
        token: String,
        databaseId: String,
        memo: MemoItem
    ): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank() || databaseId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("노션 토큰 또는 DB ID가 설정되지 않았습니다."))
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://api.notion.com/v1/pages")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Notion-Version", NOTION_VERSION)
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val titleText = if (memo.isStarred) "★ ${memo.content}" else memo.content
            val safeDate = memo.dateIso.ifBlank {
                LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            }

            val payload = JSONObject().apply {
                put("parent", JSONObject().put("database_id", databaseId))
                put("properties", JSONObject().apply {
                    put("Name", JSONObject().put("title", JSONArray().put(
                        JSONObject().put("text", JSONObject().put("content", titleText))
                    )))
                    put("Date", JSONObject().put("date", JSONObject().put("start", safeDate)))
                    put("Category", JSONObject().put("select", JSONObject().put("name", memo.category)))
                    put("Done", JSONObject().put("checkbox", memo.isDone))
                })

                if (memo.subItems.isNotEmpty()) {
                    val children = JSONArray()
                    memo.subItems.forEach { sub ->
                        children.put(JSONObject().apply {
                            put("object", "block")
                            put("type", "to_do")
                            put("to_do", JSONObject().apply {
                                put("checked", sub.isDone)
                                put("rich_text", JSONArray().put(
                                    JSONObject().apply {
                                        put("type", "text")
                                        put("text", JSONObject().put("content", sub.text))
                                    }
                                ))
                            })
                        })
                    }
                    put("children", children)
                }
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

            if (code in 200..299) {
                val pageId = JSONObject(body).optString("id", "synced")
                Result.success(pageId)
            } else {
                Result.failure(RuntimeException("Notion API 오류 ($code): $body"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }
}
