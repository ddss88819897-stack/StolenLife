package kr.paranos.stolenlife.feedback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kr.paranos.stolenlife.viewmodel.Wave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 효과음 합성기. 소리 파일 없이 목소리(voice)를 여러 개 겹쳐 소리 하나를 만든다.
 *
 * 목소리 하나는 파형 · 시작 음높이 · 끝 음높이(미끄러짐) · 올라오는 시간 · 사라지는 시간으로 정해진다.
 * 잡음 파형은 저역/고역 필터를 지나 종이 소리 · 셔터 · 철컥 같은 질감을 낸다.
 * 마지막에 아주 짧은 잔향(작은 방에 울리는 느낌)을 얹어 PC 스피커 삑 소리보다 덜 납작하게 들리게 한다.
 *
 * 무엇을 어떻게 겹칠지는 [SoundBank] 가 정한다. 소리가 없을 때는 트랙을 멈추고 스레드도 잠든다.
 */
class ToneSynth {

    /** 목소리 한 개의 설계도. */
    data class Voice(
        val frequency: Float,
        val seconds: Float,
        val wave: Wave = Wave.SQUARE,
        val volume: Float = 0.035f,
        val delayMs: Long = 0,
        /** 끝날 때의 음높이. 0 이면 미끄러지지 않는다. */
        val toFrequency: Float = 0f,
        /** 소리가 다 올라오는 데 걸리는 시간 */
        val attackMs: Float = 2f,
        /** 잡음 전용: 이 주파수 위만 남긴다(0 이면 끔) */
        val highPass: Float = 0f,
        /** 잡음 전용: 이 주파수 아래만 남긴다(0 이면 끔) */
        val lowPass: Float = 0f,
    )

    private class Playing(val spec: Voice, val start: Long, val length: Long) {
        var phase = 0.0
        var lp = 0.0
        var hpIn = 0.0
        var hpOut = 0.0
        val glide = if (spec.toFrequency > 0f) ln(spec.toFrequency.toDouble() / spec.frequency) else 0.0
        val attack = (spec.attackMs * RATE / 1000f).toLong().coerceAtLeast(1)
        val lpCoef = if (spec.lowPass > 0f) 1.0 - exp(-2.0 * PI * spec.lowPass / RATE) else 1.0
        val hpCoef = if (spec.highPass > 0f) RATE / (RATE + 2.0 * PI * spec.highPass) else 0.0
    }

    private val lock = Object()
    private val voices = ArrayList<Playing>()
    private var clock = 0L
    private var running = true

