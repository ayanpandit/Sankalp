package app.sankalp.alarm

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

private const val BLOCK_US = 10_000L
private const val HEADER_BYTES = 44

/** Decode only the user's selection. A channel sound cannot seek or apply its own gain. */
internal suspend fun renderNotification(context: Context, sound: AlarmSound, destination: File) {
    val clip = requireNotNull(sound.clip)
    require(clip.endMs - clip.startMs <= MAX_NOTICE_MS)
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(clip.path(context).absolutePath)
        val index = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }
        val format = extractor.getTrackFormat(index)
        extractor.selectTrack(index)
        // Decode a few frames before the cut so a compressed frame can reference earlier data.
        extractor.seekTo(maxOf(0L, clip.startMs * 1000L - 250_000L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            RandomAccessFile(destination, "rw").use { output ->
                checkNotNull(withTimeoutOrNull(45_000L) { decode(extractor, codec, sound, output) })
            }
        } finally {
            codec.release()
        }
    } finally {
        extractor.release()
    }
}

private suspend fun decode(extractor: MediaExtractor, codec: MediaCodec, sound: AlarmSound, output: RandomAccessFile) {
    val info = MediaCodec.BufferInfo()
    val clip = requireNotNull(sound.clip)
    var inputEnded = false
    var wave: WaveClip? = null
    while (true) {
        currentCoroutineContext().ensureActive()
        if (!inputEnded) {
            val id = codec.dequeueInputBuffer(BLOCK_US)
            if (id >= 0) {
                val time = extractor.sampleTime
                val count = if (time < 0 || time >= clip.endMs * 1000L + 250_000L) -1
                    else extractor.readSampleData(requireNotNull(codec.getInputBuffer(id)), 0)
                if (count < 0) {
                    codec.queueInputBuffer(id, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputEnded = true
                } else {
                    codec.queueInputBuffer(id, 0, count, time, 0)
                    extractor.advance()
                }
            }
        }
        val id = codec.dequeueOutputBuffer(info, BLOCK_US)
        if (id < 0) continue
        var done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        try {
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                if (wave == null) {
                    val format = codec.getOutputFormat(id)
                    check(!format.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
                    wave = WaveClip(output, format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT), clip, sound.volume)
                }
                val buffer = requireNotNull(codec.getOutputBuffer(id))
                done = wave.append(buffer, info.presentationTimeUs) || done
            }
        } finally {
            codec.releaseOutputBuffer(id, false)
        }
        if (done) break
    }
    checkNotNull(wave).finish()
}

/** 16-bit PCM, interleaved in complete frames. Cut inside the first and last decoded buffers. */
internal class WaveClip(
    private val file: RandomAccessFile, private val rate: Int, private val channels: Int,
    private val clip: AlarmClip, private val volume: Int
) {
    private val frameBytes = channels * 2
    private val maxFrames = ((clip.endMs - clip.startMs) * rate.toLong() / 1000).toInt()
    private var written = 0

    init {
        require(rate in 1..192_000 && channels in 1..2 && clip.endMs - clip.startMs <= MAX_NOTICE_MS)
        file.setLength(0)
        file.seek(HEADER_BYTES.toLong())
    }

    fun append(buffer: ByteBuffer, timeUs: Long): Boolean {
        val frames = buffer.remaining() / frameBytes
        fun edge(ms: Int) = (((ms * 1000L - timeUs) * rate + 999_999L) / 1_000_000L)
            .coerceIn(0L, frames.toLong()).toInt()
        val start = edge(clip.startMs)
        val end = edge(clip.endMs)
        val count = minOf(end - start, maxFrames - written)
        if (count > 0) {
            val bytes = ByteArray(count * frameBytes)
            buffer.position(buffer.position() + start * frameBytes)
            buffer.get(bytes)
            if (volume < 100) {
                val samples = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                for (i in 0 until samples.limit()) samples.put(i, (samples.get(i) * volume / 100).toShort())
            }
            file.write(bytes)
            written += count
        }
        return written == maxFrames || end < frames
    }

    fun finish() {
        check(written > 0)
        val size = written * frameBytes
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(size + HEADER_BYTES - 8)
            .put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
            .putInt(rate).putInt(rate * frameBytes).putShort(frameBytes.toShort()).putShort(16)
            .put("data".toByteArray()).putInt(size)
        file.seek(0)
        file.write(header.array())
    }
}
