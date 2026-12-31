package dev.afterbeep.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Turns a user-picked audio file (mp3, m4a/aac, ogg, wav, ...) into the 16-bit PCM mono WAV that
 * [dev.afterbeep.engine.Engine.playGreeting] plays into a call. The engine reads greeting.wav as
 * raw PCM bytes — it can't decode compressed audio itself — so an uploaded greeting has to be
 * transcoded once, here, on the app side where the full MediaCodec stack is available.
 *
 * Uses only platform APIs (MediaExtractor + MediaCodec), so whatever format Android can already
 * play, this can decode — no bundled codec library needed.
 */
object AudioTranscoder {

    /** Decodes [src] into [out] as 16-bit PCM mono WAV. Returns false (and leaves [out] untouched) on failure. */
    suspend fun transcode(ctx: Context, src: Uri, out: File, maxMs: Long = 180_000): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var fos: FileOutputStream? = null
        val tmp = File(out.parentFile, out.name + ".transcode")
        var ok: Boolean
        try {
            extractor.setDataSource(ctx, src, null)

            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) { trackIndex = i; format = f; break }
            }
            val fmt = format
            if (trackIndex < 0 || fmt == null) return@withContext false
            extractor.selectTrack(trackIndex)

            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            val srcChannels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val srcRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44_100

            fos = FileOutputStream(tmp)
            fos.write(ByteArray(44)) // placeholder header; fixed up once we know the real length
            var bytesOut = 0L

            if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                // Already PCM (e.g. a .wav) — just copy samples through, downmixing if needed.
                val buf = ByteBuffer.allocate(64 * 1024)
                while (true) {
                    buf.clear()
                    val n = extractor.readSampleData(buf, 0)
                    if (n < 0) break
                    buf.limit(n)
                    bytesOut += writeDownmixed(fos, buf, srcChannels)
                    extractor.advance()
                }
            } else {
                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(fmt, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inEos = false
                var outEos = false
                val deadline = System.currentTimeMillis() + maxMs + 15_000 // decode can't run forever on a bad file
                while (!outEos && System.currentTimeMillis() < deadline) {
                    if (!inEos) {
                        val ii = codec.dequeueInputBuffer(10_000)
                        if (ii >= 0) {
                            val inBuf = codec.getInputBuffer(ii)!!
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inEos = true
                            } else {
                                codec.queueInputBuffer(ii, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val oi = codec.dequeueOutputBuffer(info, 10_000)
                    if (oi >= 0) {
                        if (info.size > 0) {
                            val outBuf = codec.getOutputBuffer(oi)!!
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            bytesOut += writeDownmixed(fos, outBuf, srcChannels)
                        }
                        codec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outEos = true
                    }
                }
            }
            fos.close(); fos = null
            ok = if (bytesOut < srcRate) false else { // < ~0.5 s of mono audio -> treat as a bad/empty file
                Wav.fixHeader(tmp, srcRate, 1)
                tmp.renameTo(out)
            }
        } catch (t: Throwable) {
            ok = false
        } finally {
            runCatching { fos?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            tmp.delete() // no-op if the success path already renamed it away
        }
        ok
    }

    /** Writes 16-bit PCM [buf] ([channels] interleaved) to [out] as mono, averaging channels down. Returns bytes written. */
    private fun writeDownmixed(out: FileOutputStream, buf: ByteBuffer, channels: Int): Long {
        buf.order(ByteOrder.LITTLE_ENDIAN)
        if (channels <= 1) {
            val bytes = ByteArray(buf.remaining())
            buf.get(bytes)
            out.write(bytes)
            return bytes.size.toLong()
        }
        val shorts = buf.asShortBuffer()
        val frames = shorts.remaining() / channels
        val mono = ByteArray(frames * 2)
        for (i in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) sum += shorts.get(i * channels + c)
            val avg = (sum / channels).toShort().toInt()
            mono[2 * i] = (avg and 0xff).toByte()
            mono[2 * i + 1] = ((avg shr 8) and 0xff).toByte()
        }
        out.write(mono)
        return mono.size.toLong()
    }
}
