package app.sankalp.alarm

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAudioTest {
    @Test fun notificationWavCutsAtFrameBoundariesAndScalesBothChannels() {
        val file = File.createTempFile("sankalp-", ".wav")
        try {
            val clip = AlarmClip("quiet-song.audio", "Song", 3_000, 1_000, 2_000)
            fun frames(count: Int, sample: Int): ByteBuffer {
                val data = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN)
                repeat(count) { data.putShort(sample.toShort()).putShort((-sample).toShort()) }
                data.flip()
                return data
            }
            RandomAccessFile(file, "rw").use {
                val wave = WaveClip(it, 8_000, 2, clip, 50)
                assertFalse(wave.append(frames(4_000, 80), 750_000))
                assertTrue(wave.append(frames(8_000, 150), 1_250_000))
                wave.finish()
            }
            val bytes = file.readBytes()
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF", String(bytes, 0, 4))
            assertEquals("WAVE", String(bytes, 8, 4))
            assertEquals(8_000, data.getInt(24))
            assertEquals(32_000, data.getInt(40))
            assertEquals(32_044, bytes.size)
            fun sample(frame: Int, channel: Int) = data.getShort(44 + frame * 4 + channel * 2).toInt()
            assertEquals(40, sample(0, 0))
            assertEquals(-40, sample(1_999, 1))
            assertEquals(75, sample(2_000, 0))
            assertEquals(-75, sample(7_999, 1))
        } finally {
            file.delete()
        }
    }
}
