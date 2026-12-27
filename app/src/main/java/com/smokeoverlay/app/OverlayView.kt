package com.smokeoverlay.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class OverlayView(context: Context) : View(context) {

    var smokeDensity: Int = 82
        set(value) {
            field = value.coerceIn(0, 100)
            invalidateCache()
        }

    var smokeHeight: Int = 52
        set(value) {
            field = value.coerceIn(10, 100)
        }

    var colorHex: String = "#a8d4ff"
        set(value) {
            field = value
            invalidateCache()
        }

    var colorDensity: Int = 58
        set(value) {
            field = value.coerceIn(0, 100)
            invalidateCache()
        }

    var confettiEnabled: Boolean = true

    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var lastFrameMs = 0L

    private val smokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val confettiPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lightPuff: Bitmap? = null
    private var shadePuff: Bitmap? = null
    private var cacheDirty = true

    private class Puff(
        var x: Float,
        var yNorm: Float,
        var scale: Float,
        var speed: Float,
        var alpha: Float,
        var isShade: Boolean,
        var bobPhase: Float
    )

    private class ConfettiPiece(
        var x: Float,
        var y: Float,
        var w: Float,
        var h: Float,
        var color: Int,
        var vy: Float,
        var swayAmp: Float,
        var swaySpeed: Float,
        var swayPhase: Float,
        var rot: Float,
        var rotSpeed: Float,
        var flipPhase: Float,
        var flipSpeed: Float,
        var alpha: Int
    )

    private val puffs = mutableListOf<Puff>()
    private val confetti = mutableListOf<ConfettiPiece>()
    private val palette = intArrayOf(
        Color.parseColor("#ffd166"),
        Color.parseColor("#ff5c8a"),
        Color.parseColor("#38e8ff"),
        Color.parseColor("#4aff9d"),
        Color.parseColor("#b47cff"),
        Color.parseColor("#ff9f43"),
        Color.parseColor("#ff78d4"),
        Color.parseColor("#ffffff")
    )

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            val dt = if (lastFrameMs == 0L) 0.033f else min((now - lastFrameMs) / 1000f, 0.08f)
            lastFrameMs = now
            update(dt)
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    private fun invalidateCache() { cacheDirty = true }

    private fun mixWithWhite(color: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (255 + (Color.red(color) - 255) * k).toInt()
        val g = (255 + (Color.green(color) - 255) * k).toInt()
        val b = (255 + (Color.blue(color) - 255) * k).toInt()
        return Color.rgb(r, g, b)
    }

    private fun buildPuffBitmaps() {
        val base = try { Color.parseColor(colorHex) } catch (_: Exception) { Color.parseColor("#a8d4ff") }
        val tint = colorDensity / 100f
        val highlight = mixWithWhite(base, tint * 0.35f)
        val mid = mixWithWhite(base, tint * 0.85f)
        val shadow = Color.rgb(
            (Color.red(mid) * 0.48f).toInt(),
            (Color.green(mid) * 0.50f).toInt(),
            (Color.blue(mid) * 0.54f).toInt()
        )
        lightPuff?.recycle()
        shadePuff?.recycle()
        lightPuff = makeCloudBitmap(highlight, mid, 0.78f)
        shadePuff = makeCloudBitmap(mid, shadow, 0.65f)
        cacheDirty = false
    }

    private fun makeCloudBitmap(inner: Int, outer: Int, coreAlpha: Float): Bitmap {
        val size = 220
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val lobes = arrayOf(
            floatArrayOf(0.50f, 0.48f, 0.40f, 0.92f),
            floatArrayOf(0.29f, 0.54f, 0.30f, 0.80f),
            floatArrayOf(0.71f, 0.54f, 0.30f, 0.80f),
            floatArrayOf(0.41f, 0.34f, 0.26f, 0.74f),
            floatArrayOf(0.60f, 0.36f, 0.25f, 0.70f)
        )
        for (l in lobes) {
            val lx = l[0] * size
            val ly = l[1] * size
            val lr = l[2] * size
            val a1 = (coreAlpha * l[3] * 255).toInt().coerceIn(0, 255)
            val a2 = (a1 * 0.52f).toInt()
            val c1 = Color.argb(a1, Color.red(inner), Color.green(inner), Color.blue(inner))
            val c2 = Color.argb(a2, Color.red(outer), Color.green(outer), Color.blue(outer))
            val c3 = Color.argb(0, Color.red(outer), Color.green(outer), Color.blue(outer))
            p.shader = RadialGradient(lx, ly, lr, intArrayOf(c1, c2, c3), floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(lx, ly, lr, p)
        }
        return bmp
    }

    private fun seedPuffs(w: Int) {
        puffs.clear()
        val count = 26
        val wf = max(w, 720).toFloat()
        for (i in 0 until count) {
            val lane = (i % 3) / 2f
            puffs.add(
                Puff(
                    x = (i.toFloat() / count) * (wf + 520f) - 260f,
                    yNorm = 0.22f + lane * 0.62f + Random.nextFloat() * 0.14f,
                    scale = 1.05f + Random.nextFloat() * 0.85f,
                    speed = 55f + Random.nextFloat() * 58f,
                    alpha = 0.68f + Random.nextFloat() * 0.30f,
                    isShade = (i % 3 == 0),
                    bobPhase = Random.nextFloat() * 6.28f
                )
            )
        }
    }

    private fun makeConfetti(w: Int, h: Int, randomY: Boolean): ConfettiPiece {
        val density = resources.displayMetrics.density
        val isRibbon = Random.nextFloat() < 0.36f
        val pw = (if (isRibbon) 2.8f + Random.nextFloat() * 1.8f else 4.2f + Random.nextFloat() * 3.2f) * density
        val ph = (if (isRibbon) 9.5f + Random.nextFloat() * 5.8f else 3.0f + Random.nextFloat() * 2.5f) * density
        return ConfettiPiece(
            x = Random.nextFloat() * max(w, 1),
            y = if (randomY) Random.nextFloat() * max(h, 1) else -ph * 2f - Random.nextFloat() * 80f,
            w = pw,
            h = ph,
            color = palette[Random.nextInt(palette.size)],
            vy = (if (isRibbon) 140f + Random.nextFloat() * 110f else 110f + Random.nextFloat() * 95f) * (density / 2.5f),
            swayAmp = (8f + Random.nextFloat() * 14f) * density,
            swaySpeed = 1.5f + Random.nextFloat() * 2.2f,
            swayPhase = Random.nextFloat() * 6.28f,
            rot = Random.nextFloat() * 360f,
            rotSpeed = (Random.nextFloat() - 0.5f) * 200f,
            flipPhase = Random.nextFloat() * 6.28f,
            flipSpeed = 2.8f + Random.nextFloat() * 3.8f,
            alpha = (200 + Random.nextInt(55)).coerceIn(0, 255)
        )
    }

    private fun seedConfetti(w: Int, h: Int) {
        confetti.clear()
        for (i in 0 until 55) confetti.add(makeConfetti(w, h, true))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            seedPuffs(w)
            seedConfetti(w, h)
        }
    }

    private fun update(dt: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        for (p in puffs) {
            p.x += p.speed * dt
            p.bobPhase += dt * 1.15f
            if (p.x > w + 280f) p.x = -280f - Random.nextFloat() * 60f
        }
        if (confettiEnabled) {
            for (i in confetti.indices) {
                val c = confetti[i]
                c.y += c.vy * dt
                c.swayPhase += c.swaySpeed * dt
                c.rot += c.rotSpeed * dt
                c.flipPhase += c.flipSpeed * dt
                if (c.y > h + 40f) confetti[i] = makeConfetti(width, height, false)
            }
        }
    }

    private val drawRect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (cacheDirty || lightPuff == null || shadePuff == null) buildPuffBitmaps()

        val d = smokeDensity / 100f
        if (d > 0.01f) {
            val bandH = h * (smokeHeight / 100f)
            val topY = h - bandH
            val base = try { Color.parseColor(colorHex) } catch (_: Exception) { Color.parseColor("#a8d4ff") }
            val tinted = mixWithWhite(base, (colorDensity / 100f) * 0.78f)
            val floorA = (d * 185).toInt().coerceIn(0, 220)
            val midA = (d * 95).toInt().coerceIn(0, 140)
            mistPaint.shader = LinearGradient(
                0f, h, 0f, topY,
                intArrayOf(
                    Color.argb(floorA, Color.red(tinted), Color.green(tinted), Color.blue(tinted)),
                    Color.argb(midA, Color.red(tinted), Color.green(tinted), Color.blue(tinted)),
                    Color.argb(0, Color.red(tinted), Color.green(tinted), Color.blue(tinted))
                ),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, topY, w, h, mistPaint)

            val lp = lightPuff
            val sp = shadePuff
            if (lp != null && sp != null) {
                val baseSize = max(w * 0.48f, bandH * 0.62f)
                for (p in puffs) {
                    val bmp = if (p.isShade) sp else lp
                    val size = baseSize * p.scale
                    val half = size * 0.5f
                    val cy = topY + p.yNorm * bandH + sin(p.bobPhase) * (bandH * 0.045f)
                    smokePaint.alpha = (p.alpha * d * 245).toInt().coerceIn(0, 255)
                    drawRect.set(p.x - half * 1.15f, cy - half * 0.85f, p.x + half * 1.15f, cy + half * 0.85f)
                    canvas.drawBitmap(bmp, null, drawRect, smokePaint)
                }
            }
        }

        if (confettiEnabled) {
            for (c in confetti) {
                val drawX = c.x + sin(c.swayPhase) * c.swayAmp
                val flip = 0.25f + 0.75f * abs(cos(c.flipPhase))
                confettiPaint.color = c.color
                confettiPaint.alpha = c.alpha
                canvas.save()
                canvas.translate(drawX, c.y)
                canvas.rotate(c.rot)
                canvas.scale(1f, flip)
                canvas.drawRect(-c.w * 0.5f, -c.h * 0.5f, c.w * 0.5f, c.h * 0.5f, confettiPaint)
                canvas.restore()
            }
        }
    }

    fun startAnimation() {
        if (running) return
        running = true
        lastFrameMs = 0L
        handler.post(frameRunnable)
    }

    fun stopAnimation() {
        running = false
        handler.removeCallbacks(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        lightPuff?.recycle()
        shadePuff?.recycle()
        lightPuff = null
        shadePuff = null
        super.onDetachedFromWindow()
    }
}
