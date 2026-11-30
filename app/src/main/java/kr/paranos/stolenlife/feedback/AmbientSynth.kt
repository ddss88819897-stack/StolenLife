package kr.paranos.stolenlife.feedback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kr.paranos.stolenlife.viewmodel.Bgm
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 배경음 합성기. 소리 파일 없이 챕터 분위기를 실시간으로 만든다.
 *
 * 한 장면은 다섯 겹으로 이뤄진다.
 *  - 패드: 낮은 화음. 음마다 아주 조금 어긋난 쌍을 겹쳐 느리게 맥놀이(울렁임)가 생긴다.
 *  - 잡음: 저역만 남긴 백색 잡음을 느리게 부풀렸다 줄여 파도 · 바람 · 냉각기 소리를 낸다.
 *  - 점음: 몇 초에 한 번 떨어지는 오르골 · 물방울 소리. 음은 매번 무작위.
 *  - 박: 벽시계 째깍 · 심장 박동.
 *  - 사이렌: 3장에서만, 아주 멀리.
 *
 * 장면이 바뀌면 1초쯤 걸려 사라졌다가 새 장면이 천천히 올라온다.
 * [Bgm.NONE] 이면 소리가 다 빠진 뒤 트랙을 멈추고 스레드도 잠든다.
 */
class AmbientSynth {

    private class Mood(
        val pad: FloatArray,
        val padLevel: Float,
        /** 쌍으로 겹친 음 사이의 차이(Hz). 클수록 빨리 울렁인다. */
        val beat: Float,
        val noiseLevel: Float,
        val noiseCutoff: Float,
        /** 잡음이 한 번 부풀었다 가라앉는 데 걸리는 초 */
        val swell: Float,
        val hum: Float = 0f,
        val humLevel: Float = 0f,
        val notes: FloatArray = FloatArray(0),
        val noteGap: ClosedFloatingPointRange<Float> = 3f..6f,
        val noteLevel: Float = 0f,
        val noteDecay: Float = 1f,
        /** 늘어진 테이프처럼 음 높이가 흔들리는 정도 */
        val wow: Float = 0f,
        val tickEvery: Float = 0f,
        val tickLevel: Float = 0f,
        val heartEvery: Float = 0f,
        val heartLevel: Float = 0f,
        val siren: Float = 0f,
        /**
         * 화음 진행. [pad] 대신 이 화음들을 [chordSeconds] 마다 차례로 돈다.
         * 화음끼리 음 개수가 같아야 하고, 바뀔 때는 1.5초쯤 걸려 미끄러지듯 넘어간다.
         */
        val chords: List<FloatArray> = emptyList(),
        val chordSeconds: Float = 8f,
        /** 화음 밑음을 한 옥타브 아래로 짚는 낮은 베이스. 0 이면 없음 */
        val bassEvery: Float = 0f,
        val bassLevel: Float = 0f,
        /** 잔향(넓은 공간)의 양 */
        val space: Float = 0.25f,
    ) {
        val progression: List<FloatArray> get() = chords.ifEmpty { listOf(pad) }
    }

    private class Note(val frequency: Float, val start: Long, val level: Float, val decay: Float) {
        var phase = 0.0
    }

    private val lock = Object()
    private var requested = Bgm.NONE

    /** 설정의 배경음 크기(기준 1.0). 바뀌면 0.2초쯤 걸려 따라간다. */
    @Volatile
    private var volume = 1f
    private var volumeNow = 1.0
    private var running = true

    private var current: Mood? = null
    private var currentId = Bgm.NONE
    private var gain = 0.0
    private var target = 0.0

    private var clock = 0L
    private val padPhases = DoubleArray(16)
    private val padNow = DoubleArray(8)
    private var chordIndex = 0
    private var nextChord = 0L
    private var bassPhase = 0.0
    private var bassStart = Long.MIN_VALUE
    private var bassFrequency = 55.0
    private var nextBass = 0L

