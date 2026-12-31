package dev.afterbeep.audio

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.FileProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Best-effort, on-device speech-to-text for a saved voicemail wav (16-bit PCM, mono, 16 kHz — see
 * Engine#record).
 *
 * Android's SpeechRecognizer is built around a live microphone session, but RecognizerIntent also
 * defines EXTRA_AUDIO_SOURCE (plus _ENCODING / _SAMPLING_RATE / _CHANNEL_COUNT), which tells a
 * recognizer to read PCM from a content:// Uri instead of the mic. That's the only documented,
 * non-mic path into SpeechRecognizer, so it's what this uses — a FileProvider Uri straight to the
 * wav. Whether anything actually answers depends on the phone's installed recognizer: Google's
 * on-device recognizer honors it once its offline language pack is downloaded (Settings ->
 * System -> Languages -> On-device speech recognition); other recognizers, or none installed,
 * just mean this quietly returns null rather than failing anything. The wav's 44-byte header gets
 * read as a few garbage PCM samples before the real audio — negligible for a voice recording.
 */
object Transcriber {

    suspend fun transcribe(ctx: Context, wav: File): String? = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) return@withContext null
        val uri = runCatching {
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", wav)
        }.getOrNull() ?: return@withContext null
        ctx.grantUriPermission("com.google.android.googlequicksearchbox", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val recognizer = runCatching {
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            else SpeechRecognizer.createSpeechRecognizer(ctx)
        }.getOrNull() ?: return@withContext null

        val result = CompletableDeferred<String?>()
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(bundle: Bundle) {
                val text = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                result.complete(text?.takeIf { it.isNotBlank() })
            }
            override fun onError(code: Int) { result.complete(null) }
            override fun onPartialResults(bundle: Bundle) {}
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, uri)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        }
        runCatching { recognizer.startListening(intent) }.onFailure { result.complete(null) }

        val text = withTimeoutOrNull(20_000) { result.await() }
        runCatching { recognizer.destroy() }
        text
    }
}
