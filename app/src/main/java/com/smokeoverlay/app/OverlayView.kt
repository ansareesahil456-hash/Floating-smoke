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
private var deepPuff: Bitmap? = null
private var midPuff: Bitmap? = null
private var crestPuff: Bitmap? = null
private var cacheDirty = true
private class Puff(
var x: Float,
var yNorm: Float,
var scale: Float,
var speed: Float,
var alpha: Float,
var layer: Int, // 0 = deep shadow wall, 1 = mid body, 2 = bright 3D crest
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
private fun shadeColor(color: Int, mult: Float): Int {
return Color.rgb(
(Color.red(color) * mult).toInt().coerceIn(0, 255),
(Color.green(color) * mult).toInt().coerceIn(0, 255),
(Color.blue(color) * mult).toInt().coerceIn(0, 255)
)
}
private fun buildPuffBitmaps() {
val base = try { Color.parseColor(colorHex) } catch (_: Exception) { Color.parseColor("#a8d4ff") }
val tint = colorDensity / 100f
val crestCol = mixWithWhite(base, tint * 0.22f)
val midCol = mixWithWhite(base, tint * 0.88f)
val darkCol = shadeColor(midCol, 0.42f)
val deepCol = shadeColor(midCol, 0.34f)
deepPuff?.recycle()
midPuff?.recycle()
crestPuff?.recycle()
// Tight, opaque, sculpted 3D smoke-bomb cloud lobes (not wispy blurry circles!)
deepPuff = makeSculptedCloud(darkCol, deepCol, 0.96f, false)
midPuff = makeSculptedCloud(midCol, darkCol, 0.95f, true)
crestPuff = makeSculptedCloud(crestCol, midCol, 0.92f, true)
cacheDirty = false
}
private fun makeSculptedCloud(topColor: Int, bottomColor: Int, coreAlpha: Float, addHighlight: Boolean): Bitmap {
val size = 240
val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
val c = Canvas(bmp)
val p = Paint(Paint.ANTI_ALIAS_FLAG)
// Base underside shadow cluster (gives heavy 3D self-shadowing)
val shadows = arrayOf(
floatArrayOf(0.50f, 0.60f, 0.38f, 0.92f),
floatArrayOf(0.28f, 0.64f, 0.29f, 0.88f),
floatArrayOf(0.72f, 0.64f, 0.29f, 0.88f)
)
for (l in shadows) {
val lx = l[0] * size
val ly = l[1] * size
val lr = l[2] * size
val a1 = (coreAlpha * l[3] * 255).toInt().coerceIn(0, 255)
val c1 = Color.argb(a1, Color.red(bottomColor), Color.green(bottomColor), Color.blue(bottomColor))
val c2 = Color.argb((a1 * 0.78f).toInt(), Color.red(bottomColor), Color.green(bottomColor), Color.blue(bottomColor))
val c3 = Color.argb(0, Color.red(bottomColor), Color.green(bottomColor), Color.blue(bottomColor))
p.shader = RadialGradient(lx, ly, lr, intArrayOf(c1, c2, c3), floatArrayOf(0f, 0.68f, 1f), Shader.TileMode.CLAMP)
c.drawCircle(lx, ly, lr, p)
}
// Dense billowing upper lobes
val body = arrayOf(
floatArrayOf(0.50f, 0.44f, 0.36f, 1.0f),
floatArrayOf(0.29f, 0.49f, 0.28f, 0.95f),
floatArrayOf(0.71f, 0.49f, 0.28f, 0.95f),
floatArrayOf(0.40f, 0.31f, 0.24f, 0.92f),
floatArrayOf(0.61f, 0.33f, 0.23f, 0.90f)
)
for (l in body) {
val lx = l[0] * size
val ly = l[1] * size
val lr = l[2] * size
val a1 = (coreAlpha * l[3] * 255).toInt().coerceIn(0, 255)
val c1 = Color.argb(a1, Color.red(topColor), Color.green(topColor), Color.blue(topColor))
val c2 = Color.argb((a1 * 0.80f).toInt(), Color.red(topColor), Color.green(topColor), Color.blue(topColor))
val c3 = Color.argb(0, Color.red(topColor), Color.green(topColor), Color.blue(topColor))
p.shader = RadialGradient(lx, ly, lr, intArrayOf(c1, c2, c3), floatArrayOf(0f, 0.68f, 1f), Shader.TileMode.CLAMP)
c.drawCircle(lx, ly, lr, p)
}
// Crisp sunlit top crest highlight for volumetric 3D pop
if (addHighlight) {
val hl = mixWithWhite(topColor, 0.16f)
val crests = arrayOf(
floatArrayOf(0.44f, 0.29f, 0.20f, 0.78f),
floatArrayOf(0.58f, 0.33f, 0.18f, 0.65f),
floatArrayOf(0.32f, 0.43f, 0.17f, 0.60f)
)
for (l in crests) {
val lx = l[0] * size
val ly = l[1] * size
val lr = l[2] * size
val a1 = (coreAlpha * l[3] * 255).toInt().coerceIn(0, 255)
val c1 = Color.argb(a1, Color.red(hl), Color.green(hl), Color.blue(hl))
val c2 = Color.argb((a1 * 0.55f).toInt(), Color.red(hl), Color.green(hl), Color.blue(hl))
val c3 = Color.argb(0, Color.red(hl), Color.green(hl), Color.blue(hl))
p.shader = RadialGradient(lx, ly, lr, intArrayOf(c1, c2, c3), floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP)
c.drawCircle(lx, ly, lr, p)
}
}
return bmp
}
private fun seedPuffs(w: Int) {
puffs.clear()
val total = 42
val wf = max(w, 720).toFloat()
for (i in 0 until total) {
val layer = i % 3 // Evenly split: 14 deep, 14 mid, 14 bright crest
val yNorm = when (layer) {
0 -> 0.58f + Random.nextFloat() * 0.40f // solid bottom shadow wall
1 -> 0.32f + Random.nextFloat() * 0.48f // thick mid rolling body
else -> 0.14f + Random.nextFloat() * 0.44f // bright billowing top crests
}
val speed = when (layer) {
0 -> 42f + Random.nextFloat() * 24f
1 -> 62f + Random.nextFloat() * 32f
else -> 78f + Random.nextFloat() * 42f
}
puffs.add(
Puff(
x = (i.toFloat() / total) * (wf + 580f) - 290f,
yNorm = yNorm,
scale = if (layer == 0) 1.25f + Random.nextFloat() * 0.55f else 0.96f + Random.nextFloat() * 0.62f,
speed = speed,
alpha = if (layer == 0) 0.98f else 0.94f,
layer = layer,
bobPhase = Random.nextFloat() * 6.28f
)
)
}
puffs.sortBy { it.layer }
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
alpha = (210 + Random.nextInt(45)).coerceIn(0, 255)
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
if (p.x > w + 310f) p.x = -310f - Random.nextFloat() * 50f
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
if (cacheDirty || deepPuff == null || midPuff == null || crestPuff == null) buildPuffBitmaps()
val d = smokeDensity / 100f
if (d > 0.01f) {
// Boost density curve so smoke feels thick & opaque like a real smoke-bomb wall
val opacity = min(1f, 0.30f + d * 0.78f)
val bandH = h * (smokeHeight / 100f)
val topY = h - bandH
val base = try { Color.parseColor(colorHex) } catch (_: Exception) { Color.parseColor("#a8d4ff") }
val tinted = mixWithWhite(base, (colorDensity / 100f) * 0.85f)
val deepFloor = shadeColor(tinted, 0.72f)
// Near-opaque solid smoke base floor so background NEVER leaks through the bottom
val floorA = (opacity * 250).toInt().coerceIn(0, 255)
val midA = (opacity * 225).toInt().coerceIn(0, 255)
val upperA = (opacity * 120).toInt().coerceIn(0, 255)
mistPaint.shader = LinearGradient(
0f, h, 0f, topY,
intArrayOf(
Color.argb(floorA, Color.red(deepFloor), Color.green(deepFloor), Color.blue(deepFloor)),
Color.argb(midA, Color.red(tinted), Color.green(tinted), Color.blue(tinted)),
Color.argb(upperA, Color.red(tinted), Color.green(tinted), Color.blue(tinted)),
Color.argb(0, Color.red(tinted), Color.green(tinted), Color.blue(tinted))
),
floatArrayOf(0f, 0.44f, 0.76f, 1f),
Shader.TileMode.CLAMP
)
canvas.drawRect(0f, topY, w, h, mistPaint)
val dp = deepPuff
val mp = midPuff
val cp = crestPuff
if (dp != null && mp != null && cp != null) {
val baseSize = max(w * 0.56f, bandH * 0.72f)
for (p in puffs) {
val bmp = when (p.layer) {
0 -> dp
1 -> mp
else -> cp
}
val size = baseSize * p.scale
val half = size * 0.5f
val cy = topY + p.yNorm * bandH + sin(p.bobPhase) * (bandH * 0.032f)
smokePaint.alpha = (p.alpha * opacity * 255).toInt().coerceIn(0, 255)
drawRect.set(p.x - half * 1.18f, cy - half * 0.88f, p.x + half * 1.18f, cy + half * 0.88f)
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
deepPuff?.recycle()
midPuff?.recycle()
crestPuff?.recycle()
deepPuff = null
midPuff = null
crestPuff = null
super.onDetachedFromWindow()
}
}
