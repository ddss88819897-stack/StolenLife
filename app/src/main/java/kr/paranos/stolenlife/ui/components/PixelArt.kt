package kr.paranos.stolenlife.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kr.paranos.stolenlife.data.AppId
import kr.paranos.stolenlife.data.PhotoEra
import kr.paranos.stolenlife.data.Picture
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * 1-bit 디더링 그림 공장. 웹판 PAINT · IPAINT · roomURL() · dither() 를 그대로 옮겼다.
 * (단, 게시물 사진은 디더링 대신 노이즈 낀 실사 느낌으로 마감한다 — [PixelArt.picture] 참고.)
 *
 * 밑그림은 흑백 계조(그라데이션 포함)로 그리지만, 화면에 나가는 것은 Bayer 4×4 로 두 색만 남긴
 * 결과물이다. 그래서 화면에는 그라데이션이 한 픽셀도 나가지 않는다. 표시할 때는
 * FilterQuality.None 으로 키워서 도트가 그대로 보이게 한다.
 *
 * 그림은 키마다 한 번만 만들고 캐시한다. 무작위 노이즈는 고정 시드라 매번 같은 그림이 나온다.
 */
object PixelArt {

    private val cache = HashMap<String, ImageBitmap>()

    /**
     * 게시물 · 문서 · 검색 결과 속 사진. 이야기 안에서는 누군가 찍은 실사라서, 그림처럼 보이는 격자 디더링 대신
     * 노이즈가 잔뜩 낀 저화질 사진으로 만든다([grainy]). 홈 배경화면만 폰 테마라서 예전 디더링을 쓴다.
     */
    fun picture(picture: Picture): ImageBitmap = cache.getOrPut("pic:${picture.name}") {
        val painter = photoPainter(picture)
        if (picture.era == PhotoEra.THEME) {
            dither(picture.width, picture.height, picture.ink.toInt(), picture.ground.toInt(), painter)
        } else {
            grainy(picture, painter)
        }
    }

    fun icon(app: AppId): ImageBitmap = cache.getOrPut("icon:${app.name}") {
        dither(ICON_SIZE, ICON_SIZE, ICON_INK, ICON_GROUND) { sketch ->
            sketch.fill(sketch.gray(12))
            sketch.rect(0f, 0f, 64f, 64f)
            iconPainter(app)(sketch)
        }
    }

    /** 홈 배경화면 속 등불의 자리(그림 크기에 대한 비율). 홈 화면의 도는 빛줄기가 여기서 나온다. */
    val WALL_LAMP = Offset(0.63f, 0.36f)

    /** 203호 방 그림: 디더링하지 않은 저해상도 컬러 도트(120×160 을 2배로 그림). */
    fun room(): ImageBitmap = cache.getOrPut("room") { paintRoom().asImageBitmap() }

    /** 상태바 등대 스프라이트 8×12 */
    fun beacon(): ImageBitmap = cache.getOrPut("beacon") {
        sprite(LIGHT_SPRITE, mapOf('y' to 0xFFC9A96E.toInt(), 'w' to 0xFFAEB8B1.toInt(), 'r' to 0xFF8C2D2D.toInt(), 'k' to 0xFF1A1D1C.toInt()))
            .asImageBitmap()
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  디더링 · 스프라이트
    // ═════════════════════════════════════════════════════════════════════════

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    private fun dither(width: Int, height: Int, ink: Int, ground: Int, paint: (Sketch) -> Unit): ImageBitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.BLACK)
        paint(Sketch(canvas, width.toFloat(), height.toFloat()))
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (y in 0 until height) for (x in 0 until width) {
            val lit = luminance(pixels[y * width + x])
            pixels[y * width + x] = if (lit > (BAYER[(y % 4) * 4 + x % 4] + 0.5f) / 16f) ink else ground
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap.asImageBitmap()
    }

    // ── 노이즈 낀 실사 ───────────────────────────────────────────────────────
    //
    // 같은 밑그림을 2배 해상도로 그린 뒤, 오래된 폰카 · 스캔본처럼 망가뜨린다.
    //   흐림(초점이 살짝 나감) → 밀린 가로 띠(전송 오류) → 대비 곡선 → 비네팅(모서리가 어두움)
    //   → 얼룩 → 휘도 입자(고운 것 + 굵은 것) → 가로줄 얼룩(센서 줄무늬) → 먼지 · 긁힘
    //   → 사진 고유의 두 색 사이로 색 입히기 → 색 입자(R·B 가 따로 튐)
    // 시드는 사진마다 고정이라 볼 때마다 같은 노이즈가 나온다.

    private const val GRAIN = 0.24f       // 휘도 입자 세기(중간 톤 기준, 0~1)
    private const val GRAIN_COARSE = 0.6f // 굵은 입자(원본 도트 크기) 비율
    private const val CHROMA = 0.16f      // 색 입자 세기
    private const val BANDING = 0.04f     // 가로줄 얼룩 세기
    private const val VIGNETTE = 0.55f
    private const val CONTRAST = 0.6f     // S 곡선을 얼마나 섞을지
    private const val MOTTLE = 0.11f      // 넓은 얼룩(고르지 않은 빛 · 인화 얼룩) 세기
    private const val DUST_PER_PX = 1f / 1800 // 먼지 · 반점 밀도
    private const val TEARS = 3           // 옆으로 밀린 가로 띠(전송 오류) 개수
    private const val MOTTLE_CELL = 11    // 얼룩 한 칸 크기(밑그림 px 기준. 실제 크기는 여기에 배율을 곱한다)

    /** 사진 속 얼굴 스프라이트(16×16칸)의 자리. 밑그림과 엔딩의 얼굴 대조 화면이 같은 값을 쓴다. */
    private class FacePose(val cx: Float, val cy: Float, private val divisor: Int, private val minScale: Int) {
        fun scale(height: Float): Float = max(minScale, (height / divisor).roundToInt()).toFloat()
    }

    private val RADIO_FACE = FacePose(.4f, .46f, 28, 2)
    private val CCTV_FACE = FacePose(.5f, .42f, 34, 1)
    private const val FACE_CELLS = 16
    private const val FACE_CROP_MARGIN = 1.35f

    /**
     * 얼굴 둘레만 잘라 낼 영역(사진 크기에 대한 0~1 비율). 얼굴 크기에 맞춰 같은 비율로 잘라서,
     * 두 사진을 같은 틀에 겹치면 눈 · 코 · 입이 같은 자리에 온다. 얼굴 대조에 쓰는 두 장만 값이 있다.
     */
    fun faceCrop(picture: Picture): Rect? {
        val pose = when (picture) {
            Picture.RADIO -> RADIO_FACE
            Picture.CCTV -> CCTV_FACE
            else -> return null
        }
        val side = FACE_CELLS * pose.scale(picture.height.toFloat()) * FACE_CROP_MARGIN
        val w = side / picture.width
        val h = side / picture.height
        return Rect(pose.cx - w / 2, pose.cy - h / 2, pose.cx + w / 2, pose.cy + h / 2)
    }

    /**
     * 사진의 마감. 찍힌 때([PhotoEra])에 따라 해상도와 낡은 정도가 다르다.
     *   [scale]  밑그림을 몇 배로 그리나. 1이면 도트가 굵게 보이고(옛 사진), 3이면 촘촘하다(요즘 사진).
     *   [rough]  잡음의 세기(1 = 가장 거칠다)
     *   [blur]   흐림을 몇 번 거나
     *   [fade]   바랜 정도. 검은 곳이 뜨고 흰 곳이 가라앉는다.
     *   [wear]   먼지 · 긁힘 · 밀린 가로 띠가 있나
     */
    private class Finish(val scale: Int, val rough: Float, val blur: Int, val fade: Float, val wear: Boolean)

