package dev.afterbeep.engine

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.afterbeep.AfterbeepApp
import dev.afterbeep.audio.Transcriber

/**
 * Speech-to-text for a saved voicemail, run in the background (WorkManager) rather than inside
 * EngineEventsReceiver's goAsync — transcription can take several seconds, far longer than a
 * broadcast receiver is allowed to stay alive for.
 */
class TranscribeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val repo = AfterbeepApp.instance.repository
        val vm = repo.messages.value.firstOrNull { it.id == id } ?: return Result.failure()
        if (vm.missed || !vm.file.exists()) return Result.success() // nothing to transcribe
        val text = Transcriber.transcribe(applicationContext, vm.file)
        if (!text.isNullOrBlank()) repo.saveTranscript(id, text)
        return Result.success()
    }

    companion object {
        fun enqueue(ctx: Context, id: String) {
            WorkManager.getInstance(ctx).enqueue(
                OneTimeWorkRequestBuilder<TranscribeWorker>().setInputData(workDataOf("id" to id)).build()
            )
        }
    }
}
