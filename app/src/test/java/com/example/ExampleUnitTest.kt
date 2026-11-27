package com.example

import com.pocketaudio.app.model.PlaybackState
import com.pocketaudio.app.util.FileNameSanitizer
import com.pocketaudio.app.util.JsonParsers
import com.pocketaudio.app.util.WallpaperConverter
import com.pocketaudio.app.util.WavTranscoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ExampleUnitTest {

    @Test
    fun sanitizeName_stripsVietnameseAccentsAndTruncates() {
        assertEquals(
            "Dem_Dong_Ha_Noi.wav",
            FileNameSanitizer.sanitizeAudioFileName("Đêm Đông Hà Nội.mp3")
        )
        assertEquals(
            "Bai_hat_dac_biet_123.wav",
            FileNameSanitizer.sanitizeAudioFileName("  Bài hát đặc biệt @#$ 123!.flac ")
        )
        assertEquals(
            "file.wav",
            FileNameSanitizer.sanitizeAudioFileName("...@@@...")
        )

        // Wallpaper has no extension
        assertEquals(
            "Anh_nen_ST7789",
            FileNameSanitizer.sanitizeWallpaperName("Ảnh nền ST7789.png")
        )

        // Stem truncation to 24 chars max
        val longInput = "abcdefghijklmnopqrstuvwxyz1234567890.mp3"
        val sanitizedLong = FileNameSanitizer.sanitizeAudioFileName(longInput)
        val stem = sanitizedLong.substringBeforeLast(".")
        assertEquals(24, stem.length)
        assertTrue(FileNameSanitizer.isFirmwareSafeName(sanitizedLong))
    }

    @Test
    fun firmwareSafeName_matchesWebServerCContract() {
        assertTrue(FileNameSanitizer.isFirmwareSafeName("track_01-demo.wav"))
        assertTrue(FileNameSanitizer.isFirmwareSafeName("wallpaper_1"))
        assertFalse(FileNameSanitizer.isFirmwareSafeName(".hidden.wav"))
        assertFalse(FileNameSanitizer.isFirmwareSafeName(""))
        assertFalse(FileNameSanitizer.isFirmwareSafeName("a".repeat(41)))
        assertFalse(FileNameSanitizer.isFirmwareSafeName("bad/name.wav"))
        assertFalse(FileNameSanitizer.isFirmwareSafeName("bad name.wav"))
    }

    @Test
    fun hostValidation_acceptsValidIpv4AndHostname() {
        assertEquals("192.168.1.50", FileNameSanitizer.normalizeAndValidateHost("192.168.1.50"))
        assertEquals("192.168.1.50:80", FileNameSanitizer.normalizeAndValidateHost("http://192.168.1.50:80/"))
        assertEquals("musicplayer.local", FileNameSanitizer.normalizeAndValidateHost("musicplayer.local"))
        assertNull(FileNameSanitizer.normalizeAndValidateHost("999.999.1.1"))
        assertNull(FileNameSanitizer.normalizeAndValidateHost("not a host"))
    }

    @Test
    fun rgb565Conversion_producesExact153600BytesLittleEndian() {
        val width = WallpaperConverter.TARGET_WIDTH
        val height = WallpaperConverter.TARGET_HEIGHT
        val rgba = ByteArray(width * height * 4)

        // Pixel 0: Pure Red (R=255, G=0, B=0) -> RGB565 = 0xF800 -> LE: 0x00, 0xF8
        rgba[0] = 255.toByte()
        rgba[1] = 0
        rgba[2] = 0
        rgba[3] = 255.toByte()

        // Pixel 1: Pure Green (R=0, G=255, B=0) -> RGB565 = 0x07E0 -> LE: 0xE0, 0x07
        rgba[4] = 0
        rgba[5] = 255.toByte()
        rgba[6] = 0
        rgba[7] = 255.toByte()

        // Pixel 2: Pure Blue (R=0, G=0, B=255) -> RGB565 = 0x001F -> LE: 0x1F, 0x00
        rgba[8] = 0
        rgba[9] = 0
        rgba[10] = 255.toByte()
        rgba[11] = 255.toByte()

        val rgb565NoDither = WallpaperConverter.rgbaToRgb565Le(rgba, width, height, dither = false)
        assertEquals(153600, rgb565NoDither.size)

        // Check Pixel 0 (0xF800 in little-endian)
        assertEquals(0x00, rgb565NoDither[0].toInt() and 0xFF)
        assertEquals(0xF8, rgb565NoDither[1].toInt() and 0xFF)

        // Check Pixel 1 (0x07E0 in little-endian)
        assertEquals(0xE0, rgb565NoDither[2].toInt() and 0xFF)
        assertEquals(0x07, rgb565NoDither[3].toInt() and 0xFF)

        // Check Pixel 2 (0x001F in little-endian)
        assertEquals(0x1F, rgb565NoDither[4].toInt() and 0xFF)
        assertEquals(0x00, rgb565NoDither[5].toInt() and 0xFF)

        // Verify dithered output also produces exact 153600 bytes
        val rgb565Dither = WallpaperConverter.rgbaToRgb565Le(rgba, width, height, dither = true)
        assertEquals(153600, rgb565Dither.size)
    }

    @Test
    fun wavHeader_matches44100Hz16BitMonoSpec() {
        val pcmBytes = 88200L // 1 second of 44.1 kHz 16-bit mono
        val header = WavTranscoder.buildWavHeader(pcmBytes)
        assertEquals(44, header.size)

        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val riff = ByteArray(4).also { buf.get(it) }
        assertEquals("RIFF", String(riff, Charsets.US_ASCII))
        assertEquals((36L + pcmBytes).toInt(), buf.int)

        val wave = ByteArray(4).also { buf.get(it) }
        assertEquals("WAVE", String(wave, Charsets.US_ASCII))

        val fmt = ByteArray(4).also { buf.get(it) }
        assertEquals("fmt ", String(fmt, Charsets.US_ASCII))
        assertEquals(16, buf.int) // fmt chunk size
        assertEquals(1, buf.short.toInt()) // PCM format = 1
        assertEquals(1, buf.short.toInt()) // Mono = 1 channel
        assertEquals(44100, buf.int) // Sample rate = 44100 Hz
        assertEquals(88200, buf.int) // Byte rate = 44100 * 1 * 2
        assertEquals(2, buf.short.toInt()) // Block align = 2
        assertEquals(16, buf.short.toInt()) // Bits per sample = 16

        val dataTag = ByteArray(4).also { buf.get(it) }
        assertEquals("data", String(dataTag, Charsets.US_ASCII))
        assertEquals(pcmBytes.toInt(), buf.int)
    }

    @Test
    fun jsonParsers_parseStatusTracksAndErrorsCorrectly() {
        val statusJson = """
            {
              "player": {"state":"playing","track":"chill_beat.wav","position_s":35,"duration_s":180,"volume":65},
              "display": {"brightness":90},
              "sd": {"ok":true,"free_mb":12400,"total_mb":16384},
              "wifi": {"rssi":-58,"ip":"192.168.1.42"},
              "bt": {"connected":true,"device":"Marshall Emberton"},
              "transfer": {"active":false,"type":"","name":"","percent":0}
            }
        """.trimIndent()

        val status = JsonParsers.parseDeviceStatus(statusJson)
        assertEquals(PlaybackState.PLAYING, status.player.state)
        assertEquals("chill_beat.wav", status.player.track)
        assertEquals(35, status.player.positionS)
        assertEquals(180, status.player.durationS)
        assertEquals(65, status.player.volume)
        assertEquals(90, status.display.brightness)
        assertTrue(status.sd.ok)
        assertEquals(12400, status.sd.freeMb)
        assertEquals(16384, status.sd.totalMb)
        assertEquals(-58, status.wifi.rssi)
        assertEquals("192.168.1.42", status.wifi.ip)
        assertTrue(status.bt.connected)
        assertEquals("Marshall Emberton", status.bt.device)

        val tracksJson = """
            {"tracks":[{"name":"song_a.wav","size":10485760},{"name":"song_b.wav","size":5242880}]}
        """.trimIndent()
        val tracks = JsonParsers.parseTracks(tracksJson)
        assertEquals(2, tracks.size)
        assertEquals("song_a.wav", tracks[0].name)
        assertEquals(10485760L, tracks[0].sizeBytes)
        assertEquals("10.0 MB", tracks[0].formattedSizeMb)

        val errResp = JsonParsers.parseCommandOrErrorResponse("""{"ok":false,"error":"ESP32-C3 is not responding"}""")
        assertFalse(errResp.ok)
        assertNotNull(errResp.error)
        assertEquals("ESP32-C3 is not responding", errResp.error)
    }

    @Test
    fun wavGain_halfGainHalvesSampleAmplitudeExactly() {
        val inputSamples = shortArrayOf(20000, -20000, 16384, -16384, 0)
        val outBytes = WavTranscoder.convertPcmToMono44kLe(
            interleavedPcm = inputSamples,
            inputSampleRate = 44100,
            inputChannels = 1,
            gain = 0.5f
        )
        assertEquals(inputSamples.size * 2, outBytes.size)
        val shortBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(10000, shortBuf.get(0).toInt())
        assertEquals(-10000, shortBuf.get(1).toInt())
        assertEquals(8192, shortBuf.get(2).toInt())
        assertEquals(-8192, shortBuf.get(3).toInt())
        assertEquals(0, shortBuf.get(4).toInt())
    }

    @Test
    fun wavGain_unityGainLeavesSamplesUnchanged() {
        val inputSamples = shortArrayOf(12345, -12345, 32767, -32768, 0)
        val outBytes = WavTranscoder.convertPcmToMono44kLe(
            interleavedPcm = inputSamples,
            inputSampleRate = 44100,
            inputChannels = 1,
            gain = 1.0f
        )
        assertEquals(inputSamples.size * 2, outBytes.size)
        val shortBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (i in inputSamples.indices) {
            assertEquals(inputSamples[i].toInt(), shortBuf.get(i).toInt())
        }
    }

    @Test
    fun wavGain_boostAboveOneClampsNearFullScaleWithoutOverflow() {
        val inputSamples = shortArrayOf(30000, -30000, 32767, -32768)
        val outBytes = WavTranscoder.convertPcmToMono44kLe(
            interleavedPcm = inputSamples,
            inputSampleRate = 44100,
            inputChannels = 1,
            gain = 1.5f
        )
        assertEquals(inputSamples.size * 2, outBytes.size)
        val shortBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(32767, shortBuf.get(0).toInt())
        assertEquals(-32768, shortBuf.get(1).toInt())
        assertEquals(32767, shortBuf.get(2).toInt())
        assertEquals(-32768, shortBuf.get(3).toInt())
    }
}
