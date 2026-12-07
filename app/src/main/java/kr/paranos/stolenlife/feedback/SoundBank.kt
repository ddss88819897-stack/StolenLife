package kr.paranos.stolenlife.feedback

import kr.paranos.stolenlife.feedback.ToneSynth.Voice
import kr.paranos.stolenlife.viewmodel.Sfx
import kr.paranos.stolenlife.viewmodel.Wave
import kotlin.random.Random

/**
 * 효과음 설계도 모음. 이름 있는 효과음([Sfx]) 하나를 목소리 여러 개의 겹침으로 풀어 준다.
 *
 * 원칙
 *  - 버튼은 전부 [Sfx.UI_CLICK] 하나: 짧고 단단한 딸깍. 어디서 눌러도 같은 손맛.
 *  - 단서 획득과 앱 입장만 따로 만든다. 획득은 "얻었다"는 보상감, 앱 입장은 앱마다 다른 얼굴.
 *  - 이야기의 큰 순간(챕터 · 필터 붕괴 · 경찰 진입)은 낮고 길게, 일상 조작은 높고 짧게.
 */
object SoundBank {

    fun voices(sfx: Sfx, variant: Int = 0): List<Voice> = when (sfx) {
        Sfx.UI_CLICK -> listOf(
            Voice(0f, 0.022f, Wave.NOISE, 0.05f, highPass = 2600f),
            Voice(1800f, 0.02f, Wave.SINE, 0.02f, toFrequency = 1200f),
            Voice(180f, 0.035f, Wave.TRIANGLE, 0.02f),
        )

        Sfx.TYPE_TICK -> listOf(
            Voice(0f, 0.01f, Wave.NOISE, 0.02f, highPass = 3200f),
            Voice(1300f, 0.012f, Wave.SQUARE, 0.005f),
        )

        Sfx.CHIP_GET -> listOf(
            // 종이 한 장이 손에 들어오는 스윽
            Voice(0f, 0.14f, Wave.NOISE, 0.035f, attackMs = 25f, highPass = 800f, lowPass = 3200f),
            // 도 · 미 · 솔, 위로 올라가는 맑은 종소리
            Voice(1046.5f, 0.32f, Wave.SINE, 0.03f, delayMs = 40),
            Voice(2093f, 0.16f, Wave.SINE, 0.006f, delayMs = 40),
            Voice(1318.5f, 0.32f, Wave.SINE, 0.03f, delayMs = 100),
            Voice(2637f, 0.16f, Wave.SINE, 0.006f, delayMs = 100),
            Voice(1568f, 0.5f, Wave.SINE, 0.034f, delayMs = 160),
            Voice(3136f, 0.25f, Wave.SINE, 0.007f, delayMs = 160),
        )

        Sfx.APP_OPEN -> appOpen(variant)

        Sfx.DRAWER -> listOf(
            Voice(0f, 0.2f, Wave.NOISE, 0.03f, attackMs = 40f, highPass = 400f, lowPass = 2500f),
            Voice(520f, 0.05f, Wave.TRIANGLE, 0.012f),
        )

        Sfx.MSG_WATSON -> listOf(
            Voice(988f, 0.16f, Wave.SINE, 0.03f),
            Voice(494f, 0.12f, Wave.TRIANGLE, 0.012f),
            Voice(1318.5f, 0.24f, Wave.SINE, 0.03f, delayMs = 90),
        )

        Sfx.MSG_OTHER -> listOf(
            Voice(660f, 0.12f, Wave.SINE, 0.028f),
            Voice(880f, 0.16f, Wave.SINE, 0.024f, delayMs = 70),
        )

        Sfx.MSG_ALERT -> listOf(
            Voice(330f, 0.09f, Wave.SAWTOOTH, 0.04f, lowPass = 2000f),
            Voice(990f, 0.08f, Wave.TRIANGLE, 0.03f),
            Voice(330f, 0.09f, Wave.SAWTOOTH, 0.04f, delayMs = 140, lowPass = 2000f),
            Voice(990f, 0.08f, Wave.TRIANGLE, 0.03f, delayMs = 140),
        )

        Sfx.PIN_SET -> listOf(
            Voice(0f, 0.05f, Wave.NOISE, 0.05f, lowPass = 1800f),
            Voice(880f, 0.06f, Wave.SQUARE, 0.016f, lowPass = 3000f),
            Voice(440f, 0.09f, Wave.SINE, 0.025f),
        )

        Sfx.PIN_FAIL -> listOf(
            Voice(160f, 0.24f, Wave.SAWTOOTH, 0.04f, toFrequency = 110f, lowPass = 1200f),
        )

        Sfx.MATCH -> listOf(
            Voice(440f, 0.14f, Wave.TRIANGLE, 0.035f),
            Voice(554.4f, 0.14f, Wave.TRIANGLE, 0.035f, delayMs = 80),
            Voice(659.3f, 0.14f, Wave.TRIANGLE, 0.035f, delayMs = 160),
            Voice(880f, 0.45f, Wave.TRIANGLE, 0.04f, delayMs = 240),
            Voice(1760f, 0.45f, Wave.SINE, 0.015f, delayMs = 240),
            Voice(0f, 0.25f, Wave.NOISE, 0.012f, delayMs = 240, highPass = 5000f),
        )

        Sfx.KEY_DIGIT -> listOf(
            Voice(700f + variant * 45f, 0.05f, Wave.SINE, 0.03f),
            Voice(0f, 0.012f, Wave.NOISE, 0.02f, highPass = 2500f),
        )

        Sfx.KEY_DELETE -> listOf(
            Voice(500f, 0.06f, Wave.SQUARE, 0.025f, toFrequency = 350f, lowPass = 2000f),
        )

        Sfx.UNLOCK -> listOf(
            Voice(0f, 0.035f, Wave.NOISE, 0.06f, lowPass = 2000f),
            Voice(1046.5f, 0.15f, Wave.SINE, 0.035f, delayMs = 60),
            Voice(1568f, 0.35f, Wave.SINE, 0.035f, delayMs = 140),
            Voice(3136f, 0.18f, Wave.SINE, 0.006f, delayMs = 140),
        )

        Sfx.WRONG_CODE -> listOf(
            Voice(140f, 0.12f, Wave.SQUARE, 0.045f, lowPass = 1500f),
            Voice(140f, 0.16f, Wave.SQUARE, 0.045f, delayMs = 160, lowPass = 1500f),
        )

        Sfx.BEACON -> listOf(Voice(1760f, 0.05f, Wave.SINE, 0.015f))

        Sfx.BEACON_RED -> listOf(
            Voice(196f, 0.18f, Wave.SQUARE, 0.04f, lowPass = 1500f),
            Voice(98f, 0.25f, Wave.SINE, 0.04f),
        )

        Sfx.PARAN_ENTER -> listOf(
            Voice(660f, 0.05f, Wave.SQUARE, 0.025f, lowPass = 3000f),
            Voice(990f, 0.09f, Wave.SQUARE, 0.025f, delayMs = 60, lowPass = 3000f),
        )

        Sfx.CHAPTER -> listOf(
            Voice(110f, 1.2f, Wave.SINE, 0.07f, toFrequency = 55f, attackMs = 10f),
            Voice(55f, 0.8f, Wave.SAWTOOTH, 0.03f, lowPass = 400f),
            Voice(0f, 0.6f, Wave.NOISE, 0.04f, lowPass = 200f),
        )

        Sfx.NEWS -> listOf(
            Voice(988f, 0.1f, Wave.SINE, 0.035f),
            Voice(988f, 0.1f, Wave.SQUARE, 0.01f, lowPass = 3000f),
            Voice(988f, 0.14f, Wave.SINE, 0.035f, delayMs = 160),
            Voice(988f, 0.14f, Wave.SQUARE, 0.01f, delayMs = 160, lowPass = 3000f),
        )

        Sfx.PROXY_HOLD -> listOf(
            Voice(200f, 1.5f, Wave.SAWTOOTH, 0.025f, toFrequency = 420f, attackMs = 200f, lowPass = 1500f),
        )

        Sfx.PROXY_COLLAPSE -> {
            val f = 80f + variant * 60f
            listOf(
                Voice(f, 0.26f, Wave.SAWTOOTH, 0.05f, toFrequency = f / 2, lowPass = 1200f),
                Voice(0f, 0.16f, Wave.NOISE, 0.05f, lowPass = 3000f),
            )
        }

        Sfx.RAID -> listOf(
            Voice(70f, 0.6f, Wave.SAWTOOTH, 0.2f, toFrequency = 40f, lowPass = 600f),
            Voice(55f, 0.7f, Wave.SQUARE, 0.12f, lowPass = 400f),
            Voice(0f, 0.5f, Wave.NOISE, 0.15f, lowPass = 800f),
        )

        Sfx.CUFF -> listOf(
            Voice(0f, 0.025f, Wave.NOISE, 0.07f, lowPass = 3200f),
            Voice(0f, 0.025f, Wave.NOISE, 0.06f, delayMs = 55, lowPass = 3200f),
            Voice(0f, 0.05f, Wave.NOISE, 0.1f, delayMs = 115, lowPass = 2400f),
            Voice(1900f, 0.05f, Wave.SQUARE, 0.012f, delayMs = 115, lowPass = 4000f),
            Voice(140f, 0.1f, Wave.SINE, 0.05f, delayMs = 115),
        )

        // 28.8k 모뎀 다이얼: 85ms 간격 톱니파 16번, 주파수는 매번 무작위
        Sfx.MODEM -> List(16) { i ->
            Voice(500f + Random.nextFloat() * 2000f, 0.1f, Wave.SAWTOOTH, 0.025f, delayMs = i * 85L)
        }
    }

