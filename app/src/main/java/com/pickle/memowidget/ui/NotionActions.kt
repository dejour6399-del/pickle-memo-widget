package com.pickle.memowidget.ui

import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.pickle.memowidget.data.AccountVault
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.widget.MemoWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 노션 양방향 동기화 실행과 '노션 연동 설정' 팝업을 한 곳에 모아 둔다.
 * 드로어의 두 버튼을 없애고 '리마인더 설정 → 노션 동기화' 행에서 직접 호출한다.
 * (드라이브 동기화처럼 화면을 닫지 않고 그 자리에서 팝업으로 처리한다.)
 */
object NotionActions {

    data class SyncSummary(val pushed: Int, val pulled: Int, val conflicts: Int) {
        fun message(): String = buildString {
            append("노션 동기화 완료 · 전송 ${pushed}건 · 반영 ${pulled}건")
            if (conflicts > 0) append(" · 충돌 ${conflicts}건")
        }
    }

    /** 연동 설정(토큰)이 입력되어 있는지. 비어 있으면 설정 팝업이 먼저 필요하다. */
    fun isConfigured(repo: MemoRepository): Boolean = repo.getNotionToken().isNotBlank()

    /**
     * '지금 동기화': 설정 확인 → 진행 토스트 → 양방향 동기화 → 결과 토스트.
     * 설정이 비어 있으면 연동 설정 팝업을 대신 열어 준다.
     * onFinished 는 동기화로 메모가 바뀐 뒤 화면(대시보드)을 새로 그릴 때 쓴다.
     */
    fun syncNowWithUi(
        activity: AppCompatActivity,
        repo: MemoRepository,
        scope: CoroutineScope,
        onFinished: () -> Unit = {}
    ) {
        if (!NotionClient.ENABLED) {
            Toast.makeText(activity, "노션 동기화가 꺼져 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isConfigured(repo)) {
            Toast.makeText(activity, "먼저 노션 설정을 입력해 주세요.", Toast.LENGTH_SHORT).show()
            showSettingsDialog(activity, repo)
            return
        }

        val syncEligible = repo.getAllMemos().filter {
            it.category != AccountVault.ACCOUNT_CATEGORY &&
                it.category != MemoRepository.GEM_WORK_CATEGORY
        }
        if (syncEligible.isEmpty()) {
            Toast.makeText(activity, "동기화할 메모가 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(activity, "노션 동기화 중...", Toast.LENGTH_SHORT).show()
        scope.launch {
            val summary = runSync(repo)
            MemoWidgetProvider.refreshAllWidgets(activity)
            onFinished()
            Toast.makeText(activity, summary.message(), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 실제 양방향 동기화. 계정 카테고리·Gem's 업무는 대상에서 제외한다(3중 누출 차단 유지).
     * 1) 이미 연결된 페이지는 노션 변경을 먼저 당겨오고
     * 2) 새 메모·바뀐 메모를 노션으로 올린다.
     */
    suspend fun runSync(repo: MemoRepository): SyncSummary {
        val token = repo.getNotionToken()
        val dsId = NotionClient.resolveDataSourceId(repo.getNotionDatabaseId())
        var pushedCount = 0
        var pulledCount = 0
        var conflictCount = 0

        val syncEligible = repo.getAllMemos().filter {
            it.category != AccountVault.ACCOUNT_CATEGORY &&
                it.category != MemoRepository.GEM_WORK_CATEGORY
        }

        val syncedWithId = syncEligible.filter { !it.notionPageId.isNullOrBlank() }
        val needPushIds = mutableSetOf<String>()
        syncedWithId.forEach { memo ->
            NotionClient.pullMemoUpdate(token, memo).onSuccess { pullRes ->
                when {
                    pullRes.conflictDetected -> {
                        repo.markConflict(memo.id, true)
                        conflictCount++
                    }
                    pullRes.updatedFromRemote -> {
                        repo.applyPulledMemo(pullRes.memo)
                        pulledCount++
                    }
                    pullRes.needsPush -> {
                        needPushIds.add(memo.id)
                    }
                }
            }
        }

        val pushTargets = repo.getAllMemos().filter {
            it.category != AccountVault.ACCOUNT_CATEGORY &&
                it.category != MemoRepository.GEM_WORK_CATEGORY &&
                !it.hasConflict &&
                (!it.isSyncedToNotion || needPushIds.contains(it.id))
        }
        pushTargets.forEach { memo ->
            NotionClient.upsertMemoPage(token, dsId, memo).onSuccess { syncRes ->
                repo.markSynced(
                    id = memo.id,
                    notionPageId = syncRes.pageId,
                    notionLastEditedTime = syncRes.lastEditedTime,
                    brand = syncRes.classification.brand,
                    taskType = syncRes.classification.taskType,
                    contentHash = syncRes.contentHash
                )
                pushedCount++
            }
        }

        return SyncSummary(pushed = pushedCount, pulled = pulledCount, conflicts = conflictCount)
    }

    /**
     * '노션 연동 설정': 통합 토큰·데이터베이스 ID 입력 팝업.
     * 저장을 누르면 prefs 에 저장하고 팝업만 닫는다 — 설정 화면은 그대로 남는다.
     */
    fun showSettingsDialog(
        activity: AppCompatActivity,
        repo: MemoRepository,
        onSaved: () -> Unit = {}
    ) {
        val density = activity.resources.displayMetrics.density
        val container = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val editToken = DarkUi.styleInput(EditText(activity).apply {
            hint = "Notion Integration Token (secret_...)"
            setText(repo.getNotionToken())
            textSize = 14f
            isSingleLine = true
        }, density)
        val editDbId = DarkUi.styleInput(EditText(activity).apply {
            hint = "Notion Database ID (32자리)"
            setText(repo.getNotionDatabaseId())
            textSize = 14f
            isSingleLine = true
        }, density)
        container.addView(editToken)
        container.addView(editDbId, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * density).toInt() })

        DarkUi.showModal(
            context = activity,
            title = "노션 연동 설정",
            bodyView = container,
            confirmText = "저장"
        ) { dlg ->
            repo.saveNotionConfig(editToken.text.toString(), editDbId.text.toString())
            dlg.dismiss()
            Toast.makeText(activity, "설정이 저장되었습니다.", Toast.LENGTH_SHORT).show()
            onSaved()
        }
    }
}
