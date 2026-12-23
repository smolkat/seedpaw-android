package com.smolkat.seedpaw.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Reliable hardware-mixed SoundPool synthesizer.
 * Renders warm 22.05kHz PCM WAV samples once into app-private cacheDir and plays
 * cleanly with low latency across all Android API 26-35 devices and emulators.
 */
object SoundEngine {
    private const val SAMPLE_RATE = 22_050
    private val initExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SeedPaw-SoundInit").apply { isDaemon = true }
    }

    @Volatile
    var muted: Boolean = false

    @Volatile
    private var pool: SoundPool? = null
    private val soundIds = ConcurrentHashMap<String, Int>()
    private val readyIds = ConcurrentHashMap.newKeySet<Int>()

    private data class ToneNote(
        val startSec: Double,
        val durSec: Double,
        val freqHz: Double,
        val amp: Double = 0.34,
        val warmth: Double = 0.35
    )

    private val pentatonicHz = doubleArrayOf(
        523.25, 587.33, 659.25, 783.99, 880.00, 1046.50, 1174.66, 1318.51
    )

    fun init(context: Context) {
        if (pool != null) return
        val appCtx = context.applicationContext
        initExecutor.execute {
            if (pool != null) return@execute
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val sp = SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build()
                sp.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) readyIds.add(sampleId)
                }
                pool = sp

                val sfxDir = File(appCtx.cacheDir, "sfx_v2").apply { mkdirs() }
                loadSample(sp, sfxDir, "tap", render(listOf(
                    ToneNote(0.0, 0.045, 520.0, amp = 0.25, warmth = 0.15)
                )))
                loadSample(sp, sfxDir, "purr", render(listOf(
                    ToneNote(0.00, 0.14, 392.00, amp = 0.28, warmth = 0.50),
                    ToneNote(0.05, 0.18, 523.25, amp = 0.30, warmth = 0.45),
                    ToneNote(0.11, 0.22, 659.25, amp = 0.28, warmth = 0.40)
                )))
                loadSample(sp, sfxDir, "coin", render(listOf(
                    ToneNote(0.00, 0.08, 987.77, amp = 0.30, warmth = 0.22),
                    ToneNote(0.06, 0.18, 1318.51, amp = 0.32, warmth = 0.25)
                )))
                loadSample(sp, sfxDir, "levelup", render(listOf(
                    ToneNote(0.00, 0.12, 523.25, amp = 0.32, warmth = 0.35),
                    ToneNote(0.09, 0.12, 659.25, amp = 0.32, warmth = 0.35),
                    ToneNote(0.18, 0.14, 783.99, amp = 0.34, warmth = 0.35),
                    ToneNote(0.28, 0.36, 1046.50, amp = 0.38, warmth = 0.40)
                )))
                loadSample(sp, sfxDir, "fusion", render(listOf(
                    ToneNote(0.00, 0.14, 440.00, amp = 0.28, warmth = 0.45),
                    ToneNote(0.08, 0.14, 554.37, amp = 0.30, warmth = 0.45),
                    ToneNote(0.16, 0.16, 659.25, amp = 0.32, warmth = 0.40),
                    ToneNote(0.25, 0.28, 880.00, amp = 0.34, warmth = 0.45),
                    ToneNote(0.32, 0.38, 1108.73, amp = 0.30, warmth = 0.35)
                )))
                loadSample(sp, sfxDir, "boss_hit", render(listOf(
                    ToneNote(0.00, 0.07, 196.00, amp = 0.38, warmth = 0.55),
                    ToneNote(0.02, 0.09, 311.13, amp = 0.28, warmth = 0.30)
                )))
                loadSample(sp, sfxDir, "boss_win", render(listOf(
                    ToneNote(0.00, 0.11, 587.33, amp = 0.32, warmth = 0.35),
                    ToneNote(0.08, 0.11, 739.99, amp = 0.32, warmth = 0.35),
                    ToneNote(0.16, 0.13, 880.00, amp = 0.34, warmth = 0.35),
                    ToneNote(0.25, 0.38, 1174.66, amp = 0.38, warmth = 0.40)
                )))
                loadSample(sp, sfxDir, "scout_shake", render(listOf(
                    ToneNote(0.00, 0.07, 349.23, amp = 0.24, warmth = 0.35),
                    ToneNote(0.10, 0.08, 440.00, amp = 0.26, warmth = 0.35)
                )))
                pentatonicHz.forEachIndexed { idx, f ->
                    loadSample(sp, sfxDir, "pounce_$idx", render(listOf(
                        ToneNote(0.00, 0.09, f, amp = 0.32, warmth = 0.30),
                        ToneNote(0.03, 0.12, f * 1.5, amp = 0.18, warmth = 0.20)
                    )))
                }
            }
        }
    }

    fun playTap() = playKey("tap", 0.55f)
    fun playPurr() = playKey("purr", 0.85f)
    fun playCoin() = playKey("coin", 0.85f)
    fun playLevelUp() = playKey("levelup", 0.95f)
    fun playFusion() = playKey("fusion", 0.95f)
    fun playBossHit() = playKey("boss_hit", 0.90f)
    fun playBossWin() = playKey("boss_win", 0.95f)
    fun playScoutShake() = playKey("scout_shake", 0.75f)

    fun playPounce(combo: Int) {
        val idx = (combo - 1).coerceIn(0, pentatonicHz.lastIndex)
        playKey("pounce_$idx", 0.85f)
    }

    private fun playKey(key: String, vol: Float) {
        if (muted) return
        val sp = pool ?: return
        val id = soundIds[key] ?: return
        if (!readyIds.contains(id)) return
        runCatching { sp.play(id, vol, vol, 1, 0, 1.0f) }
    }

    private fun loadSample(sp: SoundPool, dir: File, key: String, pcm: ShortArray) {
        val wavFile = File(dir, "$key.wav")
        if (!wavFile.exists() || wavFile.length() < 64L) {
            writeWav(wavFile, pcm)
        }
        val id = sp.load(wavFile.absolutePath, 1)
        if (id > 0) soundIds[key] = id
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataBytes = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataBytes)
            put("WAVEfmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // PCM format
            putShort(1.toShort()) // Mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2) // Byte rate
            putShort(2.toShort()) // Block align
            putShort(16.toShort()) // Bits per sample
            put("data".toByteArray())
            putInt(dataBytes)
        }.array()
        val body = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (s in pcm) putShort(s)
        }.array()
        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(body)
        }
    }

    private fun render(notes: List<ToneNote>): ShortArray {
        val maxSec = notes.maxOfOrNull { it.startSec + it.durSec } ?: 0.1
        val totalSamples = (maxSec * SAMPLE_RATE).roundToInt().coerceAtLeast(256)
        val mix = DoubleArray(totalSamples)
        for (n in notes) {
            val startIdx = (n.startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
            val len = (n.durSec * SAMPLE_RATE).roundToInt().coerceAtLeast(32)
            val attack = minOf(len / 8, 100)
            for (i in 0 until len) {
                val outIdx = startIdx + i
                if (outIdx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val envAttack = if (i < attack) i.toDouble() / attack else 1.0
                val envDecay = exp(-t / (n.durSec * 0.36))
                val fund = sin(2.0 * PI * n.freqHz * t)
                val overtone = sin(2.0 * PI * n.freqHz * 2.0 * t) * n.warmth
                mix[outIdx] += (fund + overtone) * n.amp * envAttack * envDecay
            }
        }
        return ShortArray(totalSamples) { i ->
            (mix[i].coerceIn(-0.92, 0.92) * 32767.0).roundToInt().toShort()
        }
    }
}
