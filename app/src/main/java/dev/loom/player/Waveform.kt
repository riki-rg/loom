package dev.loom.player

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Real waveform peaks, decoded from the audio that is actually playing.
 *
 * Why decode instead of synthesising from the track id: the drawn shape has to match the song,
 * and a hash-derived shape looks like a waveform without ever being one.
 *
 * Cost is bounded on purpose: [MAX_SECONDS] of audio is decoded from [START_FRACTION] into the
 * track, and only [BUCKETS] numbers come out. A full-length decode of a 4-minute track on the
 * main player would take seconds; this takes a few hundred milliseconds and still describes the
 * song because the shape is normalised and mirrored.
 *
 * `shortcut:` peaks are computed once per track and cached in memory; nothing is persisted.
 * Upgrade to a persisted cache when opening the player on a cold start must be instant.
 */
object Waveform {
    /** How many bars the waveform draws. Matches the density of the reference layout. */
    const val BUCKETS = 64

    /**
     * Seconds decoded. Long enough to be representative, short enough that opening the player
     * does not feel like loading a file.
     */
    private const val MAX_SECONDS = 25.0

    /** Skip the intro, which is often silence and would flatten the whole shape. */
    private const val START_FRACTION = 0.18

    private val cache = java.util.concurrent.ConcurrentHashMap<String, FloatArray>()

    /**
     * Peaks in 0..1, or null when the audio cannot be decoded.
     *
     * A streamed track is handled by pulling a bounded prefix of the stream into cache first and
     * decoding that file. Downloading the whole song for 64 bars would be absurd, but letting
     * `MediaExtractor` read the URL directly is worse: `setDataSource(url)` and `seekTo` block in
     * native code that a coroutine cancel cannot interrupt, so every skip would park a thread.
     * Reading the prefix ourselves keeps the work interruptible and bounded.
     */
    suspend fun peaks(source: Source, key: String, ctx: android.content.Context): FloatArray? {
        cache[key]?.let { return it }
        val out = runCatching {
            when (source) {
                is Source.Local -> decode(source.file)
                is Source.Url -> {
                    val f = prefetch(ctx, source.url, source.userAgent, key) ?: return null
                    decode(f)
                }
            }
        }.getOrNull() ?: return null
        cache[key] = out
        return out
    }

    /** Where the audio comes from, so the decoder does not need to know about the app. */
    sealed interface Source {
        class Local(val file: java.io.File) : Source
        class Url(val url: String, val userAgent: String) : Source
    }

    /** Enough of a stream to describe the song without pulling all of it. */
    private const val PREFIX_BYTES = 3L * 1024 * 1024

    /** Reads the head of the stream into cache. Suspends at every chunk, so a cancel is honoured. */
    private suspend fun prefetch(
        ctx: android.content.Context,
        url: String,
        ua: String,
        key: String,
    ): java.io.File? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val out = java.io.File(java.io.File(ctx.cacheDir, "peaks").apply { mkdirs() }, key.replace(':', '_') + ".part")
        if (out.length() > 0) return@withContext out
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            setRequestProperty("User-Agent", ua.ifBlank { "Mozilla/5.0" })
            connectTimeout = 8_000
            readTimeout = 8_000
            connect()
        }
        runCatching {
            conn.inputStream.use { input ->
                out.outputStream().use { sink ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (done < PREFIX_BYTES) {
                        // Cooperative: the job is cancelled between chunks, not mid-native-call.
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                        done += n
                    }
                }
            }
        }
        conn.disconnect()
        if (out.length() > 0) out else { out.delete(); null }
    }

    fun cached(key: String): FloatArray? = cache[key]

    private fun decode(file: java.io.File): FloatArray? {
        if (!file.exists() || file.length() == 0L) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val startUs = if (durationUs > 0) (durationUs * START_FRACTION).toLong() else 0L
            if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            // Samples per bucket, from the time we are willing to decode.
            val samplesPerBucket = (sampleRate * MAX_SECONDS / BUCKETS).roundToInt().coerceAtLeast(1)
            val peaks = FloatArray(BUCKETS)
            var bucket = 0
            var inBucket = 0
            var bucketPeak = 0f
            var decoded = 0L

            val info = MediaCodec.BufferInfo()
            var sawInputEnd = false
            var sawOutputEnd = false
            // A codec that accepts the format but returns neither input nor output would spin here
            // forever, holding an IO thread. A hard deadline is the only reliable exit.
            val deadline = android.os.SystemClock.elapsedRealtime() + 10_000L

            while (!sawOutputEnd && bucket < BUCKETS &&
                android.os.SystemClock.elapsedRealtime() < deadline
            ) {
                if (!sawInputEnd) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEnd = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    outIndex >= 0 -> {
                        val outBuf: ByteBuffer? = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && info.size > 0) {
                            outBuf.order(ByteOrder.nativeOrder())
                            val shorts = outBuf.asShortBuffer()
                            val frames = info.size / 2 / channels
                            for (f in 0 until frames) {
                                // Downmix: a loud channel is what the eye expects to see.
                                var peak = 0
                                for (c in 0 until channels) {
                                    val idx = f * channels + c
                                    if (idx < shorts.limit()) {
                                        peak = max(peak, abs(shorts.get(idx).toInt()))
                                    }
                                }
                                bucketPeak = max(bucketPeak, peak / 32768f)
                                if (++inBucket >= samplesPerBucket) {
                                    peaks[bucket++] = bucketPeak
                                    bucketPeak = 0f
                                    inBucket = 0
                                    if (bucket >= BUCKETS) break
                                }
                            }
                            decoded += info.size.toLong()
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEnd = true
                        codec.releaseOutputBuffer(outIndex, false)
                    }
                    else -> Unit
                }
            }
            // Too little audio decoded: no shape worth drawing.
            if (decoded <= 0L) return null
            return normalise(peaks, bucket)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Scale so the loudest bar is full height and quiet passages stay visibly quiet. Without
     * this, a track mixed low would draw a flat line even though it sounds normal.
     */
    internal fun normalise(peaks: FloatArray, filled: Int): FloatArray {
        val used = filled.coerceIn(1, peaks.size)
        val loudest = (0 until used).maxOf { peaks[it] }
        val gain = if (loudest > 0.02f) 1f / loudest else 1f
        return FloatArray(peaks.size) { i ->
            val v = if (i < used) peaks[i] else peaks[used - 1]
            (v * gain).coerceIn(0.06f, 1f)
        }
    }
}
