package dev.kalebjs.speakr.recorder.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainActivity
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.ui.UiEvent
import dev.kalebjs.speakr.recorder.ui.UiEvents
import dev.kalebjs.speakr.recorder.upload.UploadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

/**
 * Foreground capture via AudioRecord -> MediaCodec(AAC-LC) -> MediaMuxer(MP4).
 * Screen-off safe, pause/resume as one continuous file, and true PCM level
 * data for the waveform (MediaRecorder.maxAmplitude is unreliable here).
 * 48 kHz mono, 128 kbps AAC-LC — diarization-friendly.
 */
class RecorderService : Service() {

    private enum class State { IDLE, RECORDING, PAUSED, RELEASING }

    @Volatile private var state = State.IDLE

    private var audioRecord: AudioRecord? = null
    private var encoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var outputFile: File? = null
    private var captureThread: Thread? = null
    private var transcriber: LiveTranscriber? = null
    private var elapsedSeconds = 0L
    private var totalSamples = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val timer = MeetingTimer()

    // Written on the main thread (set/clear actions) and read on the capture
    // thread, which is what actually fires the timer.
    @Volatile private var lastTimerTickSeconds: Long? = null

    @Volatile private var lastTimerNotificationMinute: Long? = null

    private val sampleRate = 48_000

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (state == State.IDLE) {
                    notifyForeground(getString(R.string.notification_recording))
                    startCapture()
                }
            }
            ACTION_PAUSE -> pauseCapture()
            ACTION_RESUME -> resumeCapture()
            ACTION_SET_TIMER -> handleSetTimerIntent(intent)
            ACTION_CLEAR_TIMER -> handleClearTimerIntent()
            ACTION_ABORT -> {
                if (state != State.IDLE) {
                    abortFlag = true
                    state = State.RELEASING
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                if (state != State.IDLE) {
                    abortFlag = false
                    state = State.RELEASING
                } else {
                    stopSelf()
                }
            }
            // No action (system restart with a null intent) or an unknown
            // action must never be a valid start signal.
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    /** A missing session means there is nothing to time; don't linger as an FGS. */
    private fun handleSetTimerIntent(intent: Intent?) {
        if (state == State.RECORDING || state == State.PAUSED) {
            setTimer(intent?.getLongExtra(EXTRA_TIMER_SECONDS, 0L) ?: 0L)
        } else {
            stopSelf()
        }
    }

    private fun handleClearTimerIntent() {
        if (state == State.RECORDING || state == State.PAUSED) {
            clearTimer()
        } else {
            stopSelf()
        }
    }

    private fun notifyForeground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_recording),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification =
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_recording_title))
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .setContentIntent(openApp)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        getString(R.string.notification_stop),
                        stopIntent,
                    ).build(),
                )
                .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            // FOREGROUND_SERVICE_TYPE_MICROPHONE is API 30+; API 29 uses the
            // two-argument form and takes the type from the manifest.
            startForeground(NOTIF_ID, notification)
        }
    }

    // MainActivity checks RECORD_AUDIO before starting the service; the
    // try/catch below also handles a permission revoked mid-flight.
    @SuppressLint("MissingPermission")
    private fun startCapture() {
        timer.clear()
        lastTimerTickSeconds = null
        lastTimerNotificationMinute = null
        val dir = File(getExternalFilesDir(null), "recordings").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val file = try {
            reserveRecordingFile(dir, stamp)
        } catch (_: Exception) {
            // Reservation can fail when external storage is unavailable; that
            // must not crash the service.
            UiEvents.emit(UiEvent.Toast(getString(R.string.recorder_start_storage)))
            stopSelf()
            return
        }
        outputFile = file
        totalSamples = 0L

        try {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 4,
            )
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("AudioRecord init failed")
            }

            val format = MediaFormat.createAudioFormat("audio/mp4a-latm", sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm").apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Transcription is best-effort: it starts AFTER the capture path is
            // up, and any failure here must not take the recording down.
            transcriber = LiveTranscriber(this, sampleRate) { App.recorder.onTranscription(it) }
            transcriber?.start()

            audioRecord?.startRecording()
            if (audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IllegalStateException("AudioRecord.startRecording failed")
            }
            state = State.RECORDING
            elapsedSeconds = 0L
            App.recorder.onStarted(file.absolutePath)
            captureThread = Thread { captureLoop() }.apply { start() }
        } catch (_: Exception) {
            failStart()
        }
    }

    /** Tear down a start that failed after the recording file was reserved. */
    private fun failStart() {
        try {
            transcriber?.stop()
        } catch (_: Exception) {}
        transcriber = null
        cleanupMedia(keepFile = false)
        UiEvents.emit(UiEvent.Toast(getString(R.string.recorder_start_mic_busy)))
        state = State.IDLE
        stopSelf()
    }

    private fun pauseCapture() {
        if (state != State.RECORDING) return
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        transcriber?.pause()
        state = State.PAUSED
        App.recorder.onPaused(true)
        notifyForeground(notificationText())
    }

    private fun resumeCapture() {
        if (state != State.PAUSED) return
        try {
            audioRecord?.startRecording()
        } catch (_: Exception) {}
        transcriber?.resume()
        state = State.RECORDING
        App.recorder.onPaused(false)
        notifyForeground(notificationText())
    }

    /** Capture loop: PCM in -> encoder -> muxer. Handles pause (no reads) and EOS. */
    private fun captureLoop() {
        val pcm = ShortArray(2048) // ~43 ms chunks at 48 kHz
        val bufInfo = MediaCodec.BufferInfo()
        var eosSent = false
        var eosDrained = false

        try {
            while (true) {
                val recording = state == State.RECORDING
                val releasing = state == State.RELEASING
                if (state == State.IDLE) break
                if (recording || state == State.PAUSED) tickTimer()

                if (recording) {
                    val enc = encoder
                    val rec = audioRecord
                    if (enc != null && rec != null) {
                        val inIdx = enc.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val read = rec.read(pcm, 0, pcm.size)
                            if (read > 0) {
                                // Tee the SAME mic samples to the live
                                // transcriber before the encode step.
                                pcmTee(pcm, read)
                                val inBuf = enc.getInputBuffer(inIdx)!!
                                inBuf.clear()
                                inBuf.asShortBuffer().put(pcm, 0, read)
                                val pts = totalSamples * 1_000_000L / sampleRate
                                enc.queueInputBuffer(inIdx, 0, read * 2, pts, 0)
                                totalSamples += read
                                // Elapsed is the true recorded duration, not a
                                // wall clock: pause/resume and scheduling jitter
                                // cannot make the timer drift.
                                val seconds = totalSamples / sampleRate
                                if (seconds != elapsedSeconds) {
                                    elapsedSeconds = seconds
                                    App.recorder.onTick(seconds)
                                }
                                // True PCM RMS level (0..1) for the waveform.
                                var sum = 0.0
                                for (i in 0 until read) {
                                    val v = pcm[i].toDouble()
                                    sum += v * v
                                }
                                val rms = sqrt(sum / read) / 32768.0
                                App.recorder.onLevel(rms.coerceIn(0.0, 1.0))
                            } else if (read < 0) {
                                Thread.sleep(5)
                            }
                        }
                    }
                } else if (state == State.RELEASING && !eosSent) {
                    val enc = encoder
                    if (enc != null) {
                        val inIdx = enc.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            enc.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                totalSamples * 1_000_000L / sampleRate,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            eosSent = true
                        }
                    }
                }

                // Drain encoder output (also drives muxer start + EOS detection).
                val enc = encoder
                if (enc != null) {
                    while (true) {
                        val outIdx = enc.dequeueOutputBuffer(bufInfo, if (eosSent) 10_000 else 0)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                muxer?.let { m ->
                                    trackIndex = m.addTrack(enc.outputFormat)
                                    m.start()
                                }
                            }
                            outIdx >= 0 -> {
                                val outBuf = enc.getOutputBuffer(outIdx)
                                if (outBuf != null &&
                                    bufInfo.size > 0 &&
                                    bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                                ) {
                                    muxer?.let { m ->
                                        if (trackIndex >= 0) {
                                            outBuf.position(bufInfo.offset)
                                            outBuf.limit(bufInfo.offset + bufInfo.size)
                                            m.writeSampleData(trackIndex, outBuf, bufInfo)
                                        }
                                    }
                                }
                                enc.releaseOutputBuffer(outIdx, false)
                                if (bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    eosDrained = true
                                }
                            }
                            else -> break
                        }
                        if (eosDrained) break
                    }
                }

                if (eosDrained) break
                if (state == State.PAUSED) Thread.sleep(40)
            }
        } catch (_: InterruptedException) {
        } catch (_: Exception) {
        } finally {
            // Keep/delete is decided by `aborted`: the file is discarded only
            // when the session was explicitly aborted.
            val aborted = state == State.RELEASING && abortFlag
            timer.clear()
            lastTimerTickSeconds = null
            lastTimerNotificationMinute = null
            cleanupMedia(keepFile = !aborted)
            state = State.IDLE
            App.recorder.onFinished()
            if (aborted) {
                // Force-clear: this session is being dropped, nothing to send.
                App.recorder.clearSessionPath()
            } else {
                outputFile?.let { f ->
                    if (f.length() > 0) {
                        if (!App.sendArbiter.sendArmed) {
                            // Standalone stop (notification Stop / button): park
                            // the recording in the visible queue for review —
                            // the worker must not auto-upload it (double-send).
                            // Blocking is deliberate: the save must finish before
                            // stopSelf lets the process go away.
                            runBlocking(Dispatchers.IO) {
                                App.queue.enqueue(
                                    PendingUpload(
                                        path = f.absolutePath,
                                        tagIds = emptyList(),
                                        holdForReview = true,
                                    ),
                                )
                            }
                            UiEvents.emit(UiEvent.Toast(getString(R.string.recorder_saved)))
                        }
                        // sendArmed: the drawer's submit() is already the sender.
                    } else {
                        f.delete()
                        UiEvents.emit(UiEvent.Toast(getString(R.string.recorder_failed)))
                    }
                }
                if (!App.sendArbiter.sendArmed) {
                    UploadWorker.kick()
                }
                App.sendArbiter.sendArmed = false
            }
            stopSelf()
        }
    }

    @Volatile private var abortFlag = false

    /** Feed the read PCM chunk to the live transcriber (never throws). */
    private fun pcmTee(pcm: ShortArray, sampleCount: Int) {
        val t = transcriber ?: return
        try {
            t.writePcm(pcm, sampleCount)
        } catch (_: Exception) {}
    }

    /** Arm or replace the wall-clock timer for the current session. */
    private fun setTimer(durationSeconds: Long) {
        if (durationSeconds !in MIN_TIMER_SECONDS..MAX_TIMER_SECONDS) return
        val now = SystemClock.elapsedRealtime()
        timer.start(durationSeconds, now)
        lastTimerTickSeconds = durationSeconds
        lastTimerNotificationMinute = minutesLeft(durationSeconds)
        App.recorder.onTimerSet(durationSeconds, durationSeconds)
        notifyForeground(notificationText())
    }

    private fun clearTimer() {
        timer.clear()
        lastTimerTickSeconds = null
        lastTimerNotificationMinute = null
        App.recorder.onTimerCleared()
        notifyForeground(notificationText())
    }

    /** Publish the countdown from the capture loop and fire it at zero. */
    private fun tickTimer() {
        val now = SystemClock.elapsedRealtime()
        val remaining = timer.remainingSeconds(now) ?: return
        if (remaining != lastTimerTickSeconds) {
            lastTimerTickSeconds = remaining
            App.recorder.onTimerTick(remaining)
            if (remaining > 0) updateTimerNotification(remaining)
        }
        if (timer.hasExpired(now)) expireTimer()
    }

    /**
     * Fire once: clear state first so the chip disappears, then pause on the
     * main thread (notification/service calls stay off the capture thread).
     */
    private fun expireTimer() {
        timer.clear()
        lastTimerTickSeconds = null
        lastTimerNotificationMinute = null
        App.recorder.onTimerCleared()
        mainHandler.post {
            when (state) {
                State.RECORDING -> {
                    pauseCapture()
                    UiEvents.emit(UiEvent.Toast(getString(R.string.timer_ended)))
                }
                State.PAUSED -> notifyForeground(notificationText())
                else -> Unit
            }
        }
    }

    /** Refresh the notification at most once per displayed minute. */
    private fun updateTimerNotification(remainingSeconds: Long) {
        val minutes = minutesLeft(remainingSeconds)
        if (minutes == lastTimerNotificationMinute) return
        lastTimerNotificationMinute = minutes
        mainHandler.post {
            if (state == State.RECORDING || state == State.PAUSED) {
                notifyForeground(notificationText())
            }
        }
    }

    private fun minutesLeft(remainingSeconds: Long): Long =
        (remainingSeconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE

    private fun notificationText(): String {
        val remaining = timer.remainingSeconds(SystemClock.elapsedRealtime())
        if (remaining != null && remaining > 0) {
            val minutes = minutesLeft(remaining)
            return getString(
                if (state == State.PAUSED) {
                    R.string.notification_paused_timer
                } else {
                    R.string.notification_recording_timer
                },
                minutes,
            )
        }
        return getString(
            if (state == State.PAUSED) {
                R.string.notification_paused
            } else {
                R.string.notification_recording
            },
        )
    }

    private fun cleanupMedia(keepFile: Boolean) {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        try {
            transcriber?.stop()
        } catch (_: Exception) {}
        transcriber = null
        try {
            encoder?.stop()
        } catch (_: Exception) {}
        try {
            encoder?.release()
        } catch (_: Exception) {}
        encoder = null
        try {
            if (trackIndex >= 0) muxer?.stop()
        } catch (_: Exception) {}
        try {
            muxer?.release()
        } catch (_: Exception) {}
        muxer = null
        trackIndex = -1
        if (!keepFile) {
            outputFile?.delete()
        }
    }

    override fun onDestroy() {
        if (state != State.IDLE) {
            state = State.RELEASING
            captureThread?.interrupt()
        }
        captureThread = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "recording"
        const val NOTIF_ID = 42
        const val ACTION_START = "dev.kalebjs.speakr.recorder.START"
        const val ACTION_STOP = "dev.kalebjs.speakr.recorder.STOP"
        const val ACTION_PAUSE = "dev.kalebjs.speakr.recorder.PAUSE"
        const val ACTION_RESUME = "dev.kalebjs.speakr.recorder.RESUME"
        const val ACTION_ABORT = "dev.kalebjs.speakr.recorder.ABORT"
        const val ACTION_SET_TIMER = "dev.kalebjs.speakr.recorder.SET_TIMER"
        const val ACTION_CLEAR_TIMER = "dev.kalebjs.speakr.recorder.CLEAR_TIMER"
        const val EXTRA_TIMER_SECONDS = "dev.kalebjs.speakr.recorder.EXTRA_TIMER_SECONDS"

        private const val MIN_TIMER_SECONDS = 60L
        private const val MAX_TIMER_SECONDS = 7_200L
        private const val SECONDS_PER_MINUTE = 60L
    }
}
