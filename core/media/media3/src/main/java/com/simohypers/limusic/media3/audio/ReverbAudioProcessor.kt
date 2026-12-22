package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The six rooms of desktop's Tempo, Pitch & Reverb dialog, by name. [delayScale] stretches the
 * filter delays and [feedback] sets how long the tail rings, which is all a room is here.
 */
enum class ReverbRoom(val delayScale: Double, val feedback: Double, val label: String) {
    SMALL_ROOM(0.65, 0.70, "Small room"),
    MEDIUM_ROOM(0.80, 0.74, "Medium room"),
    LARGE_ROOM(1.00, 0.78, "Large room"),
    MEDIUM_HALL(1.20, 0.82, "Medium hall"),
    LARGE_HALL(1.45, 0.85, "Large hall"),
    PLATE(1.00, 0.90, "Plate"),
    ;

    companion object {
        fun of(name: String): ReverbRoom = entries.firstOrNull { it.name == name } ?: LARGE_ROOM
    }
}

/**
 * Media3 [AudioProcessor] applying a reverb: four parallel damped comb filters wet-mixed against
 * the dry signal.
 *
 * Desktop gets its room from a generated impulse response convolved in mpv; convolution needs an
 * FFT per buffer, so this uses the cheaper feedback network instead — same knobs (room, amount),
 * same audible job, no DSP library. Each comb's feedback passes a one-pole lowpass, which is what
 * keeps the tail from ringing metallic.
 *
 * Follows the shape [EqualizerAudioProcessor] established: the settings are read fresh on every
 * buffer so a change made while music is playing is audible immediately; one instance per player;
 * PCM 16-bit only.
 */
@UnstableApi
class ReverbAudioProcessor(
    private val room: () -> ReverbRoom,
    private val amount: () -> Float,
) : BaseAudioProcessor() {
    private var sampleRate = 0
    private var channelCount = 0

    /** The room the delay lines below were built from; compared by identity, never by value. */
    private var appliedRoom: ReverbRoom? = null

    /** The applied room's comb feedback, cached so [process] does not unwrap a nullable. */
    private var feedback = 0.0f

    /** Delay length in samples per comb. */
    private var combDelays = IntArray(0)

    /** Where each comb's line starts in [lines], channel-major. */
    private var combOffsets = IntArray(0)

    /** The comb delay lines, then the per-comb lowpass state, both channel-major. */
    private var lines = FloatArray(0)
    private var lowpass = FloatArray(0)
    private var writePos = IntArray(0)

    /** True while the mix asks for nothing, which is the whole of playback for most users. */
    private var bypass = true

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        appliedRoom = null
        return inputAudioFormat
    }

    override fun onFlush() {
        lines.fill(0.0f)
        lowpass.fill(0.0f)
    }

    override fun onReset() {
        lines = FloatArray(0)
        lowpass = FloatArray(0)
        combDelays = IntArray(0)
        combOffsets = IntArray(0)
        writePos = IntArray(0)
        appliedRoom = null
        feedback = 0.0f
        bypass = true
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val output = replaceOutputBuffer(remaining)
        val wet = amount().coerceIn(0f, 1f)
        bypass = wet <= 0f
        syncRoom()

        if (bypass) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        var channel = 0
        while (inputBuffer.remaining() >= 2) {
            val x = inputBuffer.short / 32768f
            // Clamped like the other processors: an unclamped peak wraps through toShort and
            // cracks, and the comb bank's steady-state gain is divided out so wet stays near dry.
            output.putShort((process(x, channel, wet) * 32768f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            channel++
            if (channel == channelCount) channel = 0
        }
        // PCM16 frames are always an even number of bytes, so this should never fire. It is here
        // because the contract is to consume the whole input.
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        output.flip()
    }

    /** Rebuild the delay lines if — and only if — the supplied room is a different one. */
    private fun syncRoom() {
        val next = room()
        if (next === appliedRoom) return
        appliedRoom = next
        combDelays = IntArray(COMBS) { ((COMB_MS[it] * next.delayScale * sampleRate / 1000).coerceAtLeast(1.0)).toInt() }
        combOffsets = IntArray(COMBS) { c -> combDelays.take(c).sum() }
        writePos = IntArray(COMBS * channelCount)
        lines = FloatArray((combOffsets[COMBS - 1] + combDelays[COMBS - 1]) * channelCount)
        lowpass = FloatArray(COMBS * channelCount)
        feedback = next.feedback.toFloat()
    }

    /** One sample of one channel through the comb bank. */
    private fun process(x: Float, channel: Int, wet: Float): Float {
        var acc = 0f
        for (c in 0 until COMBS) {
            val base = c * channelCount + channel
            val len = combDelays[c]
            val offset = combOffsets[c] * channelCount
            val pos = writePos[base]
            val delayed = lines[offset + pos]
            // The lowpass in the loop damps the highs each pass, so the tail darkens as it rings.
            lowpass[base] += (delayed - lowpass[base]) * DAMP
            val echoed = x + feedback * lowpass[base]
            lines[offset + pos] = echoed
            writePos[base] = (pos + 1) % len
            acc += echoed
        }
        // /(1 + feedback) is the comb bank's steady-state gain, so a sustained note comes out at
        // dry level instead of clipping; the tail keeps its shape, just scaled with it.
        val reverberant = acc / (COMBS * (1f + feedback))
        return x * (1f - wet) + reverberant * wet
    }

    private companion object {
        const val COMBS = 4

        // Schroeder's classic comb delays in milliseconds.
        val COMB_MS = doubleArrayOf(29.7, 37.1, 41.1, 43.7)
        const val DAMP = 0.4f
    }
}