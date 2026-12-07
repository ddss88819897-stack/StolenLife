package kr.paranos.stolenlife.ui.components

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import kr.paranos.stolenlife.data.Deduction
import kr.paranos.stolenlife.data.GameState

/*
 * 주인공의 심리를 화면 전체의 색으로 옮긴다.
 *
 *   1장 확신   빼앗긴 인생을 되찾겠다는 열. 화면에 옅은 호박빛이 돈다.
 *   2장 의심   몸이 남의 습관을 기억한다. 색이 빠지고 차가운 청록이 낀다. 추리가 쌓일수록 더.
 *   3장 공포   포위망. 붉은 기가 오르고, 자기가 한도윤이 아님을 알았을 때 · 필터를 껐을 때 더 짙어진다.
 *   엔딩      진실을 안 순간 색이 한꺼번에 꺼진다. 흑백에 어두운 화면이 FIN 까지 간다(배드 엔딩).
 *             엔딩 컷신에서 1998년의 등대가 타는 동안에만 색이 돌아온다 — 머릿속에 남은 것은 남의 기억뿐이라서.
 *
 * 앞의 세 단계는 천천히(2.6초) 넘어가서 눈치채기 어렵고, 마지막만 갑자기 바뀐다 — 그 낙차가 결말을 말한다.
 */
@Immutable
data class MoodGrade(
    /** 채도. 1 = 그대로, 0 = 흑백 */
    val saturation: Float,
    /** 화면에 끼는 색 */
    val tint: Color,
    /** 그 색이 끼는 정도(0~1) */
    val cast: Float,
    /** 밝기. 1 = 그대로 */
    val brightness: Float,
)

object Moods {
    val Neutral = MoodGrade(1f, Color.White, 0f, 1f)
    val Conviction = MoodGrade(1.08f, Color(0xFFE0B36A), 0.11f, 1f)
    val Doubt = MoodGrade(0.72f, Color(0xFF5FA8A6), 0.15f, 1f)
    val DeepDoubt = MoodGrade(0.56f, Color(0xFF5FA8A6), 0.22f, 0.97f)
    val Dread = MoodGrade(1.14f, Color(0xFFD0584E), 0.14f, 1f)
    val Panic = MoodGrade(1.2f, Color(0xFFD0584E), 0.21f, 0.97f)
    val Exposed = MoodGrade(1.25f, Color(0xFFD0584E), 0.27f, 0.94f)
    val Ash = MoodGrade(0f, Color.White, 0f, 0.70f)

    /** 엔딩 컷신의 2026년(진입 → 창밖): 흑백 그대로, 손전등 빛이 살도록 밝기는 누르지 않는다. */
    val Torch = MoodGrade(0f, Color.White, 0f, 1f)

    /** 엔딩 컷신의 1998년: 흑백이던 화면에 불빛만 돌아온다. */
    val Ember = MoodGrade(1.12f, Color(0xFFE8964A), 0.1f, 1f)
}

/** 지금 이야기가 어디쯤인가에 따른 화면의 색. */
fun moodOf(state: GameState): MoodGrade = when {
    !state.started -> Moods.Neutral
    // 등대지기가 정체를 밝힌 순간부터(고백 · 경찰 진입 · FIN)
    state.contactRevealed -> Moods.Ash
    state.proxyOff -> Moods.Exposed
    Deduction.NOT_DOYUN in state.deductions -> Moods.Panic
    state.chapter >= 3 -> Moods.Dread
    state.chapter3Scheduled || Deduction.BORROWED_HABITS in state.deductions -> Moods.DeepDoubt
    state.chapter == 2 -> Moods.Doubt
    else -> Moods.Conviction
}

private const val MOOD_SHIFT_MS = 2_600
private const val MOOD_ASH_CALM_MS = 900
private const val MOOD_EMBER_MS = 700

/** 엔딩 컷신: 등대의 불이 꺼지는 동안 색이 다시 빠지는 시간 */
const val MOOD_DRAIN_MS = 1_700

/**
 * 화면 전체에 [target] 색을 입힌다. 흑백으로 꺼지는 순간([Moods.Ash])만 갑자기 바뀌고 나머지는 천천히 넘어간다.
 * ('화면 효과 줄이기'에서는 그 순간도 0.9초에 걸쳐 넘어간다.)
 * [shiftMs] 를 주면 어떤 색이든 그 시간에 걸쳐 넘어간다(엔딩 컷신에서 불이 꺼지며 색이 빠질 때).
 * 색 행렬은 Android 12 이상에서 쓴다. 그 아래에서는 색 막 한 장을 덮어 비슷하게 흉내 낸다.
 */
@Composable
fun Modifier.moodGrade(target: MoodGrade, calm: Boolean, shiftMs: Int? = null): Modifier {
    val sudden = (target == Moods.Ash || target == Moods.Torch) && shiftMs == null
    val shift = shiftMs ?: if (target == Moods.Ember) MOOD_EMBER_MS else MOOD_SHIFT_MS
    val spec: AnimationSpec<Float> = when {
        sudden && !calm -> snap()
        sudden -> tween(MOOD_ASH_CALM_MS)
        else -> tween(shift)
    }
    val colorSpec: AnimationSpec<Color> = if (sudden && !calm) snap() else tween(if (sudden) MOOD_ASH_CALM_MS else shift)
    val saturation by animateFloatAsState(target.saturation, spec, label = "moodSaturation")
    val cast by animateFloatAsState(target.cast, spec, label = "moodCast")
    val brightness by animateFloatAsState(target.brightness, spec, label = "moodBrightness")
    val tint by animateColorAsState(target.tint, colorSpec, label = "moodTint")

    val plain = saturation == 1f && cast == 0f && brightness == 1f
    if (plain) return this
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return this.graphicsLayer {
            renderEffect = RenderEffect
                .createColorFilterEffect(ColorMatrixColorFilter(gradeMatrix(saturation, tint, cast, brightness)))
                .asComposeRenderEffect()
        }
    }
    return this.drawWithContent {
        drawContent()
        if (saturation < 1f) drawRect(Color.Gray.copy(alpha = (1f - saturation).coerceIn(0f, 1f)), blendMode = BlendMode.Saturation)
        if (cast > 0f) drawRect(tint.copy(alpha = cast * 0.6f))
        if (brightness < 1f) drawRect(Color.Black.copy(alpha = 1f - brightness))
    }
}

/** 채도 → 색 끼움 → 밝기 순으로 합친 4×5 색 행렬. 끼는 색은 밝기가 달라지지 않게 제 밝기로 나눠 쓴다. */
private fun gradeMatrix(saturation: Float, tint: Color, cast: Float, brightness: Float): FloatArray {
    val lr = 0.213f
    val lg = 0.715f
    val lb = 0.072f
    val inv = 1f - saturation
    val tintLight = (lr * tint.red + lg * tint.green + lb * tint.blue).coerceAtLeast(0.05f)
    val gainR = brightness * (1f + cast * (tint.red / tintLight - 1f))
    val gainG = brightness * (1f + cast * (tint.green / tintLight - 1f))
    val gainB = brightness * (1f + cast * (tint.blue / tintLight - 1f))
    return floatArrayOf(
        gainR * (lr * inv + saturation), gainR * lg * inv, gainR * lb * inv, 0f, 0f,
        gainG * lr * inv, gainG * (lg * inv + saturation), gainG * lb * inv, 0f, 0f,
        gainB * lr * inv, gainB * lg * inv, gainB * (lb * inv + saturation), 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}
