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
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object NotionClient {

    /** 노션 동기화 기능 스위치 (끄면 UI·동기화 모두 건너뛴다). */
    const val ENABLED = true
    const val NOTION_VERSION = "2025-09-03"
    const val DEFAULT_WORK_DATABASE_ID = "7cf69dccc5a242e18b9a5b6d38acd1f6"
    const val DEFAULT_WORK_DATA_SOURCE_ID = "fd1c4b02-dbe6-44e8-a94d-1fc5686b45fc"

    // 계약서 1장 공유 업무 관리 DB 정확한 속성명 (' Task' 앞 공백 1칸 필수)
    const val PROP_TITLE = " Task"
    const val PROP_STATUS = "상태"
    const val PROP_FIELD = "분야"
    const val PROP_ASSIGNEE = "맡을 AI"
    const val PROP_WORK_AI = "작업 AI"
    const val PROP_SUMMARY = "핵심 정리"
    const val PROP_TODO = "진행할 일"
    const val PROP_URL = "URL"
    const val PROP_SOURCE = "유입 출처"
    const val PROP_WIDGET_UUID = "위젯 UUID"
    const val PROP_TASK_TYPE = "작업 유형"

    data class RoutingClassification(
        val brand: String,
        val notionField: String,
        val taskType: String,
        val assignee: String,
        val isAmbiguous: Boolean,
        val statusList: List<String>
    )

    data class NotionSyncResult(
        val pageId: String,
        val lastEditedTime: String?,
        val created: Boolean,
        val duplicateMatched: Boolean,
        val classification: RoutingClassification,
        val contentHash: String
    )

    data class NotionPullResult(
        val memo: MemoItem,
        val updatedFromRemote: Boolean,
        val conflictDetected: Boolean,
        val needsPush: Boolean
    )

    /**
     * 브랜드 자동 태깅(드쥬르/영일/공통), 작업 유형(콘텐츠기획/릴스/블로그/리뷰/캐러셀/현장업로드/일반업무),
     * 담당 AI(설탕이/소금이/후니훈/미니미) 및 모호한 입력 안전 접수(미니미 + 대기)를 결정한다.
     */
    fun classifyMemo(memo: MemoItem): RoutingClassification {
        val text = (memo.content + " " + memo.subItems.joinToString(" ") { it.text } + " " + memo.category).lowercase()

        val detectedBrand = when {
            memo.brand == MemoItem.BRAND_YEONGIL || containsAny(
                text,
                "영일", "크레인", "완도", "현장", "작업확인서", "스카이", "사다리차", "yeongil", "crane"
            ) -> MemoItem.BRAND_YEONGIL
            memo.brand == MemoItem.BRAND_DEJOUR || containsAny(
                text,
                "드쥬르", "왁싱", "브라질리언", "슈가링", "시술", "예약", "고객", "피부", "dejour", "1stwaxing"
            ) -> MemoItem.BRAND_DEJOUR
            else -> MemoItem.BRAND_COMMON
        }

        val detectedTaskType = when {
            containsAny(text, "현장업로드", "현장사진", "작업확인서", "현장 기록") -> MemoItem.TASK_TYPE_SITE_UPLOAD
            containsAny(text, "릴스", "쇼츠", "영상편집", "영상 편집", "동영상") -> MemoItem.TASK_TYPE_REELS
            containsAny(text, "블로그", "포스팅", "원고") -> MemoItem.TASK_TYPE_BLOG
            containsAny(text, "리뷰", "후기") -> MemoItem.TASK_TYPE_REVIEW
            containsAny(text, "캐러셀", "카드뉴스", "썸네일") -> MemoItem.TASK_TYPE_CAROUSEL
            memo.category == "아이디어" || containsAny(
                text,
                "콘텐츠기획", "콘텐츠 기획", "기획", "아이디어", "소재", "주제", "카피", "스토리"
            ) -> MemoItem.TASK_TYPE_CONTENT_PLAN
            else -> MemoItem.TASK_TYPE_GENERAL
        }

        val notionField = when {
            detectedBrand == MemoItem.BRAND_YEONGIL -> "완도영일크레인"
            detectedTaskType == MemoItem.TASK_TYPE_BLOG -> "블로그"
            detectedBrand == MemoItem.BRAND_DEJOUR -> "드쥬르왁싱"
            detectedTaskType == MemoItem.TASK_TYPE_REELS -> "영상"
            containsAny(text, "자동화", "ai", "노션", "위젯", "스킬", "깃허브", "설정") -> "AI·자동화 설정"
            containsAny(text, "유튜브", "youtube") -> "Youtube"
            else -> "개인업무"
        }

        val (assignee, isAmbiguous) = when {
            containsAny(text, "예약", "문의", "고객", "상담", "응대", "리마인드", "노쇼") -> "설탕이" to false
            containsAny(text, "이미지", "사진", "썸네일", "캐러셀", "모자이크", "디자인", "배너", "카드뉴스") -> "소금이" to false
            containsAny(text, "영상", "릴스", "쇼츠", "크레인", "현장", "촬영", "편집", "작업확인서") -> "후니훈" to false
            detectedTaskType == MemoItem.TASK_TYPE_CONTENT_PLAN -> "미니미" to true
            containsAny(text, "정리", "점검", "세무", "영수증", "결제", "발주", "구매", "청소", "세척", "관리") -> "미니미" to false
            else -> "미니미" to true // 모호한 입력 → 미니미 + 대기(검수대기) 안전 접수
        }

        val statuses = mutableListOf<String>()
        if (memo.isDone) {
            statuses.add("완료")
        } else if (isAmbiguous) {
            statuses.add("대기")
        } else {
            statuses.add("수집")
        }
        if (memo.isStarred) {
            statuses.add("중요")
        }

        return RoutingClassification(
            brand = detectedBrand,
            notionField = notionField,
            taskType = detectedTaskType,
            assignee = assignee,
            isAmbiguous = isAmbiguous,
            statusList = statuses.distinct()
        )
    }

    /**
     * 하위 호환 진입점: 내부적으로 upsertMemoPage를 호출해 페이지 ID를 반환한다.
     */
    suspend fun createMemoPage(
        token: String,
        databaseId: String,
        memo: MemoItem
    ): Result<String> = withContext(Dispatchers.IO) {
        if (memo.category == AccountVault.ACCOUNT_CATEGORY) return@withContext Result.failure(SecurityException("계정 카테고리는 노션 동기화 대상이 아닙니다."))
        upsertMemoPage(token = token, dataSourceId = resolveDataSourceId(databaseId), memo = memo)
            .map { it.pageId }
    }

    /**
     * 양방향 Upsert(Push):
     * 1) 계정 카테고리 최상단 이중 차단 가드
     * 2) 생성 전 위젯 UUID(client_uuid) + URL/첨부 해시로 POST /v1/data_sources/{id}/query 조회
     * 3) 존재 시 PATCH /v1/pages/{pageId}, 미존재 시 POST /v1/pages 생성
     */
    suspend fun upsertMemoPage(
        token: String,
        dataSourceId: String = DEFAULT_WORK_DATA_SOURCE_ID,
        memo: MemoItem
    ): Result<NotionSyncResult> = withContext(Dispatchers.IO) {
        if (memo.category == AccountVault.ACCOUNT_CATEGORY) return@withContext Result.failure(SecurityException("계정 카테고리는 노션 동기화 대상이 아닙니다."))

        val dsId = resolveDataSourceId(dataSourceId)
        if (token.isBlank() || dsId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("노션 토큰 또는 Data Source ID가 설정되지 않았습니다."))
        }

        try {
            val clientUuid = memo.clientUuid.ifBlank { memo.id }
            val contentHash = memo.contentHash.ifBlank { memo.computeContentHash() }
            val classification = classifyMemo(memo)
            val extractedUrl = memo.extractFirstUrl()

            // 1) 이미 pageId가 있으면 우선 사용, 없으면 위젯 UUID로 data_source 조회
            var existingPageId = memo.notionPageId?.takeIf { it.isNotBlank() }
            var duplicateMatched = false

            if (existingPageId == null) {
                existingPageId = queryPageByWidgetUuid(token, dsId, clientUuid)
                if (existingPageId != null) {
                    duplicateMatched = true
                }
            }

            // 2) URL 또는 첨부/본문 해시 중복 차단 조회
            if (existingPageId == null && (!extractedUrl.isNullOrBlank() || memo.photoPaths.isNotEmpty())) {
                existingPageId = queryPageByUrlOrHash(token, dsId, extractedUrl, contentHash)
                if (existingPageId != null) {
                    duplicateMatched = true
                }
            }

            val properties = buildWorkProperties(memo, clientUuid, contentHash, classification, extractedUrl)

            if (existingPageId != null) {
                val patchBody = JSONObject().put("properties", properties)
                val response = requestJson("PATCH", "https://api.notion.com/v1/pages/$existingPageId", token, patchBody)
                val pageId = response.optString("id", existingPageId)
                val lastEdited = response.optString("last_edited_time", "").ifBlank { null }
                Result.success(
                    NotionSyncResult(
                        pageId = pageId,
                        lastEditedTime = lastEdited,
                        created = false,
                        duplicateMatched = duplicateMatched,
                        classification = classification,
                        contentHash = contentHash
                    )
                )
            } else {
                val createBody = JSONObject().apply {
                    put(
                        "parent",
                        JSONObject().apply {
                            put("type", "data_source_id")
                            put("data_source_id", dsId)
                        }
                    )
                    put("properties", properties)
                    if (memo.subItems.isNotEmpty()) {
                        put("children", buildTodoChildren(memo))
                    }
                }
                val response = requestJson("POST", "https://api.notion.com/v1/pages", token, createBody)
                val pageId = response.optString("id", "")
                val lastEdited = response.optString("last_edited_time", "").ifBlank { null }
                Result.success(
                    NotionSyncResult(
                        pageId = pageId,
                        lastEditedTime = lastEdited,
                        created = true,
                        duplicateMatched = false,
                        classification = classification,
                        contentHash = contentHash
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pull + Conflict 감지:
     * notionPageId 기준 GET /v1/pages/{pageId} 조회 후 last_edited_time 비교.
     * 양쪽 동시 수정 시 자동 덮어쓰기 금지 → hasConflict = true 마킹.
     */
    suspend fun pullMemoUpdate(
        token: String,
        memo: MemoItem
    ): Result<NotionPullResult> = withContext(Dispatchers.IO) {
        if (memo.category == AccountVault.ACCOUNT_CATEGORY) return@withContext Result.failure(SecurityException("계정 카테고리는 노션 동기화 대상이 아닙니다."))

        val pageId = memo.notionPageId?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("동기화된 notionPageId가 없습니다."))
        if (token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("노션 토큰이 설정되지 않았습니다."))
        }

        try {
            val page = requestJson("GET", "https://api.notion.com/v1/pages/$pageId", token, null)
            val remoteEdited = page.optString("last_edited_time", "").ifBlank { null }
            val props = page.optJSONObject("properties") ?: JSONObject()

            val remoteTitleRaw = extractTitleText(props.optJSONObject(PROP_TITLE))
            val remoteStarred = remoteTitleRaw.startsWith("★ ") || hasMultiSelectValue(props.optJSONObject(PROP_STATUS), "중요")
            val remoteTitle = remoteTitleRaw.removePrefix("★ ").trim().ifBlank { memo.content }
            val remoteDone = hasMultiSelectValue(props.optJSONObject(PROP_STATUS), "완료")
            val remoteField = props.optJSONObject(PROP_FIELD)?.optJSONObject("select")?.optString("name", "").orEmpty()
            val remoteTaskType = props.optJSONObject(PROP_TASK_TYPE)?.optJSONObject("select")?.optString("name", "").orEmpty()

            val baseline = parseInstantSafe(memo.notionLastEditedTime)
            val remoteInstant = parseInstantSafe(remoteEdited)
            val localInstant = parseInstantSafe(memo.updatedAtIso)

            val remoteChanged = baseline != null && remoteInstant != null && remoteInstant.isAfter(baseline)
            val localChanged = baseline != null && localInstant != null && localInstant.isAfter(baseline)
            val contentDiffers = (remoteTitle != memo.content) || (remoteDone != memo.isDone) || (remoteStarred != memo.isStarred)

            if (remoteChanged && localChanged && contentDiffers) {
                // 양쪽 동시 수정 → 자동 덮어쓰기 금지, hasConflict = true 마킹
                return@withContext Result.success(
                    NotionPullResult(
                        memo = memo.copy(hasConflict = true),
                        updatedFromRemote = false,
                        conflictDetected = true,
                        needsPush = false
                    )
                )
            }

            if (remoteChanged || (baseline == null && remoteEdited != null && !localChanged)) {
                val mappedBrand = when (remoteField) {
                    "완도영일크레인" -> MemoItem.BRAND_YEONGIL
                    "드쥬르왁싱", "블로그" -> MemoItem.BRAND_DEJOUR
                    else -> memo.brand
                }
                val updatedMemo = memo.copy(
                    content = remoteTitle,
                    isDone = remoteDone,
                    isStarred = remoteStarred,
                    brand = mappedBrand,
                    taskType = remoteTaskType.ifBlank { memo.taskType },
                    notionLastEditedTime = remoteEdited,
                    updatedAtIso = remoteEdited ?: memo.updatedAtIso,
                    hasConflict = false,
                    isSyncedToNotion = true
                )
                return@withContext Result.success(
                    NotionPullResult(
                        memo = updatedMemo.copy(contentHash = updatedMemo.computeContentHash()),
                        updatedFromRemote = true,
                        conflictDetected = false,
                        needsPush = false
                    )
                )
            }

            Result.success(
                NotionPullResult(
                    memo = memo.copy(notionLastEditedTime = remoteEdited ?: memo.notionLastEditedTime),
                    updatedFromRemote = false,
                    conflictDetected = false,
                    needsPush = localChanged
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun resolveDataSourceId(configuredId: String?): String {
        val clean = configuredId?.trim().orEmpty()
        return when {
            clean.isBlank() -> DEFAULT_WORK_DATA_SOURCE_ID
            clean.replace("-", "").equals(DEFAULT_WORK_DATABASE_ID.replace("-", ""), ignoreCase = true) ->
                DEFAULT_WORK_DATA_SOURCE_ID
            else -> clean
        }
    }

    private fun queryPageByWidgetUuid(token: String, dataSourceId: String, clientUuid: String): String? {
        val filterBody = JSONObject().apply {
            put("page_size", 1)
            put(
                "filter",
                JSONObject().apply {
                    put("property", PROP_WIDGET_UUID)
                    put("rich_text", JSONObject().put("equals", clientUuid))
                }
            )
        }
        val res = requestJson("POST", "https://api.notion.com/v1/data_sources/$dataSourceId/query", token, filterBody)
        val results = res.optJSONArray("results") ?: return null
        return if (results.length() > 0) results.getJSONObject(0).optString("id", "").ifBlank { null } else null
    }

    private fun queryPageByUrlOrHash(
        token: String,
        dataSourceId: String,
        extractedUrl: String?,
        contentHash: String
    ): String? {
        val orFilters = JSONArray()
        if (!extractedUrl.isNullOrBlank()) {
            orFilters.put(
                JSONObject().apply {
                    put("property", PROP_URL)
                    put("url", JSONObject().put("equals", extractedUrl))
                }
            )
        }
        if (contentHash.isNotBlank()) {
            orFilters.put(
                JSONObject().apply {
                    put("property", PROP_SUMMARY)
                    put("rich_text", JSONObject().put("contains", "[hash: $contentHash]"))
                }
            )
        }
        if (orFilters.length() == 0) return null

        val queryBody = JSONObject().apply {
            put("page_size", 1)
            put("filter", JSONObject().put("or", orFilters))
        }
        val res = requestJson("POST", "https://api.notion.com/v1/data_sources/$dataSourceId/query", token, queryBody)
        val results = res.optJSONArray("results") ?: return null
        return if (results.length() > 0) results.getJSONObject(0).optString("id", "").ifBlank { null } else null
    }

    fun buildWorkProperties(
        memo: MemoItem,
        clientUuid: String,
        contentHash: String,
        classification: RoutingClassification,
        extractedUrl: String?
    ): JSONObject {
        val titleText = if (memo.isStarred) "★ ${memo.content}" else memo.content
        val safeDate = memo.dateIso.ifBlank {
            LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
        val summaryText = buildString {
            append("[프로젝트] ").append(classification.notionField).append("\n")
            append("[날짜] ").append(safeDate).append("\n")
            append("[태그] ").append(classification.brand).append(", ").append(memo.category).append("\n")
            append("[sync-key: ").append(clientUuid).append("] ")
            append("[hash: ").append(contentHash).append("]")
            if (memo.photoPaths.isNotEmpty()) {
                append(" [첨부: ").append(memo.photoPaths.size).append("건]")
            }
        }
        val todoText = memo.subItems.joinToString("\n") { sub ->
            (if (sub.isDone) "✓ " else "○ ") + sub.text
        }

        return JSONObject().apply {
            put(
                PROP_TITLE,
                JSONObject().put(
                    "title",
                    JSONArray().put(
                        JSONObject().put("text", JSONObject().put("content", titleText))
                    )
                )
            )
            put(
                PROP_STATUS,
                JSONObject().put(
                    "multi_select",
                    JSONArray().apply {
                        classification.statusList.forEach { st -> put(JSONObject().put("name", st)) }
                    }
                )
            )
            put(PROP_FIELD, JSONObject().put("select", JSONObject().put("name", classification.notionField)))
            put(PROP_ASSIGNEE, richTextProp(classification.assignee))
            put(PROP_SUMMARY, richTextProp(summaryText))
            if (todoText.isNotBlank()) {
                put(PROP_TODO, richTextProp(todoText))
            }
            if (!extractedUrl.isNullOrBlank()) {
                put(PROP_URL, JSONObject().put("url", extractedUrl))
            }
            put(PROP_SOURCE, JSONObject().put("select", JSONObject().put("name", memo.source.ifBlank { MemoItem.SOURCE_MY_TODO })))
            put(PROP_WIDGET_UUID, richTextProp(clientUuid))
            put(PROP_TASK_TYPE, JSONObject().put("select", JSONObject().put("name", classification.taskType)))
        }
    }

    private fun buildTodoChildren(memo: MemoItem): JSONArray {
        val children = JSONArray()
        memo.subItems.forEach { sub ->
            children.put(
                JSONObject().apply {
                    put("object", "block")
                    put("type", "to_do")
                    put(
                        "to_do",
                        JSONObject().apply {
                            put("checked", sub.isDone)
                            put(
                                "rich_text",
                                JSONArray().put(
                                    JSONObject().apply {
                                        put("type", "text")
                                        put("text", JSONObject().put("content", sub.text))
                                    }
                                )
                            )
                        }
                    )
                }
            )
        }
        return children
    }

    private fun richTextProp(value: String): JSONObject = JSONObject().put(
        "rich_text",
        JSONArray().put(
            JSONObject().apply {
                put("type", "text")
                put("text", JSONObject().put("content", value.take(1900)))
            }
        )
    )

    private fun requestJson(method: String, urlStr: String, token: String, bodyObj: JSONObject?): JSONObject {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Notion-Version", NOTION_VERSION)
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (bodyObj != null) {
                    doOutput = true
                }
            }

            if (bodyObj != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(bodyObj.toString())
                    writer.flush()
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                "{}"
            }

            if (code in 200..299) {
                return JSONObject(body)
            } else {
                throw RuntimeException("Notion API 오류 ($code): $body")
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractTitleText(titleProp: JSONObject?): String {
        val arr = titleProp?.optJSONArray("title") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            sb.append(arr.getJSONObject(i).optString("plain_text", ""))
        }
        return sb.toString().trim()
    }

    private fun hasMultiSelectValue(prop: JSONObject?, target: String): Boolean {
        val arr = prop?.optJSONArray("multi_select") ?: return false
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("name", "") == target) return true
        }
        return false
    }

    private fun parseInstantSafe(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        return try {
            Instant.parse(iso)
        } catch (_: Exception) {
            try {
                ZonedDateTime.parse(iso).toInstant()
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it, ignoreCase = true) }
}