    /**
     * 앱 입장음. 앱마다 그 앱다운 소리를 낸다.
     * [app] 은 AppId 순서: 메신저 · 검색 · InstaPixel · FaceBook 95 · 파란누리 · 203호 · 금고95 · 설정.
     */
    private fun appOpen(app: Int): List<Voice> = when (app) {
        // 메신저: 부드러운 두 음 차임
        0 -> listOf(
            Voice(880f, 0.18f, Wave.SINE, 0.03f),
            Voice(440f, 0.14f, Wave.TRIANGLE, 0.012f),
            Voice(1174.7f, 0.26f, Wave.SINE, 0.03f, delayMs = 80),
        )

        // 검색: 페이지가 열리는 듯 위로 훑는 소리 + 두 번 반짝
        1 -> listOf(
            Voice(400f, 0.12f, Wave.SINE, 0.025f, toFrequency = 1600f),
            Voice(1200f, 0.04f, Wave.SQUARE, 0.012f, delayMs = 110, lowPass = 4000f),
            Voice(1600f, 0.06f, Wave.SQUARE, 0.012f, delayMs = 160, lowPass = 4000f),
        )

        // InstaPixel: 필름 카메라 셔터 찰칵
        2 -> listOf(
            Voice(0f, 0.04f, Wave.NOISE, 0.06f, highPass = 1500f),
            Voice(2000f, 0.02f, Wave.SINE, 0.015f),
            Voice(0f, 0.035f, Wave.NOISE, 0.045f, delayMs = 70, highPass = 900f, lowPass = 5000f),
        )

        // FaceBook 95: 오래된 PC 가 켜지는 듯한 네 음 아르페지오
        3 -> listOf(
            Voice(392f, 0.32f, Wave.TRIANGLE, 0.025f),
            Voice(587.3f, 0.32f, Wave.TRIANGLE, 0.025f, delayMs = 70),
            Voice(784f, 0.32f, Wave.TRIANGLE, 0.025f, delayMs = 140),
            Voice(987.8f, 0.45f, Wave.TRIANGLE, 0.028f, delayMs = 210),
        )

        // 파란누리: 짧은 모뎀 접속음
        4 -> listOf(
            Voice(1200f, 0.08f, Wave.SAWTOOTH, 0.02f, lowPass = 3000f),
            Voice(2100f, 0.06f, Wave.SQUARE, 0.015f, delayMs = 80, lowPass = 4000f),
            Voice(0f, 0.12f, Wave.NOISE, 0.025f, delayMs = 140, lowPass = 4000f),
        )

        // 203호: 낡은 문이 삐걱 열리고 쿵
        5 -> listOf(
            Voice(230f, 0.42f, Wave.SAWTOOTH, 0.022f, toFrequency = 160f, attackMs = 60f, lowPass = 900f),
            Voice(0f, 0.16f, Wave.NOISE, 0.06f, delayMs = 320, lowPass = 300f),
            Voice(70f, 0.22f, Wave.SINE, 0.05f, delayMs = 320),
        )

        // 금고95: 육중한 잠금장치 철컥
        6 -> listOf(
            Voice(90f, 0.26f, Wave.SINE, 0.08f, toFrequency = 55f),
            Voice(0f, 0.06f, Wave.NOISE, 0.07f, lowPass = 1200f),
            Voice(300f, 0.05f, Wave.SQUARE, 0.025f, delayMs = 80, lowPass = 800f),
        )

        // 설정: 계전기가 딸깍딸깍 넘어가는 소리
        else -> listOf(
            Voice(0f, 0.015f, Wave.NOISE, 0.04f, highPass = 2000f),
            Voice(0f, 0.015f, Wave.NOISE, 0.035f, delayMs = 50, highPass = 2000f),
            Voice(0f, 0.015f, Wave.NOISE, 0.03f, delayMs = 90, highPass = 2000f),
            Voice(660f, 0.1f, Wave.SINE, 0.02f, delayMs = 120),
        )
    }
}