    private fun finishOf(picture: Picture): Finish {
        // 엔딩에서 얼굴을 맞대 보는 두 장은 얼굴이 읽혀야 해서, 낡았어도 잡음과 흠집은 덜 얹는다.
        val face = faceCrop(picture) != null
        return when (picture.era) {
            // 옛 기록: 굵은 도트에 흐림을 한 번 더 건다(얼굴을 맞대 볼 사진만 한 번).
            PhotoEra.OLD -> Finish(scale = 1, rough = if (face) 0.5f else 1f, blur = if (face) 1 else 2, fade = 0.28f, wear = !face)
            // 감시 카메라: 요즘 사진만큼 촘촘하고 또렷하되 잡음이 조금 더 남는다.
            PhotoEra.FEED -> Finish(scale = 3, rough = 0.42f, blur = 1, fade = 0f, wear = false)
            // 요즘 사진: 촘촘하고 또렷하다. 입자를 더 줄였다.
            PhotoEra.RECENT, PhotoEra.THEME -> Finish(scale = 3, rough = 0.28f, blur = 1, fade = 0f, wear = false)
        }
    }

    private fun grainy(picture: Picture, paint: (Sketch) -> Unit): ImageBitmap {
        val finish = finishOf(picture)
        val rough = finish.rough
        val scale = finish.scale
        val baseW = picture.width
        val baseH = picture.height
        val width = baseW * scale
        val height = baseH * scale
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.BLACK)
        canvas.scale(scale.toFloat(), scale.toFloat())
        paint(Sketch(canvas, baseW.toFloat(), baseH.toFloat()))

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        var light = FloatArray(pixels.size) { luminance(pixels[it]) }
        repeat(finish.blur) { light = soften(light, width, height) }

        val rnd = Random(0x0419 + picture.ordinal * 7919)
        val coarse = FloatArray(baseW * baseH) { gauss(rnd) }
        val bands = FloatArray(height) { gauss(rnd) * BANDING * rough }
        val mottle = mottle(width, height, MOTTLE_CELL * scale, rnd)
        val scuffs = if (finish.wear) scuffs(width, height, rnd) else FloatArray(width * height)
        val tears = if (finish.wear) tears(height, rnd) else IntArray(height)
        val ink = picture.ink.toInt()
        val ground = picture.ground.toInt()
        val (ir, ig, ib) = Triple((ink shr 16) and 0xFF, (ink shr 8) and 0xFF, ink and 0xFF)
        val (gr, gg, gb) = Triple((ground shr 16) and 0xFF, (ground shr 8) and 0xFF, ground and 0xFF)

