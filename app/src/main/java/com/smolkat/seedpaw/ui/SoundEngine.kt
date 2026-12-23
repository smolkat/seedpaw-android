package com.smolkat.seedpaw.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lightweight zero-asset PCM synthesizer generating warm marimba chimes, pounce pops,
 * coin clinks, and celebration fanfares directly in RAM with no disk writes or permissions.
 */
object SoundEngine {
    private const val SAMPLE_RATE = 22_050
    private val audioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SeedPaw-Audio").apply { isDaemon = true }
    }
    private val activeTracks = mutableListOf<AudioTrack>()

    @Volatile
    var muted: Boolean = false

    private val pentatonicHz = doubleArrayOf(
        523.25, // C5
        587.33, // D5
        659.25, // E5
        783.99, // G5
        880.00, // A5
        1046.50, // C6
        1174.66, // D6
        1318.51 // E6
    )

    private data class ToneNote(
        val startSec: Double,
        val durSec: Double,
        val freqHz: Double,
        val amp: Double = 0.28,
        val warmth: Double = 0.35
    )

    private val tapPcm by lazy { render(listOf(ToneNote(0.0, 0.035, 420.0, amp = 0.16, warmth = 0.1))) }
    private val purrPcm by lazy {
        render(
            listOf(
                ToneNote(0.00, 0.14, 392.00, amp = 0.20, warmth = 0.5),
                ToneNote(0.05, 0.18, 523.25, amp = 0.22, warmth = 0.45),
                ToneNote(0.11, 0.22, 659.25, amp = 0.20, warmth = 0.4)
            )
        )
    }
    private val coinPcm by lazy {
        render(
            listOf(
                ToneNote(0.00, 0.07, 987.77, amp = 0.22, warmth = 0.2),
                ToneNote(0.055, 0.16, 1318.51, amp = 0.25, warmth = 0.25)
            )
        )
    }
    private val levelUpPcm by lazy {
        render(
            listOf(
                ToneNote(0.00, 0.12, 523.25, amp = 0.24, warmth = 0.35),
                ToneNote(0.09, 0.12, 659.25, amp = 0.24, warmth = 0.35),
                ToneNote(0.18, 0.14, 783.99, amp = 0.26, warmth = 0.35),
                ToneNote(0.28, 0.34, 1046.50, amp = 0.30, warmth = 0.4)
            )
        )
    }
    private val fusionPcm by lazy {
        render(
            listOf(
                ToneNote(0.00, 0.14, 440.00, amp = 0.22, warmth = 0.45),
                ToneNote(0.08, 0.14, 554.37, amp = 0.22, warmth = 0.45),
                ToneNote(0.16, 0.16, 659.25, amp = 0.24, warmth = 0.4),
                ToneNote(0.25, 0.28, 880.00, amp = 0.28, warmth = 0.45),
                ToneNote(0.32, 0.36, 1108.73, amp = 0.24, warmth = 0.35)
            )
        )
    }
    private val pounceCache: Array<ShortArray> by lazy {
        Array(pentatonicHz.size) { idx ->
            val f = pentatonicHz[idx]
            render(
                listOf(
                    ToneNote(0.00, 0.09, f, amp = 0.25, warmth = 0.3),
                    ToneNote(0.03, 0.12, f * 1.5, amp = 0.14, warmth = 0.2)
                )
            )
        }
    }

    fun playTap() = playBuffer(tapPcm)
    fun playPurr() = playBuffer(purrPcm)
    fun playCoin() = playBuffer(coinPcm)
    fun playLevelUp() = playBuffer(levelUpPcm)
    fun playFusion() = playBuffer(fusionPcm)

    fun playPounce(combo: Int) {
        val idx = (combo - 1).coerceIn(0, pounceCache.lastIndex)
        playBuffer(pounceCache[idx])
    }

    private fun playBuffer(pcm: ShortArray) {
        if (muted || pcm.isEmpty()) return
        audioExecutor.execute {
            runCatching {
                pruneFinishedTracks()
                val byteCount = pcm.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(byteCount)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    track.release()
                    return@runCatching
                }
                track.write(pcm, 0, pcm.size)
                track.setNotificationMarkerPosition(pcm.size)
                track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(t: AudioTrack?) {
                        audioExecutor.execute {
                            runCatching {
                                activeTracks.remove(track)
                                track.stop()
                                track.release()
                            }
                        }
                    }

                    override fun onPeriodicNotification(t: AudioTrack?) = Unit
                })
                activeTracks.add(track)
                track.play()
            }
        }
    }

    private fun pruneFinishedTracks() {
        val it = activeTracks.iterator()
        while (it.hasNext()) {
            val t = it.next()
            if (t.playState != AudioTrack.PLAYSTATE_PLAYING || activeTracks.size > 6) {
                runCatching {
                    t.stop()
                    t.release()
                }
                it.remove()
                if (activeTracks.size <= 5) continue
            }
        }
    }

    private fun render(notes: List<ToneNote>): ShortArray {
        val maxSec = notes.maxOfOrNull { it.startSec + it.durSec } ?: 0.1
        val totalSamples = (maxSec * SAMPLE_RATE).roundToInt().coerceAtLeast(128)
        val mix = DoubleArray(totalSamples)
        for (n in notes) {
            val startIdx = (n.startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
            val len = (n.durSec * SAMPLE_RATE).roundToInt().coerceAtLeast(32)
            val attack = minOf(len / 8, 120)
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
