package com.pickle.memowidget.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object DriveSyncManager {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    fun syncPendingAsync(context: Context, onComplete: ((Int, Int) -> Unit)? = null) {
        val appContext = context.applicationContext
        appScope.launch {
            var success = 0
            var total = 0
            try {
                val result = syncPendingNow(appContext)
                success = result.first
                total = result.second
            } catch (e: Exception) {
                // 예외가 나도 위젯 브로드캐스트(goAsync)가 끝나도록 보장
            } finally {
                onComplete?.invoke(success, total)
            }
        }
    }

    suspend fun syncPendingNow(context: Context): Pair<Int, Int> = syncMutex.withLock {
        val repo = MemoRepository(context.applicationContext)
        val url = repo.getDriveWebhookUrl()
        val secret = repo.getDriveWebhookSecret()
        if (url.isBlank() || secret.isBlank()) return@withLock Pair(0, 0)

        val dirtyMemos = repo.getDirtyDriveMemos()
        val deleteIds = repo.getPendingDriveDeleteIds().toList()
        val total = dirtyMemos.size + deleteIds.size
        if (total == 0) return@withLock Pair(0, 0)

        var success = 0
        dirtyMemos.forEach { memo ->
            if (memo.category == AccountVault.ACCOUNT_CATEGORY) return@forEach
            val result = if (memo.isDeleted) {
                DriveWebhookClient.deleteMemo(url, secret, memo.id)
            } else {
                DriveWebhookClient.upsertMemo(url, secret, memo)
            }
            if (result.isSuccess) {
                repo.markDriveSynced(memo.id)
                success++
            }
        }

        deleteIds.forEach { id ->
            if (DriveWebhookClient.deleteMemo(url, secret, id).isSuccess) {
                repo.removePendingDriveDeleteId(id)
                success++
            }
        }

        Pair(success, total)
    }

    suspend fun syncAllGemWorkNow(context: Context): Result<Int> = syncMutex.withLock {
        val repo = MemoRepository(context.applicationContext)
        val url = repo.getDriveWebhookUrl()
        val secret = repo.getDriveWebhookSecret()
        if (url.isBlank() || secret.isBlank()) {
            return@withLock Result.failure(IllegalStateException("먼저 드라이브 연동 설정을 입력해 주세요."))
        }

        val gemMemos = repo.getAllMemos().filter {
            it.category == MemoRepository.GEM_WORK_CATEGORY &&
                it.category != AccountVault.ACCOUNT_CATEGORY
        }
        val deleteIds = repo.getPendingDriveDeleteIds().toList()

        val result = DriveWebhookClient.syncAll(
            webhookUrl = url,
            secret = secret,
            memos = gemMemos,
            deletedIds = deleteIds,
            replaceAll = true
        )

        if (result.isSuccess) {
            gemMemos.forEach { repo.markDriveSynced(it.id) }
            deleteIds.forEach { repo.removePendingDriveDeleteId(it) }
            Result.success(gemMemos.size)
        } else {
            Result.failure(result.exceptionOrNull() ?: RuntimeException("동기화 실패"))
        }
    }
}
