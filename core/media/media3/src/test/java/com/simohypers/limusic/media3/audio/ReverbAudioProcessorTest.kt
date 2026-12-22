package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ReverbAudioProcessorTest {
    private fun run(
        room: ReverbRoom,
        amount: Float,
        samples: ShortArray,
    ): ShortArray {
        val processor = ReverbAudioProcessor({ room }, { amount })
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        return ShortArray(output.remaining() / 2) { output.short }
    }

    @Test
    fun dryPassesThroughUnchanged() {
        val input = shortArrayOf(10000, -10000, 5000, 5000)
        assertEquals(input.toList(), run(ReverbRoom.LARGE_ROOM, 0f, input).toList())
    }

    @Test
    fun aClickRingsAfterTheInputEnds() {
        // One impulse then silence: past the first second the dry signal is silent, the room is not.
        val input = ShortArray(4_000) { if (it == 0) 20_000.toShort() else 0 }
        assertTrue(run(ReverbRoom.LARGE_HALL, 0.5f, input).drop(2_000).any { it != 0.toShort() })
        assertTrue(run(ReverbRoom.LARGE_HALL, 0f, input).drop(2_000).all { it == 0.toShort() })
    }

    @Test
    fun roomsDiffer() {
        val input = ShortArray(4_000) { if (it == 0) 20_000.toShort() else 0 }
        assertTrue(run(ReverbRoom.SMALL_ROOM, 0.5f, input).toList() != run(ReverbRoom.LARGE_HALL, 0.5f, input).toList())
    }
}