    // 잔향: 빗살 지연선 4개 + 전대역 통과 2개(슈뢰더 방식). 22.05kHz 기준 길이.
    private val combs = arrayOf(DoubleArray(558), DoubleArray(594), DoubleArray(638), DoubleArray(678))
    private val combIndex = IntArray(4)
    private val combDamp = DoubleArray(4)
    private val allpasses = arrayOf(DoubleArray(278), DoubleArray(112))
    private val allpassIndex = IntArray(2)
    private var lowpass = 0.0
    private var sirenPhase = 0.0
    private var humPhase = 0.0
    private val notes = ArrayList<Note>()
    private var nextNote = 0L

    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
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
            maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), CHUNK * 8),
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()

    private val worker = Thread(::loop, "stolenlife-ambient").apply {
        isDaemon = true
        start()
    }

    fun set(bgm: Bgm) {
        synchronized(lock) {
            requested = bgm
            lock.notifyAll()
        }
    }

    fun setVolume(gain: Float) {
        volume = gain.coerceIn(0f, 3f)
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
                while (running && requested == Bgm.NONE && current == null) {
                    if (playing) {
                        runCatching { track.pause(); track.flush() }
                        playing = false
                    }
                    lock.wait()
                }
                if (!running) return
                steer()
            }
            render(buffer)
            if (!playing) {
                runCatching { track.play() }
                playing = true
            }
            track.write(buffer, 0, buffer.size)
        }
    }

    /** 요청과 지금 장면이 다르면 먼저 소리를 내리고, 다 내려간 뒤에 갈아 끼운다. lock 안에서 부른다. */
    private fun steer() {
        if (requested == currentId) {
            target = if (current != null) 1.0 else 0.0
            return
        }
        target = 0.0
        if (gain < 0.002 || current == null) {
            currentId = requested
            current = moodOf(requested)
            notes.clear()
            nextNote = clock + RATE * 2L
            current?.let { m ->
                chordIndex = 0
                nextChord = clock + (m.chordSeconds * RATE).toLong()
                m.progression[0].forEachIndexed { k, f -> padNow[k] = f.toDouble() }
                nextBass = clock + RATE
            }
            gain = 0.0
            target = if (current != null) 1.0 else 0.0
        }
    }

    private fun render(buffer: ShortArray) {
        val mood = current
        if (mood == null) {
            buffer.fill(0)
            clock += buffer.size
            return
        }
        val noiseCoef = 1.0 - exp(-2.0 * PI * mood.noiseCutoff / RATE)
        val noiseNorm = 1.0 / sqrt(noiseCoef)
        // 올라올 때는 천천히(약 2.5초), 사라질 때는 빨리(약 0.6초)
        val fade = if (target > gain) 1.0 / (RATE * 2.5) else 1.0 / (RATE * 0.6)

        for (i in buffer.indices) {
            val n = clock + i
            val sec = n.toDouble() / RATE
            gain += (target - gain) * fade * 4.0
            volumeNow += (volume - volumeNow) * VOLUME_SLEW
            val wow = 1.0 + mood.wow * sin(TAU * 0.31 * sec)

            // ── 화음 진행: 때가 되면 다음 화음으로, 음마다 천천히 미끄러져 간다
            val progression = mood.progression
            if (progression.size > 1 && n >= nextChord) {
                chordIndex = (chordIndex + 1) % progression.size
                nextChord = n + (mood.chordSeconds * RATE).toLong()
            }
            val chord = progression[chordIndex]

            // ── 패드
            var pad = 0.0
            for (k in chord.indices) {
                padNow[k] += (chord[k] - padNow[k]) * CHORD_GLIDE
                val swellK = 0.6 + 0.4 * sin(TAU * (0.045 + 0.017 * k) * sec + k)
                for (side in 0..1) {
                    val index = k * 2 + side
                    val f = padNow[k] * wow + if (side == 0) -mood.beat / 2 else mood.beat / 2
                    padPhases[index] = (padPhases[index] + f / RATE) % 1.0
                    // 사인 + 옅은 2배음: 오르간처럼 조금 더 따뜻하게
                    val ph = TAU * padPhases[index]
                    pad += (sin(ph) + 0.18 * sin(2 * ph)) * swellK
                }
            }
            var mix = pad * mood.padLevel / (chord.size * 2)

            // ── 베이스: 화음 밑음 한 옥타브 아래를 둥- 하고 짚는다
            if (mood.bassEvery > 0f) {
                if (n >= nextBass) {
                    bassStart = n
                    bassFrequency = chord[0] / 2.0
                    nextBass = n + (mood.bassEvery * RATE).toLong()
                }
                val age = (n - bassStart).toDouble()
                if (age >= 0 && age < RATE * 3) {
                    bassPhase = (bassPhase + bassFrequency / RATE) % 1.0
                    val env = exp(-age / (0.9 * RATE)) * minOf(1.0, age / (0.03 * RATE))
                    mix += sin(TAU * bassPhase) * env * mood.bassLevel
                }
            }

            // ── 웅웅거림(냉각기)
            if (mood.humLevel > 0f) {
                humPhase = (humPhase + mood.hum / RATE) % 1.0
                mix += (sin(TAU * humPhase) + 0.35 * sin(TAU * 2 * humPhase) + 0.15 * sin(TAU * 3 * humPhase)) * mood.humLevel
            }

            // ── 잡음(파도 · 바람 · 테이프)
            val white = Random.nextDouble() * 2 - 1
            lowpass += noiseCoef * (white - lowpass)
            val swell = 0.5 + 0.5 * sin(TAU * sec / mood.swell)
            mix += lowpass * noiseNorm * mood.noiseLevel * (0.25 + 0.75 * swell * swell)

            // ── 점음(오르골 · 물방울)
            if (mood.notes.isNotEmpty() && n >= nextNote) {
                notes += Note(
                    frequency = mood.notes[Random.nextInt(mood.notes.size)],
                    start = n,
                    level = mood.noteLevel * (0.55f + 0.45f * Random.nextFloat()),
                    decay = mood.noteDecay,
                )
                val gap = mood.noteGap.start + Random.nextFloat() * (mood.noteGap.endInclusive - mood.noteGap.start)
                nextNote = n + (gap * RATE).toLong()
            }
            if (notes.isNotEmpty()) {
                val it = notes.iterator()
                while (it.hasNext()) {
                    val note = it.next()
                    val age = (n - note.start).toDouble()
                    val env = exp(-age / (note.decay * RATE)) * minOf(1.0, age / (0.004 * RATE))
                    if (age > note.decay * RATE * 7) {
                        it.remove()
                        continue
                    }
                    note.phase = (note.phase + note.frequency / RATE) % 1.0
                    // 기본음 + 옅은 배음 = 오르골 같은 맑은 소리
                    mix += (sin(TAU * note.phase) + 0.25 * sin(TAU * 3 * note.phase)) * env * note.level
                }
            }

            // ── 벽시계
            if (mood.tickEvery > 0f) {
                val period = (mood.tickEvery * RATE).toLong()
                val age = n % period
                if (age < RATE / 50) mix += white * exp(-age / (0.0015 * RATE)) * mood.tickLevel * if ((n / period) % 2 == 0L) 1.0 else 0.7
            }

            // ── 심장 박동: 쿵-쿵, 쉼
            if (mood.heartEvery > 0f) {
                val period = (mood.heartEvery * RATE).toLong()
                val age = (n % period).toDouble()
                val second = age - 0.27 * RATE
                var beat = sin(TAU * 52 * age / RATE) * exp(-age / (0.08 * RATE))
                if (second > 0) beat += 0.7 * sin(TAU * 48 * second / RATE) * exp(-second / (0.09 * RATE))
                mix += beat * mood.heartLevel
            }

            // ── 먼 사이렌
            if (mood.siren > 0f) {
                val f = 690.0 + 170.0 * sin(TAU * sec / 3.4)
                sirenPhase = (sirenPhase + f / RATE) % 1.0
                val ebb = 0.5 + 0.5 * sin(TAU * sec / 23.0)
                mix += sin(TAU * sirenPhase) * mood.siren * ebb * ebb
            }

            val wet = reverb(mix)
            val out = mix * (1.0 - mood.space * 0.5) + wet * mood.space
            buffer[i] = (tanh(out * gain * volumeNow * MASTER) * Short.MAX_VALUE).toInt().toShort()
        }
        clock += buffer.size
    }

    /** 슈뢰더 잔향 한 샘플. */
    private fun reverb(x: Double): Double {
        var sum = 0.0
        for (c in combs.indices) {
            val line = combs[c]
            val out = line[combIndex[c]]
            combDamp[c] = out * (1 - REVERB_DAMP) + combDamp[c] * REVERB_DAMP
            line[combIndex[c]] = x * 0.25 + combDamp[c] * REVERB_FEEDBACK
            combIndex[c] = (combIndex[c] + 1) % line.size
            sum += out
        }
        var y = sum
        for (a in allpasses.indices) {
            val line = allpasses[a]
            val buf = line[allpassIndex[a]]
            val out = -y + buf
            line[allpassIndex[a]] = y + buf * 0.5
            allpassIndex[a] = (allpassIndex[a] + 1) % line.size
            y = out
        }
        return y
    }

    private fun moodOf(bgm: Bgm): Mood? = when (bgm) {
        Bgm.NONE -> null

        // A단조. 먼바다 파도 위로 높은 오르골이 드문드문.
        Bgm.TITLE -> Mood(
            pad = floatArrayOf(110.00f, 164.81f, 261.63f),
            padLevel = 0.11f,
            beat = 0.35f,
            noiseLevel = 0.05f,
            noiseCutoff = 520f,
            swell = 8.5f,
            notes = floatArrayOf(440.00f, 523.25f, 587.33f, 659.25f, 783.99f, 880.00f),
            noteGap = 2.5f..6f,
            noteLevel = 0.045f,
            noteDecay = 0.9f,
            wow = 0.002f,
            // Am - F - C - G: 바다 위로 천천히 도는 진행
            chords = listOf(
                floatArrayOf(110.00f, 164.81f, 261.63f),
                floatArrayOf(87.31f, 130.81f, 220.00f),
                floatArrayOf(130.81f, 196.00f, 261.63f),
                floatArrayOf(98.00f, 146.83f, 246.94f),
            ),
            chordSeconds = 8f,
            bassEvery = 4f,
            bassLevel = 0.05f,
            space = 0.35f,
        )

        // D 공허 5도. 냉각기 60Hz 웅웅거림, 천장에서 떨어지는 짧은 물방울.
        Bgm.WAREHOUSE -> Mood(
            pad = floatArrayOf(73.42f, 110.00f, 146.83f),
            padLevel = 0.09f,
            beat = 0.25f,
            noiseLevel = 0.035f,
            noiseCutoff = 280f,
            swell = 12f,
            hum = 60f,
            humLevel = 0.012f,
            notes = floatArrayOf(1174.66f, 1318.51f, 1567.98f, 1760.00f),
            noteGap = 3f..8f,
            noteLevel = 0.03f,
            noteDecay = 0.16f,
            // 3음 없는 빈 5도끼리만 오간다: 차갑고 넓은 창고
            chords = listOf(
                floatArrayOf(73.42f, 110.00f, 146.83f),
                floatArrayOf(58.27f, 87.31f, 116.54f),
                floatArrayOf(73.42f, 110.00f, 146.83f),
                floatArrayOf(65.41f, 98.00f, 130.81f),
            ),
            chordSeconds = 12f,
            space = 0.45f,
        )

        // F단조. 늘어진 카세트 테이프, 낡은 오르골, 벽시계.
        Bgm.INN -> Mood(
            pad = floatArrayOf(87.31f, 130.81f, 207.65f, 261.63f),
            padLevel = 0.09f,
            beat = 0.5f,
            noiseLevel = 0.012f,
            noiseCutoff = 2600f,
            swell = 20f,
            notes = floatArrayOf(698.46f, 830.61f, 932.33f, 1046.50f, 1244.51f, 1396.91f),
            noteGap = 1.6f..4f,
            noteLevel = 0.035f,
            noteDecay = 1.2f,
            wow = 0.006f,
            tickEvery = 1f,
            tickLevel = 0.03f,
            // Fm - Db - Bbm - C7: 오래된 여관의 쓸쓸한 왈츠 같은 진행
            chords = listOf(
                floatArrayOf(87.31f, 130.81f, 207.65f, 261.63f),
                floatArrayOf(69.30f, 138.59f, 174.61f, 261.63f),
                floatArrayOf(58.27f, 116.54f, 174.61f, 277.18f),
                floatArrayOf(65.41f, 130.81f, 164.81f, 233.08f),
            ),
            chordSeconds = 7f,
            bassEvery = 3.5f,
            bassLevel = 0.04f,
            space = 0.3f,
        )

        // C 와 F#(삼전음). 심장 박동이 깔리고, 멀리서 사이렌이 밀려왔다 빠진다.
        Bgm.SIEGE -> Mood(
            pad = floatArrayOf(65.41f, 92.50f, 130.81f),
            padLevel = 0.10f,
            beat = 0.9f,
            noiseLevel = 0.045f,
            noiseCutoff = 240f,
            swell = 5f,
            notes = floatArrayOf(261.63f, 277.18f, 369.99f),
            noteGap = 5f..10f,
            noteLevel = 0.025f,
            noteDecay = 1.5f,
            heartEvery = 0.95f,
            heartLevel = 0.16f,
            siren = 0.012f,
            // 삼전음이 반음씩 짓눌렀다 올라온다: 조여 오는 포위망
            chords = listOf(
                floatArrayOf(65.41f, 92.50f, 130.81f),
                floatArrayOf(61.74f, 87.31f, 123.47f),
                floatArrayOf(65.41f, 92.50f, 130.81f),
                floatArrayOf(69.30f, 98.00f, 138.59f),
            ),
            chordSeconds = 6f,
            space = 0.3f,
        )
    }

    private companion object {
        const val RATE = 22_050
        const val CHUNK = 512
        const val TAU = 2.0 * PI

        /** 효과음보다 한 발 뒤에 깔리도록 */
        const val MASTER = 1.6
        const val VOLUME_SLEW = 1.0 / (RATE * 0.05)

        /** 화음이 바뀔 때 음이 미끄러지는 속도(약 1.5초) */
        const val CHORD_GLIDE = 1.0 / (RATE * 0.5)
        const val REVERB_FEEDBACK = 0.80
        const val REVERB_DAMP = 0.35
    }
}
