package org.swisseph.data

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.swisseph.CliApplication

/** @param problem why it has failed; null = it is running ([running]) or waits for the network */
data class Download(val path: String, val size: Long, val bytes: Long, val running: Boolean, val problem: DownloadProblem?)

/** @param done the files that have arrived */
data class DownloadList(val active: List<Download> = emptyList(), val done: Set<String> = emptySet())

/** The downloads as WorkManager keeps them: one work per file, which outlives the screen and the process. */
class Downloads(context: Context, private val downloader: EpheDownloader) {
    private val manager by lazy { WorkManager.getInstance(context) }

    val flow: Flow<DownloadList> by lazy {
        manager.getWorkInfosByTagFlow(TAG).map { infos ->
            val (done, rest) = infos.filter { it.state != WorkInfo.State.CANCELLED }.partition { it.state == WorkInfo.State.SUCCEEDED }
            DownloadList(rest.map(::read).sortedBy { it.path }, done.map { it.tag(PATH) }.toSet())
        }
    }

    private fun WorkInfo.tag(prefix: String) = tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix).orEmpty()

    private fun read(info: WorkInfo): Download {
        val path = info.tag(PATH)
        return Download(
            path, info.tag(SIZE).toLongOrNull() ?: 0,
            info.progress.getLong(BYTES, -1).takeIf { it >= 0 } ?: downloader.arrived(path),
            info.state == WorkInfo.State.RUNNING,
            if (info.state != WorkInfo.State.FAILED) null
            else runCatching { DownloadProblem.valueOf(info.outputData.getString(PROBLEM).orEmpty()) }.getOrDefault(DownloadProblem.Server),
        )
    }

    /** @param free only over a network that costs nothing */
    fun start(file: CatalogFile, free: Boolean) {
        val work = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(NAME to file.name, BYTES to file.size))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (free) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag(TAG).addTag(PATH + file.path).addTag(SIZE + file.size)
            .build()
        manager.enqueueUniqueWork(PATH + file.path, ExistingWorkPolicy.KEEP, work)
    }

    /** stops it, or takes a failed one off the list; what has arrived is deleted */
    suspend fun cancel(download: Download) {
        val name = PATH + download.path
        if (download.problem != null) {
            // pruneWork() would take every finished work off the list, other failed files with their "Retry" too. A new work
            // of the same name deletes just this one; without TAG it is never shown, and it is cancelled before it starts.
            val blank = OneTimeWorkRequestBuilder<DownloadWorker>().setInitialDelay(1, TimeUnit.DAYS).build()
            manager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, blank).await()
        }
        manager.cancelUniqueWork(name).await()
        downloader.discard(download.path)
    }

    companion object {
        const val NAME = "name"
        const val BYTES = "bytes"
        const val PROBLEM = "problem"
        private const val TAG = "ephe"
        private const val PATH = "path:"
        private const val SIZE = "size:"
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CliApplication
        val file = EpheCatalog.find(inputData.getString(Downloads.NAME).orEmpty())
            ?: return failure(DownloadProblem.NotFound)
        app.awaitEphe()
        var shown = -STEP
        return try {
            app.downloader.fetch(if (file.size > 0) file else file.copy(size = inputData.getLong(Downloads.BYTES, -1))) {
                if (it - shown >= STEP) {
                    shown = it
                    setProgress(workDataOf(Downloads.BYTES to it))
                }
            }
            Result.success()
        } catch (e: DownloadException) {
            Log.w(CliApplication.TAG, "download of ${file.path}, try $runAttemptCount", e)
            if (e.problem.again && runAttemptCount < TRIES) Result.retry() else failure(e.problem)
        }
    }

    private fun failure(problem: DownloadProblem) = Result.failure(workDataOf(Downloads.PROBLEM to problem.name))

    private companion object {
        const val STEP = 1L shl 18
        const val TRIES = 6
    }
}