    // 잔향: 지연선 두 개를 섞는다(작은 방 정도).
    private val echoA = DoubleArray((RATE * 0.083).toInt())
    private val echoB = DoubleArray((RATE * 0.127).toInt())
    private var echoIndexA = 0
    private var echoIndexB = 0
    private var tail = 0

    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setBufferSizeInBytes(
            maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), CHUNK * 4),
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()

    private val worker = Thread(::loop, "stolenlife-tone").apply {
        isDaemon = true
        start()
    }

    /** 웹판 snd(f, d, type, v) 그대로. */
    fun play(frequency: Float, seconds: Float, wave: Wave, volume: Float, delayMs: Long = 0) =
        play(listOf(Voice(frequency, seconds, wave, volume, delayMs)))

    /** 목소리 여러 개를 한 번에 겹쳐 낸다. [gain] 은 설정의 크기 배율. */
    fun play(parts: List<Voice>, gain: Float = 1f) {
        if (gain <= 0f) return
        synchronized(lock) {
            for (v in parts) {
                val start = clock + v.delayMs * RATE / 1000
                val length = (v.seconds * RATE).toLong().coerceAtLeast(1)
                voices += Playing(v.copy(volume = v.volume * gain), start, length)
            }
            tail = TAIL_SAMPLES
            lock.notifyAll()
        }
    }

    fun release() {
        synchronized(lock) {
            running = false
            lock.notifyAll()
        }
        worker.join(200)
        runCatching { track.stop() }
        track.release()
    }

    private fun loop() {
        val buffer = ShortArray(CHUNK)
        var playing = false
        while (true) {
            synchronized(lock) {
                while (running && voices.isEmpty() && tail <= 0) {
                    if (playing) {
                        runCatching { track.pause(); track.flush() }
                        playing = false
                    }
                    lock.wait()
                }
                if (!running) return
                render(buffer)
            }
            if (!playing) {
                runCatching { track.play() }
                playing = true
            }
            track.write(buffer, 0, buffer.size)
        }
    }

    /** lock 안에서만 부른다. */
    private fun render(buffer: ShortArray) {
        for (i in buffer.indices) {
            val now = clock + i
            var dry = 0.0
            for (p in voices) {
                if (now < p.start || now >= p.start + p.length + RATE / 50) continue
                val age = now - p.start
                val t = age.toDouble() / p.length
                // 지수 감쇠(웹판 exponentialRampToValueAtTime) + 짧은 상승
                val decay = (FLOOR / p.spec.volume).toDouble().pow(minOf(1.0, t))
                val env = p.spec.volume * decay * minOf(1.0, age.toDouble() / p.attack)
                dry += sample(p, t) * env
            }
            // 잔향: 마른 소리를 지연선에 넣고, 두 지연선 출력을 조금 섞어 되먹인다.
            val a = echoA[echoIndexA]
            val b = echoB[echoIndexB]
            echoA[echoIndexA] = dry + (a + b) * 0.5 * ECHO_FEEDBACK
            echoB[echoIndexB] = dry + (a - b) * 0.5 * ECHO_FEEDBACK
            echoIndexA = (echoIndexA + 1) % echoA.size
            echoIndexB = (echoIndexB + 1) % echoB.size
            val mix = dry + (a + b) * ECHO_MIX
            buffer[i] = (tanh(mix * HEADROOM) * Short.MAX_VALUE).toInt().toShort()
        }
        clock += buffer.size
        voices.removeAll { it.start + it.length + RATE / 50 <= clock }
        if (voices.isEmpty()) tail -= buffer.size
    }

    private fun sample(p: Playing, t: Double): Double {
        val f = if (p.glide != 0.0) p.spec.frequency * exp(p.glide * t) else p.spec.frequency.toDouble()
        p.phase = (p.phase + f / RATE) % 1.0
        val raw = when (p.spec.wave) {
            Wave.SQUARE -> if (p.phase < 0.5) 1.0 else -1.0
            Wave.SAWTOOTH -> 2.0 * p.phase - 1.0
            Wave.TRIANGLE -> 1.0 - 4.0 * abs(p.phase - 0.5)
            Wave.SINE -> sin(2.0 * PI * p.phase)
            Wave.NOISE -> Random.nextDouble() * 2 - 1
        }
        var x = raw
        if (p.spec.lowPass > 0f) {
            p.lp += p.lpCoef * (x - p.lp)
            x = p.lp
        }
        if (p.spec.highPass > 0f) {
            val out = p.hpCoef * (p.hpOut + x - p.hpIn)
            p.hpIn = x
            p.hpOut = out
            x = out
        }
        return x
    }

    private companion object {
        const val RATE = 22_050
        const val CHUNK = 256
        const val FLOOR = 0.0001f

        /** WebAudio 0.035 는 폰 스피커에서 거의 안 들린다. 5배로 키우고 tanh 로 눌러 담는다. */
        const val HEADROOM = 5.0

        const val ECHO_FEEDBACK = 0.42
        const val ECHO_MIX = 0.16

        /** 마지막 목소리가 끝난 뒤 잔향이 다 사라질 때까지 더 돌리는 길이 */
        const val TAIL_SAMPLES = RATE * 6 / 10
    }
}
