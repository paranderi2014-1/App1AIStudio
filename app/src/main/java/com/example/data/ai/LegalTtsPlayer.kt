package com.example.data.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LegalTtsPlayer(private val context: Context) {

    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null

    suspend fun play(payload: GeneratedAudioPayload, onFinished: () -> Unit) {
        stop()
        withContext(Dispatchers.IO) {
            val mime = payload.mimeType.lowercase()
            if (mime.contains("pcm") || mime.contains("l16") || mime.contains("raw")) {
                playPcm(payload.bytes, parseSampleRate(mime), onFinished)
            } else {
                playEncodedFile(payload.bytes, mime, onFinished)
            }
        }
    }

    private fun parseSampleRate(mime: String): Int {
        val match = Regex("rate=(\\d+)").find(mime)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
    }

    private fun playPcm(bytes: ByteArray, sampleRate: Int, onFinished: () -> Unit) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(bytes.size.coerceAtMost(65536))

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        try {
            track.play()
            var offset = 0
            while (offset < bytes.size && audioTrack != null) {
                val chunk = minOf(8192, bytes.size - offset)
                val written = track.write(bytes, offset, chunk)
                if (written <= 0) break
                offset += written
            }
        } catch (e: Exception) {
            Log.e("LegalTtsPlayer", "AudioTrack playback error", e)
        } finally {
            stop()
            onFinished()
        }
    }

    private fun playEncodedFile(bytes: ByteArray, mime: String, onFinished: () -> Unit) {
        val ext = when {
            mime.contains("wav") -> "wav"
            mime.contains("ogg") -> "ogg"
            mime.contains("aac") -> "aac"
            else -> "mp3"
        }
        val tempFile = File.createTempFile("lexiapy_tts_", ".$ext", context.cacheDir)
        try {
            tempFile.writeBytes(bytes)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener {
                    tempFile.delete()
                    stop()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    tempFile.delete()
                    stop()
                    onFinished()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e("LegalTtsPlayer", "MediaPlayer failed, trying PCM fallback", e)
            tempFile.delete()
            playPcm(bytes, 24000, onFinished)
        }
    }

    fun stop() {
        try {
            audioTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.stop()
                }
                it.release()
            }
        } catch (_: Exception) {
        } finally {
            audioTrack = null
        }

        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
    }
}
