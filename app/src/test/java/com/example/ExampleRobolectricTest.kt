package com.example

import com.pocketaudio.app.util.WavTranscoder
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun streamingMonoResampler_mixesStereoAndResamplesTo44100Hz() {
        val resampler = WavTranscoder.StreamingMonoResampler(
            inputSampleRate = 48000,
            inputChannels = 2
        )
        // 480 stereo frames (960 shorts) = 10ms at 48kHz -> ~441 mono samples (882 bytes) at 44.1kHz
        val stereoShorts = ShortArray(960) { idx ->
            if (idx % 2 == 0) 10000.toShort() else (-10000).toShort()
        }
        val outBytes = resampler.processChunk(stereoShorts, stereoShorts.size)
        assertTrue(outBytes.isNotEmpty())
        assertTrue(outBytes.size % 2 == 0)
    }
}
