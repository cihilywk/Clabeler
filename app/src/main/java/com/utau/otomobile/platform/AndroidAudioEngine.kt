package com.utau.otomobile.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.min
import kotlin.math.max

/**
 * Low-latency PCM slice playback with AudioTrack.
 *
 * The oto slice is pre-written into a paused MODE_STATIC track by [prepare] (called whenever the
 * sample, boundaries or loop mode settle). Pressing play then only rewinds the already-filled
 * static buffer and calls AudioTrack.play() on the caller thread, so there is no track allocation,
 * PCM copy or worker-thread startup on the press path. Very long slices that exceed the static
 * buffer budget fall back to the streaming path.
 */
class AndroidAudioEngine(private val context: Context) : AudioEngine {
    private data class PreparedSlice(
        val samples: ShortArray,
        val sampleRate: Int,
        val startFrame: Int,
        val endFrame: Int,
        val loop: Boolean,
        val track: AudioTrack,
        val frames: Int,
        var hasPlayed: Boolean = false,
    ) {
        fun matches(
            samples: ShortArray,
            sampleRate: Int,
            startFrame: Int,
            endFrame: Int,
            loop: Boolean,
        ): Boolean = this.samples === samples &&
            this.sampleRate == sampleRate &&
            this.startFrame == startFrame &&
            this.endFrame == endFrame &&
            this.loop == loop
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()

    // Prepared slice buffer (paused, pre-filled); retained across stop() for the next press.
    private var prepared: PreparedSlice? = null
    // The slice currently playing (if any).
    private var active: PreparedSlice? = null

    // Streaming fallback state.
    private var generation = 0
    private var streamTrack: AudioTrack? = null
    private var activeCallback: (() -> Unit)? = null
    private var hasAudioFocus = false
    private var finishTask: Runnable? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT || change == AudioManager.AUDIOFOCUS_LOSS) {
            stopInternal(notify = true)
        }
    }

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener(focusListener, mainHandler)
            .build()
    }

    private fun requestFocus(): Boolean {
        if (hasAudioFocus) return true
        val res = runCatching { audioManager.requestAudioFocus(focusRequest) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonFocus() {
        if (hasAudioFocus) {
            hasAudioFocus = false
            runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
        }
    }

    override fun prepare(
        samples: ShortArray,
        sampleRate: Int,
        startFrame: Int,
        endFrame: Int,
        loop: Boolean,
    ) {
        if (samples.isEmpty()) return
        val sr = sampleRate.coerceAtLeast(8000)
        val safeStart = startFrame.coerceIn(0, maxOf(0, samples.size - 1))
        val safeEnd = endFrame.coerceIn(safeStart + 1, samples.size).coerceAtMost(samples.size)
        if (safeEnd <= safeStart) return
        synchronized(lock) {
            if (prepared?.matches(samples, sr, safeStart, safeEnd, loop) == true) return
        }
        val newSlice = buildStaticSlice(samples, sr, safeStart, safeEnd, loop)
        val oldTrack: AudioTrack?
        val oldActive: Boolean
        synchronized(lock) {
            if (prepared?.matches(samples, sr, safeStart, safeEnd, loop) == true) {
                runCatching { newSlice?.track?.release() }
                return
            }
            oldActive = active != null && active === prepared
            if (oldActive) {
                generation += 1
                cancelFinishLocked()
                active?.let { slice ->
                    runCatching { slice.track.pause() }
                    runCatching { slice.track.stop() }
                }
                active = null
                activeCallback = null
            }
            oldTrack = prepared?.track
            prepared = newSlice
        }
        runCatching { oldTrack?.release() }
        if (oldActive) abandonFocus()
    }

    private fun buildStaticSlice(
        samples: ShortArray,
        sr: Int,
        safeStart: Int,
        safeEnd: Int,
        loop: Boolean,
    ): PreparedSlice? {
        val frames = safeEnd - safeStart
        val bytes = frames * 2
        if (bytes <= 0 || bytes > MAX_STATIC_BYTES) return null
        fun build(lowLatency: Boolean): AudioTrack {
            val builder = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                // Static mode buffer == the exact slice, so playback/loop never includes padding.
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
            if (lowLatency) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            return builder.build()
        }
        val track = try {
            build(lowLatency = true)
        } catch (_: Exception) {
            // Some devices reject LOW_LATENCY together with a large static buffer; retry plain static.
            try { build(lowLatency = false) } catch (_: Exception) { return null }
        }
        val written = try {
            track.write(samples, safeStart, frames, AudioTrack.WRITE_BLOCKING)
        } catch (_: Exception) {
            runCatching { track.release() }
            return null
        }
        if (written != frames) {
            runCatching { track.release() }
            return null
        }
        if (loop) {
            // -1 loops indefinitely between frame 0 and the slice length.
            runCatching { track.setLoopPoints(0, frames, -1) }
        }
        return PreparedSlice(samples, sr, safeStart, safeEnd, loop, track, frames)
    }

    override fun play(
        samples: ShortArray,
        sampleRate: Int,
        startFrame: Int,
        endFrame: Int,
        loop: Boolean,
        onFinished: () -> Unit,
    ) {
        val sr = sampleRate.coerceAtLeast(8000)
        val safeStart = startFrame.coerceIn(0, maxOf(0, samples.size - 1))
        val safeEnd = endFrame.coerceIn(safeStart + 1, samples.size).coerceAtMost(samples.size)
        if (samples.isEmpty() || safeEnd <= safeStart) {
            stopInternal(notify = false)
            onFinished()
            return
        }
        // Stop anything currently sounding without discarding the prepared static buffer.
        stopActiveForReplay()
        requestFocus()

        var target: PreparedSlice?
        synchronized(lock) {
            generation += 1
            val cur = prepared
            if (cur != null && cur.matches(samples, sr, safeStart, safeEnd, loop)) {
                target = cur
            } else {
                val old = prepared
                prepared = null
                runCatching { old?.track?.release() }
                target = buildStaticSlice(samples, sr, safeStart, safeEnd, loop)
                prepared = target
            }
        }

        val slice = target
        if (slice == null) {
            // Very long slice or static allocation refused: keep the old streaming path.
            playStreaming(samples, sr, safeStart, safeEnd, loop, onFinished)
            return
        }

        val myGen: Int
        synchronized(lock) {
            myGen = generation
            active = slice
            activeCallback = onFinished
        }
        try {
            if (slice.hasPlayed) {
                // Reloading a stopped static track resets its head to frame 0.
                runCatching { slice.track.reloadStaticData() }
            }
            if (loop) {
                runCatching { slice.track.setLoopPoints(0, slice.frames, -1) }
            }
            // Start output synchronously: buffer is already resident, so sound begins now.
            slice.track.play()
            slice.hasPlayed = true
        } catch (_: Exception) {
            stopInternal(notify = false)
            onFinished()
            return
        }

        if (!loop) {
            val delayMs = (slice.frames.toLong() * 1000L / sr).coerceAtLeast(1L) + 24L
            val task = Runnable {
                var cb: (() -> Unit)? = null
                synchronized(lock) {
                    if (generation == myGen && active === slice) {
                        active = null
                        cb = activeCallback
                        activeCallback = null
                        runCatching { slice.track.stop() }
                    }
                }
                if (cb != null) {
                    abandonFocus()
                    cb.invoke()
                }
            }
            synchronized(lock) {
                finishTask = task
            }
            mainHandler.postDelayed(task, delayMs)
        }
    }

    private fun cancelFinishLocked() {
        finishTask?.let { mainHandler.removeCallbacks(it) }
        finishTask = null
    }

    /** Halts the currently sounding static slice while keeping [prepared] loaded for replay. */
    private fun stopActiveForReplay() {
        synchronized(lock) {
            generation += 1
            cancelFinishLocked()
            val a = active
            active = null
            activeCallback = null
            if (a != null) {
                runCatching { a.track.pause() }
                runCatching { a.track.stop() }
            }
        }
    }

    override fun stop() {
        stopInternal(notify = true)
    }

    private fun stopInternal(notify: Boolean) {
        val shouldAbandon: Boolean
        val callback: (() -> Unit)?
        synchronized(lock) {
            generation += 1
            cancelFinishLocked()
            val a = active
            active = null
            val oldStream = streamTrack
            streamTrack = null
            val cb = activeCallback
            activeCallback = null
            if (a != null) {
                runCatching { a.track.pause() }
                runCatching { a.track.stop() }
            }
            if (oldStream != null) {
                runCatching { oldStream.pause() }
                runCatching { oldStream.flush() }
                runCatching { oldStream.stop() }
                runCatching { oldStream.release() }
            }
            shouldAbandon = a != null || oldStream != null
            callback = if (notify) cb else null
        }
        if (shouldAbandon) abandonFocus()
        if (callback != null) mainHandler.post { callback.invoke() }
    }

    // ---------------------------------------------------------------------------------------------
    // Streaming fallback (only for slices above the static buffer budget).
    // ---------------------------------------------------------------------------------------------

    private fun playStreaming(
        samples: ShortArray,
        sr: Int,
        safeStart: Int,
        safeEnd: Int,
        loop: Boolean,
        onFinished: () -> Unit,
    ) {
        stopInternal(notify = false)
        requestFocus()
        val minBuf = runCatching {
            AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        }.getOrDefault(4096).coerceAtLeast(2048)
        val newTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            abandonFocus()
            onFinished()
            return
        }
        val myGen: Int
        synchronized(lock) {
            generation += 1
            myGen = generation
            streamTrack = newTrack
            activeCallback = onFinished
        }
        val thread = Thread {
            var naturalFinish = false
            try {
                newTrack.play()
                var pos = safeStart
                while (true) {
                    val currentGen = synchronized(lock) { generation }
                    if (currentGen != myGen) break
                    if (pos >= safeEnd) {
                        if (loop) {
                            pos = safeStart
                        } else {
                            naturalFinish = true
                            break
                        }
                    }
                    val chunk = min(safeEnd - pos, 2048)
                    val written = newTrack.write(samples, pos, chunk, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    pos += written
                }
                if (naturalFinish && !loop) {
                    val drainMs = (min(minBuf, 8192) * 1000L / (sr * 2)).coerceIn(20L, 180L)
                    Thread.sleep(drainMs)
                }
            } catch (_: Exception) {
                // Interrupted by stop() or an audio device error.
            } finally {
                val stillCurrent: Boolean
                val callback: (() -> Unit)?
                synchronized(lock) {
                    stillCurrent = generation == myGen
                    if (stillCurrent) {
                        if (streamTrack === newTrack) streamTrack = null
                        callback = activeCallback
                        activeCallback = null
                    } else {
                        callback = null
                    }
                }
                runCatching { newTrack.stop() }
                runCatching { newTrack.release() }
                if (stillCurrent) {
                    abandonFocus()
                    if (callback != null) mainHandler.post { callback.invoke() }
                }
            }
        }
        thread.name = "UtauPcmPlayer"
        thread.isDaemon = true
        thread.start()
    }

    private companion object {
        /** ~11 s mono 44.1 kHz / ~31 s 16 kHz; covers all normal oto slices. */
        const val MAX_STATIC_BYTES = 1_000_000
    }
}