        for (y in 0 until height) {
            val dy = (y + .5f) / height - .5f
            for (x in 0 until width) {
                val i = y * width + x
                var l = light[y * width + (x + tears[y]).coerceIn(0, width - 1)]
                l += (l * l * (3 - 2 * l) - l) * CONTRAST
                val dx = (x + .5f) / width - .5f
                l *= 1f - VIGNETTE * (dx * dx + dy * dy) * 2f
                l += mottle[i] * MOTTLE
                // 바램: 검은 곳은 뜨고 흰 곳은 가라앉아 전체가 회색 쪽으로 모인다.
                l = l * (1f - finish.fade) + finish.fade * 0.42f
                // 필름 입자는 중간 톤에서 가장 거칠고 아주 밝거나 어두운 곳에서는 잦아든다.
                val grain = (1 - GRAIN_COARSE) * gauss(rnd) + GRAIN_COARSE * coarse[(y / scale) * baseW + x / scale]
                l += grain * GRAIN * rough * (.6f + 1.6f * l * (1 - l)) + bands[y] + scuffs[i]
                l = l.coerceIn(0f, 1f)
                val r = gr + (ir - gr) * l + (rnd.nextFloat() - .5f) * CHROMA * rough * 255
                val g = gg + (ig - gg) * l
                val b = gb + (ib - gb) * l + (rnd.nextFloat() - .5f) * CHROMA * rough * 255
                pixels[i] = android.graphics.Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255),
                )
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap.asImageBitmap()
    }

    private fun luminance(c: Int): Float =
        (((c shr 16) and 0xFF) * 0.3f + ((c shr 8) and 0xFF) * 0.59f + (c and 0xFF) * 0.11f) / 255f

    /** 표준 정규분포 근사(균등분포 세 개의 합). 평균 0, 표준편차 1. */
    private fun gauss(rnd: Random): Float = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 1.5f) * 2f

    /**
     * 넓고 부드러운 얼룩(-1~1). 성긴 격자에 난수를 놓고 부드럽게 이어서, 단색 면이 '칠한 것'이 아니라
     * 빛을 받은 실제 표면처럼 보이게 한다.
     */
    private fun mottle(width: Int, height: Int, cell: Int, rnd: Random): FloatArray {
        val cols = width / cell + 2
        val rows = height / cell + 2
        val grid = FloatArray(cols * rows) { rnd.nextFloat() * 2 - 1 }
        fun ease(t: Float) = t * t * (3 - 2 * t)
        return FloatArray(width * height) { i ->
            val fx = (i % width).toFloat() / cell
            val fy = (i / width).toFloat() / cell
            val cx = fx.toInt()
            val cy = fy.toInt()
            val tx = ease(fx - cx)
            val ty = ease(fy - cy)
            val top = grid[cy * cols + cx] * (1 - tx) + grid[cy * cols + cx + 1] * tx
            val bottom = grid[(cy + 1) * cols + cx] * (1 - tx) + grid[(cy + 1) * cols + cx + 1] * tx
            top * (1 - ty) + bottom * ty
        }
    }

    /** 먼지 · 반점 · 세로 긁힘을 밝기 차이로 미리 찍어 둔다(대부분 밝은 티, 가끔 검은 점). */
    private fun scuffs(width: Int, height: Int, rnd: Random): FloatArray {
        val out = FloatArray(width * height)
        repeat((width * height * DUST_PER_PX).toInt()) {
            val size = 1 + rnd.nextInt(3)
            val cx = rnd.nextInt(width - size)
            val cy = rnd.nextInt(height - size)
            val tone = if (rnd.nextFloat() < .7f) .35f + rnd.nextFloat() * .4f else -(.3f + rnd.nextFloat() * .3f)
            for (y in cy until cy + size) for (x in cx until cx + size) out[y * width + x] += tone
        }
        repeat(1 + rnd.nextInt(2)) {
            var x = rnd.nextFloat() * width
            val top = rnd.nextInt(height / 2)
            val bottom = top + height / 3 + rnd.nextInt(height / 2)
            for (y in top until minOf(bottom, height)) {
                x += (rnd.nextFloat() - .5f) * .6f
                val col = x.toInt().coerceIn(0, width - 1)
                out[y * width + col] += .18f + rnd.nextFloat() * .1f
            }
        }
        return out
    }

    /** 몇몇 가로 띠를 옆으로 민다(px). 신호가 끊겼다 이어진 저화질 영상 한 장면처럼. */
    private fun tears(height: Int, rnd: Random): IntArray {
        val out = IntArray(height)
        repeat(TEARS) {
            val top = rnd.nextInt(height)
            val rows = 2 + rnd.nextInt(7)
            val shift = (3 + rnd.nextInt(6)) * (if (rnd.nextBoolean()) 1 else -1)
            for (y in top until minOf(top + rows, height)) out[y] = shift
        }
        return out
    }

    /** [1 2 1] 가로 · 세로 흐림 한 번. 칼같은 도형 경계를 렌즈로 찍은 것처럼 무르게 만든다. */
    private fun soften(src: FloatArray, width: Int, height: Int): FloatArray {
        val tmp = FloatArray(src.size)
        for (y in 0 until height) for (x in 0 until width) {
            val row = y * width
            tmp[row + x] = (src[row + maxOf(x - 1, 0)] + 2 * src[row + x] + src[row + minOf(x + 1, width - 1)]) / 4
        }
        val out = FloatArray(src.size)
        for (y in 0 until height) for (x in 0 until width) {
            out[y * width + x] = (tmp[maxOf(y - 1, 0) * width + x] + 2 * tmp[y * width + x] + tmp[minOf(y + 1, height - 1) * width + x]) / 4
        }
        return out
    }

    private fun sprite(rows: List<String>, palette: Map<Char, Int>): Bitmap {
        val bitmap = Bitmap.createBitmap(rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch -> palette[ch]?.let { bitmap.setPixel(x, y, it) } }
        }
        return bitmap
    }

    private const val ICON_SIZE = 64
    private val ICON_INK = 0xFFC9D3C9.toInt()
    private val ICON_GROUND = 0xFF0F1312.toInt()

    /** 등대 8×12칸. y 등불 · k 난간과 받침 · w 흰 몸통 · r 붉은 띠 */
    internal val LIGHT_SPRITE = listOf(
        "...yy...", "..yyyy..", "..kkkk..", "...ww...", "..wrrw..", "..wwww..",
        "..wrrw..", "..wwww..", ".wwrrww.", ".wwwwww.", "wwwwwwww", "kkkkkkkk",
    )

    private val FACE = listOf(
        ".....hhhhhh.....", "...hhhhhhhhhh...", "..hhhhhhhhhhhh..", "..hhsssssssshh..",
        "..hssssssssssh..", ".dsskksssskkssd.", ".dssssssssssssd.", ".dssssssdssssssd",
        "..dssssssssssd..", "..dssskkkksssd..", "...dssssssssd...", "....dssssssd....",
        ".....dssssd.....", "....kksssskk....", "..kkkkkkkkkkkk..", ".kkkkkkkkkkkkkk.",
    )
    private val FACE_TONE = mapOf('h' to 45, 's' to 205, 'd' to 120, 'k' to 25)

    // ═════════════════════════════════════════════════════════════════════════
    //  캔버스 도우미 (웹 CanvasRenderingContext2D 흉내)
    // ═════════════════════════════════════════════════════════════════════════

    private class Sketch(val c: Canvas, val w: Float, val h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun gray(v: Number): Int {
            val g = v.toInt().coerceIn(0, 255)
            return android.graphics.Color.rgb(g, g, g)
        }

        fun rgba(r: Int, g: Int, b: Int, a: Float): Int = android.graphics.Color.argb((a * 255).roundToInt(), r, g, b)

        private fun reset(style: Paint.Style) {
            p.reset()
            p.isAntiAlias = true
            p.style = style
        }

        fun fill(color: Int) {
            reset(Paint.Style.FILL)
            p.color = color
        }

        /** createLinearGradient(x0, y0, x1, y1) 에 회색 두 개 */
        fun fillLinear(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int) {
            reset(Paint.Style.FILL)
            p.shader = LinearGradient(x0, y0, x1, y1, gray(a), gray(b), Shader.TileMode.CLAMP)
        }

        /** grad(x, y0, y1, a, b): 세로 그라데이션 */
        fun fillVertical(y0: Float, y1: Float, a: Int, b: Int) = fillLinear(0f, y0, 0f, y1, a, b)

        fun fillRadial(cx: Float, cy: Float, radius: Float, colors: IntArray, stops: FloatArray? = null) {
            reset(Paint.Style.FILL)
            p.shader = RadialGradient(cx, cy, radius, colors, stops, Shader.TileMode.CLAMP)
        }

        fun stroke(color: Int, width: Float) {
            reset(Paint.Style.STROKE)
            p.color = color
            p.strokeWidth = width
        }

        fun rect(x: Float, y: Float, width: Float, height: Float) {
            c.drawRect(minOf(x, x + width), minOf(y, y + height), maxOf(x, x + width), maxOf(y, y + height), p)
        }

        fun full() = rect(0f, 0f, w, h)

        fun circle(cx: Float, cy: Float, r: Float) = c.drawCircle(cx, cy, r, p)

        fun oval(cx: Float, cy: Float, rx: Float, ry: Float, rotationRad: Float = 0f) {
            if (rotationRad == 0f) {
                c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p)
            } else {
                c.save()
                c.rotate(Math.toDegrees(rotationRad.toDouble()).toFloat(), cx, cy)
                c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p)
                c.restore()
            }
        }

        /** arc(cx, cy, r, from, to): 라디안, 시계 방향 */
        fun arc(cx: Float, cy: Float, r: Float, fromRad: Double, toRad: Double) {
            val start = Math.toDegrees(fromRad).toFloat()
            val sweep = Math.toDegrees(toRad - fromRad).toFloat()
            c.drawArc(cx - r, cy - r, cx + r, cy + r, start, sweep, false, p)
        }

        fun poly(vararg xy: Float) {
            val path = Path()
            path.moveTo(xy[0], xy[1])
            var i = 2
            while (i < xy.size) {
                path.lineTo(xy[i], xy[i + 1])
                i += 2
            }
            path.close()
            c.drawPath(path, p)
        }

        fun line(x0: Float, y0: Float, x1: Float, y1: Float) = c.drawLine(x0, y0, x1, y1, p)

        /** rrect(): 아이콘 밑그림의 둥근 사각형. 디더링 전 단계에서만 쓴다. */
        fun roundRect(x: Float, y: Float, width: Float, height: Float, r: Float) =
            c.drawRoundRect(RectF(x, y, x + width, y + height), r, r, p)

        fun text(value: String, x: Float, y: Float, size: Float, typeface: Typeface, align: Paint.Align = Paint.Align.LEFT) {
            p.textSize = size
            p.typeface = typeface
            p.textAlign = align
            c.drawText(value, x, y, p)
        }

        /** 웹판 face(): 16×16 얼굴 스프라이트. 크게 찍을 때는 흐리게. */
        fun face(cx: Float, cy: Float, scale: Float) {
            c.save()
            FACE.forEachIndexed { y, row ->
                row.forEachIndexed { i, ch ->
                    val tone = FACE_TONE[ch] ?: return@forEachIndexed
                    fill(gray(tone))
                    if (scale >= 3) p.maskFilter = BlurMaskFilter(scale * 0.45f, BlurMaskFilter.Blur.NORMAL)
                    rect(cx + (i - 8) * scale, cy + (y - 8) * scale, scale, scale)
                }
            }
            p.maskFilter = null
            c.restore()
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  사진 (웹판 PAINT)
    // ═════════════════════════════════════════════════════════════════════════

    private fun photoPainter(picture: Picture): (Sketch) -> Unit = when (picture) {
        Picture.WALL -> ::paintWall
        Picture.CONTRACT -> ::paintContract
        Picture.FISH -> ::paintFish
        Picture.LIGHT -> ::paintLight
        Picture.COFFEE -> ::paintCoffee
        Picture.KANG -> ::paintKang
        Picture.KANGCUP -> ::paintKangCup
        Picture.PODIUM -> ::paintPodium
        Picture.RADIO -> ::paintRadio
        Picture.CCTV -> ::paintCctv
        Picture.SCAN -> ::paintScan
        Picture.GROUP -> ::paintGroup
        Picture.FOOD -> ::paintFood
        Picture.ISLAND -> ::paintIsland
        Picture.HARBOR -> ::paintHarbor
    }

    private fun paintWall(s: Sketch) = with(s) {
        // 빛줄기는 여기 굽지 않는다. 홈 화면이 등불 자리([WALL_LAMP])에서 도는 빛을 따로 그린다.
        fillVertical(0f, h, 10, 70); full()
        fill(gray(150)); poly(w * .6f, h * .38f, w * .66f, h * .38f, w * .69f, h * .62f, w * .57f, h * .62f)
        fill(gray(240)); rect(w * .6f, h * .34f, w * .06f, h * .04f)
        fill(gray(35)); rect(0f, h * .62f, w, h)
        fill(gray(55)); for (i in 0 until 9) rect(0f, h * (.66f + i * .04f), w, 1f)
    }

    private fun paintContract(s: Sketch) = with(s) {
        fill(gray(25)); full()
        c.save()
        c.translate(w / 2, h / 2)
        c.rotate(Math.toDegrees(-0.07).toFloat())
        fill(gray(232)); rect(-w * .36f, -h * .44f, w * .72f, h * .88f)
        fill(gray(60)); rect(-w * .28f, -h * .36f, w * .56f, h * .07f)
        fill(gray(125)); for (i in 0 until 8) rect(-w * .28f, -h * .22f + i * h * .075f, w * (if (i % 3 != 0) .42f else .56f), h * .028f)
        stroke(gray(80), 2f); circle(w * .18f, h * .3f, h * .08f)
        c.restore()
    }

    private fun paintFish(s: Sketch) = with(s) {
        fillVertical(0f, h * .55f, 210, 120); rect(0f, 0f, w, h * .55f)
        fillVertical(h * .55f, h, 90, 30); rect(0f, h * .55f, w, h)
        fill(gray(20)); circle(w * .4f, h * .3f, h * .09f); rect(w * .32f, h * .39f, w * .16f, h * .42f)
        fill(gray(235)); oval(w * .62f, h * .5f, w * .14f, h * .06f); poly(w * .76f, h * .5f, w * .85f, h * .42f, w * .85f, h * .58f)
    }

    private fun paintLight(s: Sketch) = with(s) {
        fillVertical(0f, h, 25, 100); full()
        fill(rgba(255, 255, 255, 0.4f)); poly(w * .5f, h * .27f, w * 1.1f, h * .08f, w * 1.1f, h * .44f)
        fill(gray(215)); poly(w * .44f, h * .3f, w * .56f, h * .3f, w * .6f, h * .85f, w * .4f, h * .85f)
        fill(gray(70)); rect(w * .41f, h * .48f, w * .18f, h * .06f); rect(w * .4f, h * .66f, w * .2f, h * .06f)
        fill(gray(250)); rect(w * .46f, h * .21f, w * .08f, h * .09f)
        fill(gray(45)); rect(0f, h * .85f, w, h * .15f)
    }

    private fun paintCoffee(s: Sketch) = with(s) {
        fillVertical(0f, h, 125, 55); full()
        listOf(.32f to false, .68f to true).forEach { (cx, black) ->
            fill(gray(232)); oval(w * cx, h * .56f, w * .13f, h * .17f)
            fill(gray(if (black) 35 else 160)); oval(w * cx, h * .46f, w * .1f, h * .06f)
        }
        fill(gray(215)); rect(w * .1f, h * .78f, w * .1f, h * .035f); rect(w * .12f, h * .84f, w * .1f, h * .035f)
    }

    private fun paintKang(s: Sketch) = with(s) {
        fillVertical(0f, h, 170, 90); full()
        fill(gray(28)); oval(w * .5f, h * 1.02f, w * .42f, h * .32f)
        fill(gray(235)); poly(w * .46f, h * .72f, w * .54f, h * .72f, w * .5f, h * .86f)
        face(w * .5f, h * .44f, max(2, (h / 28).roundToInt()).toFloat())
    }

    private fun paintKangCup(s: Sketch) = with(s) {
        paintKang(s)
        fill(gray(240)); rect(w * .66f, h * .62f, w * .14f, h * .16f)
        fill(gray(20)); rect(w * .67f, h * .63f, w * .12f, h * .03f)
        fill(gray(200)); rect(w * .62f, h * .74f, w * .2f, h * .1f)
    }

    private fun paintPodium(s: Sketch) = with(s) {
        fillVertical(0f, h, 60, 150); full()
        fill(gray(220)); rect(w * .1f, h * .08f, w * .8f, h * .14f)
        fill(gray(60)); rect(w * .18f, h * .12f, w * .64f, h * .05f)
        face(w * .5f, h * .46f, max(2, (h / 30).roundToInt()).toFloat())
        fill(gray(30)); rect(w * .34f, h * .66f, w * .32f, h * .34f)
        fill(gray(180)); rect(w * .3f, h * .7f, w * .4f, h * .3f)
    }

    private fun paintRadio(s: Sketch) = with(s) {
        fill(gray(18)); full()
        fill(gray(240)); rect(w * .66f, h * .07f, w * .26f, h * .12f)
        fill(gray(20)); rect(w * .69f, h * .1f, w * .2f, h * .06f)
        face(w * RADIO_FACE.cx, h * RADIO_FACE.cy, RADIO_FACE.scale(h))
        stroke(gray(160), max(2f, h / 40)); arc(w * .4f, h * .44f, h * .25f, PI * 1.08, PI * 1.92)
        fill(gray(130)); rect(w * .66f, h * .45f, w * .12f, h * .12f); rect(w * .71f, h * .57f, w * .02f, h * .43f)
        fill(gray(255)); rect(w * .43f, h * .5f, max(1f, h / 60), h * .08f)
    }

    private fun paintCctv(s: Sketch) = with(s) {
        val noise = Random(419)
        for (y in 0 until h.toInt()) for (i in 0 until w.toInt()) {
            fill(gray(30 + noise.nextFloat() * 50)); rect(i.toFloat(), y.toFloat(), 1f, 1f)
        }
        fill(gray(80)); rect(0f, h * .78f, w, h * .22f)
        fill(gray(150)); rect(w * .38f, h * .55f, w * .24f, h * .3f); rect(w * .3f, h * .3f, w * .08f, h * .3f); rect(w * .62f, h * .3f, w * .08f, h * .3f)
        face(w * CCTV_FACE.cx, h * CCTV_FACE.cy, CCTV_FACE.scale(h))
        fill(gray(255)); text("CAM03 0419", 3f, h / 9 + 2, max(6f, h / 10), Typeface.MONOSPACE)
    }

    private fun paintScan(s: Sketch) = with(s) {
        fill(gray(40)); full()
        fill(gray(222)); rect(w * .1f, h * .06f, w * .8f, h * .9f)
        fill(gray(90)); for (i in 0 until 10) rect(w * .16f, h * (.14f + i * .07f), w * (if (i % 4 != 0) .5f else .66f), h * .02f)
        stroke(gray(60), 1.5f); oval(w * .72f, h * .66f, w * .07f, h * .1f)
        fill(gray(30)); rect(w * .66f, h * .58f, w * .05f, h * .04f)
    }

    private fun paintGroup(s: Sketch) = with(s) {
        fillVertical(0f, h, 200, 120); full()
        fill(gray(150)); rect(w * .05f, h * .1f, w * .9f, h * .45f)
        fill(gray(90)); for (i in 0 until 6) rect(w * (.1f + i * .14f), h * .18f, w * .08f, h * .12f)
        for (i in 0 until 5) {
            fill(gray(25)); circle(w * (.18f + i * .16f), h * .56f, h * .07f); rect(w * (.13f + i * .16f), h * .62f, w * .1f, h * .38f)
        }
    }

    private fun paintFood(s: Sketch) = with(s) {
        fill(gray(70)); full()
        fill(gray(230)); oval(w * .5f, h * .55f, w * .38f, h * .3f)
        fill(gray(110)); for (i in 0 until 9) oval(w * (.3f + (i % 3) * .2f), h * (.45f + floor(i / 3f) * .1f), w * .06f, h * .03f, i.toFloat())
    }

    private fun paintIsland(s: Sketch) = with(s) {
        fillVertical(0f, h * .6f, 230, 160); full()
        fill(gray(250)); circle(w * .75f, h * .25f, h * .1f)
        fillVertical(h * .6f, h, 120, 60); rect(0f, h * .6f, w, h)
        fill(gray(40)); c.drawArc(w * .35f - w * .25f, h * .6f - h * .1f, w * .35f + w * .25f, h * .6f + h * .1f, 180f, 180f, false, p)
        fill(gray(200)); rect(w * .38f, h * .38f, w * .03f, h * .14f)
    }

    private fun paintHarbor(s: Sketch) = with(s) {
        fillVertical(0f, h, 15, 50); full()
        fill(gray(230)); for (i in 0 until 14) rect((i * 37) % w, h * .55f + (i * 13) % (h * .1f), 1f, 1f)
        fill(gray(70)); rect(0f, h * .65f, w, h * .35f)
        fill(gray(25)); rect(w * .5f, h * .4f, w * .4f, h * .26f)
        fill(gray(120)); rect(w * .56f, h * .46f, w * .28f, h * .03f)
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  홈 아이콘 64×64 (웹판 IPAINT)
    // ═════════════════════════════════════════════════════════════════════════

    private fun iconPainter(app: AppId): (Sketch) -> Unit = when (app) {
        AppId.MESSENGER -> ::iconMessenger
        AppId.WEB -> ::iconWeb
        AppId.INSTA -> ::iconInsta
        AppId.FACEBOOK -> ::iconFacebook
        AppId.PARAN -> ::iconParan
        AppId.VAULT -> ::iconVault
        AppId.ROOM -> ::iconRoom
        AppId.SETTINGS -> ::iconSettings
    }

    private val MONO_BOLD: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val SERIF_BOLD: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)

    private fun iconMessenger(s: Sketch) = with(s) {
        fillVertical(10f, 46f, 228, 118); roundRect(8f, 10f, 48f, 34f, 7f); poly(18f, 43f, 13f, 55f, 29f, 43f)
        fill(gray(28)); listOf(Triple(16f, 19f, 32f), Triple(16f, 26f, 26f), Triple(16f, 33f, 18f)).forEach { (a, b, width) -> rect(a, b, width, 3f) }
        stroke(gray(255), 1f); roundRect(9.5f, 11.5f, 45f, 31f, 6f)
    }

    private fun iconWeb(s: Sketch) = with(s) {
        fillRadial(28f, 27f, 26f, intArrayOf(gray(250), gray(70))); circle(32f, 32f, 23f)
        stroke(gray(18), 1.6f); circle(32f, 32f, 23f)
        listOf(9f, 16f).forEach { rx -> oval(32f, 32f, rx, 23f) }
        line(32f, 9f, 32f, 55f)
        listOf(-12f, 0f, 12f).forEach { dy ->
            val hw = sqrt(23f * 23f - dy * dy)
            line(32f - hw, 32f + dy, 32f + hw, 32f + dy)
        }
    }

    private fun iconInsta(s: Sketch) = with(s) {
        fillVertical(16f, 52f, 212, 108); roundRect(7f, 18f, 50f, 34f, 5f); rect(16f, 13f, 14f, 7f)
        fill(gray(22)); circle(32f, 35f, 13f)
        fillRadial(30f, 33f, 10f, intArrayOf(gray(245), gray(120), gray(18)), floatArrayOf(0f, .35f, 1f)); circle(32f, 35f, 9.5f)
        fill(gray(250)); rect(46f, 22f, 6f, 4f)
        stroke(gray(255), 1f); roundRect(8.5f, 19.5f, 47f, 31f, 4f)
    }

    private fun iconFacebook(s: Sketch) = with(s) {
        fillVertical(8f, 56f, 150, 52); roundRect(9f, 8f, 46f, 48f, 6f)
        fill(gray(246)); text("f", 30f, 50f, 40f, SERIF_BOLD, Paint.Align.CENTER); text("95", 46f, 52f, 10f, MONO_BOLD, Paint.Align.CENTER)
        stroke(gray(205), 1f); roundRect(10.5f, 9.5f, 43f, 45f, 5f)
    }

    private fun iconParan(s: Sketch) = with(s) {
        fillVertical(8f, 46f, 218, 128); roundRect(7f, 7f, 50f, 38f, 4f)
        fill(gray(16)); rect(12f, 12f, 40f, 28f)
        fill(gray(228)); text(">go", 15f, 22f, 9f, MONO_BOLD); rect(15f, 27f, 22f, 2f); rect(15f, 32f, 14f, 2f); rect(31f, 32f, 5f, 2f)
        fill(gray(150)); rect(27f, 45f, 10f, 5f)
        fillVertical(50f, 58f, 205, 88); rect(12f, 50f, 40f, 7f)
        fill(gray(55)); for (i in 0 until 9) rect(14f + i * 4, 52f, 2f, 1f)
    }

    private fun iconVault(s: Sketch) = with(s) {
        fillVertical(6f, 58f, 205, 68); roundRect(8f, 7f, 48f, 48f, 3f)
        fill(gray(38)); rect(12f, 11f, 40f, 40f)
        fillVertical(12f, 50f, 172, 78); rect(14f, 13f, 36f, 36f)
        fillRadial(30.5f, 29.5f, 11f, intArrayOf(gray(246), gray(88))); circle(32f, 31f, 10f)
        stroke(gray(18), 1.2f)
        for (i in 0 until 12) {
            val a = i * PI / 6
            line(32f + cos(a).toFloat() * 11, 31f + sin(a).toFloat() * 11, 32f + cos(a).toFloat() * 13.5f, 31f + sin(a).toFloat() * 13.5f)
        }
        fill(gray(22)); rect(31f, 22f, 2f, 7f)
        fill(gray(232)); rect(44f, 26f, 3f, 12f)
        fill(gray(28)); rect(12f, 55f, 7f, 3f); rect(45f, 55f, 7f, 3f)
    }

    private fun iconRoom(s: Sketch) = with(s) {
        fill(gray(28)); rect(14f, 4f, 36f, 56f)
        fillLinear(16f, 0f, 48f, 0f, 178, 92); rect(17f, 7f, 30f, 51f)
        stroke(gray(58), 1.2f); rect(21f, 23f, 22f, 13f); rect(21f, 40f, 22f, 14f)
        fill(gray(238)); rect(25f, 11f, 14f, 8f)
        fill(gray(18)); text("203", 32f, 17.5f, 7f, MONO_BOLD, Paint.Align.CENTER)
        fill(gray(250)); circle(42f, 36f, 2f)
        fill(gray(240)); rect(17f, 58f, 30f, 2f)
    }

    private fun iconSettings(s: Sketch) = with(s) {
        val cx = 32f
        val cy = 32f
        val n = 10
        val gear = Path()
        for (i in 0 until n * 2) {
            val a = i * PI / n
            val r = if (i % 2 != 0) 18f else 24f
            val a2 = a + PI / n * .5
            val x1 = cx + cos(a).toFloat() * r
            val y1 = cy + sin(a).toFloat() * r
            if (i == 0) gear.moveTo(x1, y1) else gear.lineTo(x1, y1)
            gear.lineTo(cx + cos(a2).toFloat() * r, cy + sin(a2).toFloat() * r)
        }
        gear.close()
        fillRadial(29f, 28f, 26f, intArrayOf(gray(246), gray(82))); c.drawPath(gear, p)
        stroke(gray(18), 1.2f); c.drawPath(gear, p)
        fill(gray(14)); circle(cx, cy, 8f)
        stroke(gray(205), 1.2f); circle(cx, cy, 12f)
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  203호 (웹판 roomURL)
    // ═════════════════════════════════════════════════════════════════════════

    /** 사각형만으로 그리는 도트 화판. 좌표와 크기는 도트 단위이고, 색에 투명도를 넣으면 겹쳐 칠한다. */
    private class Dots(val width: Int, val height: Int, scale: Int) {
        val bitmap: Bitmap = Bitmap.createBitmap(width * scale, height * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { scale(scale.toFloat(), scale.toFloat()) }
        val paint = Paint()

        fun r(color: Long, x: Number, y: Number, w: Number, h: Number) {
            paint.color = color.toInt()
            canvas.drawRect(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat(), paint)
        }

        /** 3×5 도트 숫자 */
        fun digit(value: Char, x: Int, y: Int, color: Long) {
            val rows = DIGITS[value] ?: return
            rows.forEachIndexed { dy, row -> row.forEachIndexed { dx, ch -> if (ch == '#') r(color, x + dx, y + dy, 1, 1) } }
        }

        /** 한 점의 불빛이 번지고 구석이 어두워진다. 그라데이션은 여기서만 쓰고, 뒤따르는 잡음과 함께 도트에 구워진다. */
        fun glow(cx: Float, cy: Float, radius: Float, light: Int, dark: Int) {
            paint.color = 0xFF000000.toInt()     // 직전에 칠한 색의 투명도가 그라데이션에 곱해지지 않게 한다.
            paint.shader = RadialGradient(cx, cy, radius, intArrayOf(light, dark), floatArrayOf(0.04f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }

        /** 필름처럼 고르지 않은 잡음을 도트마다 얹는다. */
        fun grain(seed: Int, amount: Int): Bitmap {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val noise = Random(seed)
            for (i in pixels.indices) {
                val c = pixels[i]
                val n = ((noise.nextFloat() - .5f) * amount).roundToInt()
                val red = (((c shr 16) and 0xFF) + n).coerceIn(0, 255)
                val green = (((c shr 8) and 0xFF) + n).coerceIn(0, 255)
                val blue = ((c and 0xFF) + n).coerceIn(0, 255)
                pixels[i] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
            }
            bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return bitmap
        }
    }

    private val DIGITS = mapOf(
        '0' to listOf("###", "#.#", "#.#", "#.#", "###"),
        '1' to listOf(".#.", "##.", ".#.", ".#.", "###"),
        '2' to listOf("###", "..#", "###", "#..", "###"),
        '3' to listOf("###", "..#", "###", "..#", "###"),
        '4' to listOf("#.#", "#.#", "###", "..#", "..#"),
        '8' to listOf("###", "#.#", "###", "#.#", "###"),
        '9' to listOf("###", "#.#", "###", "..#", "###"),
    )

    private const val WALL = 0xFF18202B
    private const val WALL_STRIPE = 0xFF1C2632
    private const val WOOD = 0xFF5A3A22
    private const val FLOOR = 0xFF382A1E

    /**
     * 파란여관 203호. 오래 닫아 둔 여관방이다: 줄무늬 벽지에 물 얼룩과 곰팡이, 멈춘 달력, 알전구 하나.
     * 조사 지점(창문 · 환풍구 · 거울 · 문 · 침대 · 믹스커피 · OTP)의 자리는 [kr.paranos.stolenlife.data.RoomSpot] 의 비율과 맞춰져 있다.
     */
    private fun paintRoom(): Bitmap = Dots(120, 160, 2).run {
        // 벽: 줄무늬 벽지에 작은 무늬, 천장 몰딩
        r(WALL, 0, 0, 120, 104)
        for (x in 0 until 120 step 6) r(WALL_STRIPE, x, 0, 3, 104)
        for (y in 8 until 100 step 12) for (x in 4 until 120 step 12) r(0xFF243040, x, y, 1, 1)
        r(0xFF10161E, 0, 0, 120, 3); r(0xFF263242, 0, 3, 120, 1)
        // 물 얼룩: 환풍구 아래로 흘러내린 자국, 왼쪽 위 구석
        r(0xFF141B24, 92, 23, 2, 17); r(0xFF141B24, 100, 23, 1, 23); r(0xFF141B24, 106, 23, 2, 11)
        r(0xFF141B24, 0, 4, 8, 6); r(0xFF141B24, 0, 10, 4, 5)
        // 곰팡이: 왼쪽 아래 구석
        listOf(1 to 90, 3 to 94, 2 to 97, 5 to 96, 0 to 86, 4 to 91, 7 to 98, 1 to 99).forEach { (x, y) -> r(0xFF1C2E24, x, y, 2, 1) }
        // 걸레받이와 마루
        r(0xFF3B2A1C, 0, 100, 120, 4); r(0xFF55402C, 0, 100, 120, 1)
        r(FLOOR, 0, 104, 120, 56)
        for (y in 108 until 160 step 8) r(0xFF281C13, 0, y, 120, 1)
        for (row in 0 until 7) {
            var x = (row * 17) % 40
            while (x < 120) {
                r(0xFF281C13, x, 105 + row * 8, 1, 7)
                x += 40
            }
        }

        // 창문: 커튼 봉과 낡은 커튼, 밤바다와 월포항 불빛
        r(0xFF4B3F52, 5, 13, 43, 2)
        r(0xFF2E2E2E, 8, 15, 38, 30); r(0xFF3F3F3F, 9, 16, 36, 28)
        r(0xFF0A1430, 11, 18, 32, 24); r(0xFF0D1A3A, 11, 30, 32, 6); r(0xFF071022, 11, 36, 32, 6)
        listOf(14 to 21, 22 to 19, 31 to 23, 38 to 20, 18 to 26, 35 to 27).forEach { (x, y) -> r(0xFF9FB3D1, x, y, 1, 1) }
        r(0xFF05080F, 11, 35, 32, 1)
        listOf(13, 17, 21, 30, 34, 38, 41).forEach { x -> r(0xFFCFAE62, x, 34, 1, 1); r(0xFF6B5A33, x, 37, 1, 2) }
        r(0xFF3F3F3F, 26, 18, 2, 24); r(0xFF3F3F3F, 11, 29, 32, 1)
        r(0xFF4A4A4A, 7, 44, 40, 2); r(0xFF242424, 7, 46, 40, 1)
        r(0xFF4C4060, 5, 15, 7, 33); r(0xFF392F49, 7, 15, 1, 33); r(0xFF392F49, 10, 15, 1, 33)
        r(0xFF4C4060, 42, 15, 5, 13); r(0xFF392F49, 44, 15, 1, 13)
        // 창으로 든 달빛이 바닥에 비스듬히 떨어진다(창살 그림자가 가운데를 가른다).

        // 멈춘 달력
        r(0xFF2A2A2A, 60, 16, 2, 2)
        r(0xFFA9A396, 54, 18, 14, 19); r(0xFF7A2A2A, 54, 18, 14, 4); r(0xFF938D81, 54, 35, 14, 2)
        for (row in 0 until 4) for (col in 0 until 5) r(0xFF6E695F, 56 + col * 2, 24 + row * 3, 1, 1)

        // 알전구
        r(0xFF0C0C0C, 70, 0, 1, 10); r(0xFF2A2A2A, 69, 10, 3, 2); r(0xFFFFE2A0, 69, 12, 3, 4); r(0xFFFFF6DA, 70, 13, 1, 2)

        // 환풍구: 살과 네 귀의 나사
        r(0xFF2A2E33, 86, 8, 26, 16); r(0xFF4A4F55, 87, 9, 24, 14)
        for (i in 0 until 5) {
            val y = 11 + (i * 2.4).roundToInt()
            r(0xFF202428, 89, y, 20, 1); r(0xFF5E646B, 89, y + 1, 20, 1)
        }
        listOf(88 to 10, 109 to 10, 88 to 21, 109 to 21).forEach { (x, y) -> r(0xFF9AA0A8, x, y, 1, 1) }

        // 거울: 고개를 돌린 형체만 비친다. 옆에 작은 선반과 양치컵
        r(0xFF4E3E26, 6, 49, 24, 36)
        r(0xFF6D5A3A, 7, 50, 22, 34); r(0xFF8A734A, 7, 50, 22, 1); r(0xFF8A734A, 7, 50, 1, 34)
        r(0xFF7F97A3, 9, 52, 18, 30); r(0xFF6C8490, 9, 68, 18, 14)
        r(0xFF4E626C, 14, 60, 8, 8); r(0xFF4E626C, 12, 68, 12, 14)
        r(0xFFA9C0CA, 11, 54, 2, 10); r(0xFFA9C0CA, 14, 53, 1, 6)
        r(WOOD, 33, 79, 11, 2); r(0xFF3E2716, 34, 81, 1, 2); r(0xFF3E2716, 42, 81, 1, 2)
        r(0xFFAEB6BB, 36, 74, 4, 5); r(0xFF8E969B, 39, 74, 1, 5); r(0xFF7FA0B0, 38, 70, 1, 4)

        // 문: 판 두 개, 호수 판, 문구멍, 손잡이와 열쇠 구멍. 문 아래로 복도 불빛이 샌다.
        r(0xFF24160C, 90, 45, 28, 62)
        r(0xFF3A2416, 91, 46, 26, 60); r(0xFF4A3020, 93, 48, 22, 56)
        r(0xFF3A2416, 96, 55, 16, 19); r(0xFF432B1B, 97, 56, 14, 17)
        r(0xFF3A2416, 96, 79, 16, 22); r(0xFF432B1B, 97, 80, 14, 20)
        r(0xFFB8B1A2, 100, 49, 8, 4); listOf(101, 103, 105).forEach { x -> r(0xFF2A2A2A, x, 50, 1, 2) }
        r(0xFF6A6A6A, 104, 54, 1, 1)
        r(0xFFD9B44A, 111, 76, 2, 3); r(0xFF8A6E22, 111, 80, 1, 2)
        r(0xFFC9A45A, 93, 105, 22, 1); r(0x40C9A45A, 92, 106, 24, 2)

        // 침대: 머리판, 가운데가 꺼진 매트리스, 눌린 베개, 발치에 접어 둔 담요
        r(0xFF3E2C1E, 0, 92, 3, 48); r(0xFF5B4636, 0, 92, 3, 1)
        r(0x66000000, 4, 140, 48, 4)
        r(0xFF5B4636, 2, 110, 52, 30)
        r(0xFFC9C1B2, 3, 106, 50, 22)
        r(0xFFB8B0A1, 20, 110, 16, 2); r(0xFFA8A092, 23, 112, 10, 1)
        r(0xFFE4DDD0, 5, 104, 16, 8); r(0xFFD2CBBE, 9, 106, 7, 3); r(0xFFB5AD9E, 5, 112, 16, 1)
        r(0xFF8E97A6, 36, 108, 17, 18); r(0xFF7A8392, 36, 108, 17, 2); r(0xFF6A7382, 41, 110, 1, 16); r(0xFF6A7382, 47, 110, 1, 16)
        r(0xFF9A9284, 3, 124, 50, 4)
        r(0xFF2F2218, 3, 140, 3, 5); r(0xFF2F2218, 50, 140, 3, 5)

        // 창으로 든 달빛이 침대 발치의 바닥에 비스듬히 떨어진다(창살 그림자가 가운데를 가른다).
        for (y in 146 until 159) {
            val x = 14 + ((y - 146) * 1.1f).roundToInt()
            r(0x346C8CB0, x, y, 11, 1); r(0x346C8CB0, x + 13, y, 11, 1)
        }

        // 탁자: 서랍 하나. 위에 종이컵 믹스커피와 스틱 봉지, OTP 토큰
        r(0x55000000, 59, 133, 34, 3)
        r(WOOD, 58, 104, 36, 5); r(0xFF70492B, 58, 104, 36, 1)
        r(0xFF523520, 63, 109, 26, 6); r(0xFFD9B44A, 75, 111, 2, 1)
        r(0xFF4A2F1B, 60, 109, 3, 24); r(0xFF4A2F1B, 89, 109, 3, 24)
        r(0xFFEEEEEE, 63, 97, 7, 7); r(0xFFCFCFCF, 69, 98, 1, 6); r(0xFF6B4A2A, 64, 97, 5, 1)
        r(0x66FFFFFF, 65, 94, 1, 2); r(0x44FFFFFF, 67, 92, 1, 2)
        r(0xFFD8C8A0, 72, 102, 5, 2); r(0xFFB98F2E, 72, 102, 1, 2)
        r(0xFF8A8A8A, 77, 101, 2, 1); r(0xFF111111, 79, 100, 8, 4); r(0xFF7A7A7A, 80, 101, 3, 2); r(0xFFB4483C, 85, 101, 1, 1)

        glow(70f, 14f, 24f, 0x66FFE2A0, 0x00000000)          // 알전구 둘레의 빛무리
        glow(70f, 16f, 150f, 0x38FFDC96, 0x74000000)
        grain(203, 14)
    }

    /**
     * 조사 지점을 가까이서 본 그림(80×60 도트). 방을 누르면 화면이 다가간 뒤 이 그림이 뜬다.
     * [changed] 는 그 지점의 상태가 달라졌을 때의 그림이다:
     *   창문 · 문  3장(포위) — 항구의 경광등, 문틈 불빛을 가린 발 그림자
     *   환풍구     바인더를 꺼낸 뒤 — 살 뒤가 비어 있다
     *   믹스커피    마신 뒤 — 김이 없고 컵 바닥에 테만 남았다
     *   OTP        누른 뒤 — 숫자가 뜨고 LED 가 켜졌다
     */
    fun roomDetail(spot: kr.paranos.stolenlife.data.RoomSpot, changed: Boolean, focus: Int = DETAIL_SHARP): ImageBitmap =
        cache.getOrPut("detail:${spot.name}:$changed:$focus") {
            val sharp = paintDetail(spot, changed)
            // 초점이 맞기 전: 같은 그림을 굵은 모자이크로 줄인다(8×6 → 16×12 → 32×24 → 원본).
            val coarse = DETAIL_STEPS.getOrNull(focus)
            (if (coarse == null) sharp else Bitmap.createScaledBitmap(sharp, coarse, coarse * 3 / 4, true)).asImageBitmap()
        }

    /** [roomDetail] 의 초점 단계. 0 이 가장 거칠고 [DETAIL_SHARP] 가 원본이다. */
    const val DETAIL_SHARP = 3
    private val DETAIL_STEPS = listOf(8, 16, 32)

    private fun paintDetail(spot: kr.paranos.stolenlife.data.RoomSpot, changed: Boolean): Bitmap = Dots(80, 60, 3).run {
        when (spot) {
            kr.paranos.stolenlife.data.RoomSpot.WINDOW -> {
                r(0xFF2E2E2E, 0, 0, 80, 60)
                r(0xFF0A1430, 4, 4, 72, 52); r(0xFF0D1A3A, 4, 26, 72, 10); r(0xFF071022, 4, 38, 72, 18)
                listOf(12 to 9, 20 to 14, 31 to 8, 45 to 12, 52 to 18, 63 to 9, 70 to 15, 26 to 20, 58 to 22).forEach { (x, y) -> r(0xFF9FB3D1, x, y, 1, 1) }
                r(0xFFD8DCE8, 67, 8, 3, 1); r(0xFFD8DCE8, 66, 9, 2, 3); r(0xFFD8DCE8, 67, 12, 3, 1)
                // 수평선의 섬과 등대. 3장의 밤에는 불이 꺼져 있다("오늘 밤 백로도 등대 소등").
                r(0xFF060B18, 50, 25, 16, 1); r(0xFF060B18, 53, 24, 9, 1); r(0xFF060B18, 60, 21, 1, 3)
                if (!changed) { r(0xFFF2D680, 60, 20, 1, 1); r(0x55F2D680, 59, 20, 3, 1) }
                // 방파제와 배
                r(0xFF05080F, 4, 36, 72, 2); r(0xFF05080F, 48, 34, 24, 2)
                r(0xFF05080F, 20, 40, 11, 2); r(0xFF05080F, 25, 34, 1, 6)
                // 항구 불빛과 물에 비친 그림자
                listOf(8, 15, 22, 31, 38, 46, 53, 61, 68).forEach { x -> r(0xFFE2BE6A, x, 35, 2, 1); r(0xFF7A6638, x, 40, 1, 3); r(0xFF4A3F26, x, 45, 1, 2) }
                if (changed) {
                    r(0x40D0483C, 50, 29, 8, 8); r(0x403C6CD0, 58, 29, 8, 8)
                    r(0xFFD0483C, 53, 32, 2, 2); r(0xFF3C6CD0, 61, 32, 2, 2)
                    r(0xFF7A2A24, 53, 39, 2, 6); r(0xFF24407A, 61, 39, 2, 6)
                }
                // 창살과 유리에 비친 빛, 커튼 자락, 창턱
                r(0xFF3F3F3F, 38, 4, 4, 52); r(0xFF3F3F3F, 4, 27, 72, 2)
                r(0x22FFFFFF, 10, 7, 2, 15); r(0x18FFFFFF, 14, 6, 1, 10)
                r(0xFF3A3144, 0, 0, 9, 60); r(0xFF2E2736, 3, 0, 1, 60); r(0xFF2E2736, 6, 0, 1, 60)
                r(0xFF4A4A4A, 0, 56, 80, 4)
            }

            kr.paranos.stolenlife.data.RoomSpot.VENT -> {
                r(WALL, 0, 0, 80, 60); for (x in 0 until 80 step 8) r(WALL_STRIPE, x, 0, 4, 60)
                r(0xFF141B24, 22, 54, 2, 6); r(0xFF141B24, 40, 54, 1, 6); r(0xFF141B24, 57, 54, 2, 6)
                r(0xFF2A2E33, 6, 5, 68, 50); r(0xFF4A4F55, 8, 7, 64, 46)
                r(0xFF0C0E10, 12, 11, 56, 38)
                if (!changed) {
                    // 살 사이로 서류철 한 귀가 보인다.
                    r(0xFFCFC8B8, 24, 20, 32, 24); r(0xFF8C2D2D, 24, 20, 32, 4); r(0xFF2A2A2A, 37, 18, 6, 4)
                }
                for (i in 0 until 6) {
                    val y = 12 + i * 6
                    r(0xFF5E646B, 10, y, 60, 2); r(0xFF33383D, 10, y + 2, 60, 2)
                }
                listOf(9 to 8, 69 to 8, 9 to 50).forEach { (x, y) -> r(0xFF9AA0A8, x, y, 2, 2) }
                // 한 귀의 나사는 풀려서 매달려 있다.
                r(0xFF1A1D20, 69, 50, 2, 2); r(0xFF9AA0A8, 71, 52, 2, 3)
            }

            kr.paranos.stolenlife.data.RoomSpot.MIRROR -> {
                r(WALL, 0, 0, 80, 60); for (x in 0 until 80 step 8) r(WALL_STRIPE, x, 0, 4, 60)
                r(0xFF4E3E26, 9, 1, 62, 58)
                r(0xFF6D5A3A, 10, 2, 60, 56); r(0xFF8A734A, 10, 2, 60, 1); r(0xFF8A734A, 10, 2, 1, 56)
                r(0xFF7F97A3, 14, 6, 52, 48); r(0xFF6C8490, 14, 34, 52, 20)
                // 비친 사람: 얼굴이 없다. 고개를 돌리고 있어서.
                r(0xFF46585F, 32, 15, 16, 17); r(0xFF3A4A50, 32, 15, 16, 5); r(0xFF46585F, 37, 32, 6, 3); r(0xFF46585F, 24, 35, 32, 19)
                r(0x55FFFFFF, 18, 9, 3, 22); r(0x33FFFFFF, 23, 8, 1, 14)
                listOf(50 to 12, 58 to 20, 54 to 40, 20 to 44, 61 to 47).forEach { (x, y) -> r(0xFF6C8490, x, y, 2, 1) }
            }

            kr.paranos.stolenlife.data.RoomSpot.DOOR -> {
                r(0xFF4A3020, 0, 0, 80, 60)
                for (x in 4 until 80 step 9) r(0xFF432B1B, x, 0, 1, 52)
                r(0xFF3A2416, 0, 0, 80, 3)
                // 호수 판
                r(0xFF8A8478, 29, 5, 22, 11); r(0xFFB8B1A2, 30, 6, 20, 9)
                digit('2', 33, 8, 0xFF2A2A2A); digit('0', 38, 8, 0xFF2A2A2A); digit('3', 43, 8, 0xFF2A2A2A)
                // 문구멍, 손잡이, 열쇠 구멍
                r(0xFF1A1A1A, 39, 21, 3, 3); r(0xFF6A6A6A, 40, 22, 1, 1)
                r(0xFF8A6E22, 55, 29, 10, 10); r(0xFFD9B44A, 56, 30, 8, 8); r(0xFFF2D680, 57, 31, 3, 2)
                r(0xFF1A1208, 59, 43, 2, 2); r(0xFF1A1208, 59, 45, 1, 3)
                // 문 아래: 복도 불빛
                r(0xFF24160C, 0, 52, 80, 2); r(0xFFE2BE6A, 0, 54, 80, 2); r(FLOOR, 0, 56, 80, 4); r(0x44E2BE6A, 0, 56, 80, 2)
                if (changed) {
                    // 누군가 문 앞에 서 있다. 불빛이 두 군데 끊긴다.
                    r(0xFF1A1208, 22, 54, 10, 2); r(0xFF1A1208, 37, 54, 10, 2)
                    r(FLOOR, 22, 56, 10, 2); r(FLOOR, 37, 56, 10, 2)
                }
            }

            kr.paranos.stolenlife.data.RoomSpot.BED -> {
                r(WALL, 0, 0, 80, 14); for (x in 0 until 80 step 8) r(WALL_STRIPE, x, 0, 4, 14)
                r(0xFF3E2C1E, 0, 2, 6, 54); r(0xFF5B4636, 0, 2, 6, 1)
                r(0xFFC9C1B2, 4, 16, 76, 32)
                // 스프링이 꺼져서 가운데가 주저앉았다.
                r(0xFFB8B0A1, 24, 24, 32, 5); r(0xFFA8A092, 30, 29, 20, 3); r(0xFF9A9284, 36, 32, 9, 2)
                for (y in 20 until 46 step 8) for (x in 12 until 52 step 10) r(0xFF8E8678, x, y, 1, 1)
                r(0xFF6A6A6A, 41, 29, 1, 3)
                // 눌린 베개
                r(0xFFE4DDD0, 6, 10, 26, 15); r(0xFFD2CBBE, 13, 15, 12, 6); r(0xFFB5AD9E, 6, 25, 26, 1)
                // 발치에 접어 둔 담요
                r(0xFF8E97A6, 56, 18, 24, 30); r(0xFF7A8392, 56, 18, 24, 3); r(0xFF6A7382, 63, 21, 1, 27); r(0xFF6A7382, 71, 21, 1, 27)
                r(0xFF5B4636, 0, 48, 80, 8); r(FLOOR, 0, 56, 80, 4)
            }

            kr.paranos.stolenlife.data.RoomSpot.COFFEE -> {
                r(WOOD, 0, 0, 80, 60); listOf(9, 23, 38, 51).forEach { y -> r(0xFF4E321D, 0, y, 80, 1) }
                r(0x55000000, 30, 44, 22, 3)
                r(0xFFEEEEEE, 26, 14, 24, 30); r(0xFFCFCFCF, 46, 14, 4, 30); r(0xFFFFFFFF, 26, 14, 24, 2)
                if (changed) {
                    r(0xFFD8D2C6, 28, 16, 20, 5); r(0xFF6B4A2A, 28, 20, 20, 1)
                } else {
                    r(0xFF6B4A2A, 28, 16, 20, 5); r(0xFF8A6240, 30, 17, 6, 1)
                    r(0x66FFFFFF, 33, 6, 2, 6); r(0x44FFFFFF, 38, 2, 2, 8); r(0x55FFFFFF, 43, 7, 2, 5)
                }
                for (y in 16 until 44) {
                    val inset = (y - 14) / 9
                    r(WOOD, 26, y, inset, 1); r(WOOD, 50 - inset, y, inset, 1)
                }
                // 뜯은 스틱 봉지와 쏟은 설탕, 젓는 막대
                r(0xFFE0C23A, 54, 30, 20, 7); r(0xFFB98F2E, 54, 30, 4, 7); r(0xFF8C2D2D, 60, 32, 10, 1); r(0xFF8C2D2D, 60, 34, 6, 1)
                listOf(52 to 40, 55 to 42, 51 to 43, 57 to 39).forEach { (x, y) -> r(0xFFEFE8D8, x, y, 1, 1) }
                r(0xFFB8B1A2, 12, 28, 2, 24)
            }

            kr.paranos.stolenlife.data.RoomSpot.OTP -> {
                r(WOOD, 0, 0, 80, 60); listOf(9, 23, 38, 51).forEach { y -> r(0xFF4E321D, 0, y, 80, 1) }
                // 열쇠고리
                r(0xFF9A9A9A, 4, 26, 16, 2); r(0xFF9A9A9A, 4, 26, 2, 14); r(0xFF9A9A9A, 4, 38, 16, 2); r(0xFF9A9A9A, 18, 26, 2, 5)
                r(0x55000000, 20, 42, 46, 3)
                r(0xFF161616, 18, 16, 46, 26); r(0xFF2A2A2A, 18, 16, 46, 2)
                // 액정
                r(0xFF8FA78F, 22, 20, 28, 11)
                if (changed) {
                    "482019".forEachIndexed { i, ch -> digit(ch, 24 + i * 4 + (if (i >= 3) 1 else 0), 23, 0xFF1F2B1F) }
                } else {
                    for (i in 0 until 6) r(0xFF4E5E4E, 24 + i * 4 + (if (i >= 3) 1 else 0), 25, 3, 1)
                }
                r(0xFF4A4A4A, 22, 34, 16, 1); r(0xFF4A4A4A, 22, 37, 10, 1)
                // 버튼과 LED
                r(0xFF3A3A3A, 53, 20, 9, 9); r(0xFF5A5A5A, 54, 21, 7, 7)
                r(if (changed) 0xFFE0483C else 0xFF4A1C18, 56, 34, 3, 3)
                if (changed) r(0x55E0483C, 54, 32, 7, 7)
            }
        }
        glow(40f, 26f, 66f, 0x1CFFDC96, 0x58000000)
        grain(203 + spot.ordinal * 31 + (if (changed) 7 else 0), 12)
    }
}
