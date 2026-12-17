package de.wetterpro.android.ui.fx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Regentropfen auf einer Scheibe. Rechnet in dp und zeichnet eine „Tropfenkarte“ (Neigung, Dicke, Form),
 * aus der Shader bzw. [GlassShade] die Lichtbrechung bestimmen.
 *
 * [calm] 0 = Tropfen überall, 1 = nur noch an den Rändern, dazu selten ein Tropfen, der durchläuft.
 */
class RainSim(val w: Float, val h: Float, seed: Int = 1) {
    companion object { const val RES = 1.35f; private const val SP = 96; private const val VARIANTS = 6; private const val MAX = 300; private const val ROLL = 7f }
    private class Drop(var x: Float, var y: Float, var r: Float, val kind: Int, val flip: Boolean) { var v = 0f; var vx = 0f; var hold = 0f; var trail = 0f; var sx = 1f; var sy = 1f; var dead = false; var age = 0f; var sway = 0f }

    val mw = (w * RES).toInt().coerceAtLeast(8); val mh = (h * RES).toInt().coerceAtLeast(8)
    private val rnd = Random(seed); private val drops = ArrayList<Drop>(MAX); private val fresh = ArrayList<Drop>()
    private val fine = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888); private val fineC = Canvas(fine)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG); private val wipe = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val mat = Matrix(); private var acc = 0f; private var accFine = 0f; private var dry = 0f; private var runIn = 1.5f
    val count get() = drops.size
    /** Wahr, wenn nichts mehr zu zeichnen ist. */
    var empty = true; private set
    private var fineLife = 0f

    /** Tropfenformen: 0 = laufender Tropfen (birnenförmig), sonst leicht unregelmäßige Linsen. */
    private val sprites: List<Bitmap> = List(VARIANTS) { k -> val rr = Random(40 + k); val a = FloatArray(4) { rr.nextFloat() * 6.28f }; val px = IntArray(SP * SP)
        for (y in 0 until SP) for (x in 0 until SP) { var u = (x + .5f) / SP * 2 - 1; val v = (y + .5f) / SP * 2 - 1
            if (k == 0) u /= (.80f + .22f * (v + 1) / 2 * 1f).coerceIn(.55f, 1.05f)
            val an = atan2(v, u); val wob = if (k == 0) 1f else 1f + .07f * sin(2 * an + a[0]) + .05f * sin(3 * an + a[1]) + .028f * sin(5 * an + a[2])
            val d = sqrt(u * u + v * v) / (.74f * wob); if (d > 1.35f) continue
            val al = (1f - smooth(.55f, 1.35f, d)); val inv = 1f / max(d, 1f); val nx = (u / (.74f * wob) * inv).coerceIn(-1f, 1f); val ny = (v / (.74f * wob) * inv).coerceIn(-1f, 1f); val th = sqrt(max(0f, 1f - min(1f, d * d)))
            px[y * SP + x] = Color.argb((al * 255).toInt(), ((nx * .5f + .5f) * 255).toInt(), ((ny * .5f + .5f) * 255).toInt(), (th * 255).toInt()) }
        Bitmap.createBitmap(px, SP, SP, Bitmap.Config.ARGB_8888) }
    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun rim() = w * .085f
    private fun atEdge(x: Float) = x < rim() || x > w - rim()
    private fun spawnX(calm: Float): Float { if (rnd.nextFloat() >= calm) return rnd.nextFloat() * w; val e = rnd.nextFloat().pow(1.7f) * rim(); return if (rnd.nextBoolean()) e else w - e }

    /** @param amount Stärke 0..1 @param lean seitlicher Wind (−1..1) @param scale Tropfengröße */
    fun step(dt: Float, amount: Float, calm: Float, lean: Float = 0f, scale: Float = 1f) {
        val area = w * h / (411f * 900f)
        if (amount > 0f) {
            acc += dt * area * (6f + 26f * amount) * (1f - .72f * calm)
            while (acc >= 1f) { acc -= 1f; if (drops.size < MAX) { val r = (1.9f + 7.6f * rnd.nextFloat().pow(3.4f - 1.3f * amount)) * scale * (1f - .38f * calm); drops += Drop(spawnX(calm), rnd.nextFloat() * (h + 10f) - 10f, r, 1 + rnd.nextInt(VARIANTS - 1), rnd.nextBoolean()) } }
            accFine += dt * area * (60f + 260f * amount) * (1f - .80f * calm)
            while (accFine >= 1f) { accFine -= 1f; stamp(fineC, spawnX(calm), rnd.nextFloat() * h, (.55f + 1.35f * rnd.nextFloat().pow(2)) * scale, 1 + rnd.nextInt(VARIANTS - 1), 1f, 1f, 0f); fineLife = 14f }
            // Ab und zu läuft ein großer Tropfen von oben durch – auch in der ruhigen Phase
            runIn -= dt; if (runIn <= 0f) { runIn = if (calm > .5f) 5f + rnd.nextFloat() * 6f - 3f * amount else .18f + rnd.nextFloat() * (1.1f - .75f * amount); if (drops.size < MAX) drops += Drop(if (calm > .5f && rnd.nextFloat() < .65f) spawnX(1f) else rnd.nextFloat() * w, -8f, (8.2f + 4.8f * rnd.nextFloat()) * scale * (1f - .15f * calm), 0, false) }
        }
        // Feine Tropfen verdunsten; in der Mitte schneller, sobald der Regen sich an den Rand zurückzieht
        dry += dt; if (dry >= .22f) { dry = 0f; fineLife -= .22f; wipe.shader = null; wipe.color = Color.argb(if (amount > 0f) 3 else 12, 0, 0, 0); fineC.drawRect(0f, 0f, mw.toFloat(), mh.toFloat(), wipe)
            if (calm > .05f) { wipe.color = Color.argb((26 * calm).toInt(), 0, 0, 0); fineC.drawRect(rim() * RES, 0f, (w - rim()) * RES, mh.toFloat(), wipe) } }
        for (d in drops) { if (d.dead) continue; d.age += dt
            val big = d.r > ROLL * scale
            if (!big || d.v < 1f) { val out = calm > .05f && !atEdge(d.x) && d.v < 1f; d.r -= dt * (if (amount <= 0f) 1.6f else if (out) 1.1f * calm + .05f else (.20f - .02f * d.r).coerceAtLeast(.03f)); if (d.r < .55f) { d.dead = true; continue } }
            // Ruck-Gleiten: Tropfen haften, sammeln Wasser und laufen dann los
            if (d.hold > 0f) { d.hold -= dt; d.v *= (1f - 6f * dt).coerceAtLeast(0f) }
            else if (big) { val target = (46f + (d.r / scale - ROLL) * 52f) * (.7f + .6f * rnd.nextFloat()); d.v += (target - d.v) * min(1f, dt * 4.5f); if (rnd.nextFloat() < dt * .75f) d.hold = .08f + rnd.nextFloat() * .55f; d.sway += (rnd.nextFloat() - .5f) * dt * 26f; d.sway *= 1f - .9f * dt; d.vx += ((d.sway + lean * .32f) * d.v * .16f - d.vx) * min(1f, dt * 5f) }
            else d.v *= (1f - 5f * dt).coerceAtLeast(0f)
            if (d.v > 1.5f) { val dy = d.v * dt; d.y += dy; d.x += d.vx * dt; d.trail += dy
                wipeAt(d.x, d.y, d.r * .98f)
                if (d.trail > d.r * (.75f + 1.5f * rnd.nextFloat())) { d.trail = 0f; val tr = d.r * (.11f + .20f * rnd.nextFloat().pow(1.6f)); if (tr > .6f && drops.size + fresh.size < MAX) { fresh += Drop(d.x + (rnd.nextFloat() - .5f) * d.r * .5f, d.y - d.r * 1.3f, tr, 1 + rnd.nextInt(VARIANTS - 1), rnd.nextBoolean()).apply { sy = 1.25f; hold = .4f }; d.r -= tr * tr * tr / (d.r * d.r) * .9f + .02f } }
                if (d.y > h + d.r * 2 || d.x < -12f || d.x > w + 12f) { d.dead = true; continue } }
            val st = min(.60f, d.v / 330f); d.sy += (1f + st - d.sy) * min(1f, dt * 7f); d.sx += (1f - st * .28f - d.sx) * min(1f, dt * 7f)
        }
        // Verschmelzen: laufende Tropfen nehmen andere auf
        for (a in drops) { if (a.dead || a.v < 1.5f && a.age > .5f) continue
            for (b in drops) { if (b === a || b.dead || b.r > a.r) continue; val dx = b.x - a.x; val dy = b.y - a.y; val rr = (a.r + b.r) * .72f; if (abs(dx) < rr && abs(dy) < rr * 1.15f && dx * dx + dy * dy < rr * rr && !(b.age < .25f && b.hold > 0f)) { val v3 = a.r * a.r * a.r + b.r * b.r * b.r; a.r = min(Math.cbrt(v3.toDouble()).toFloat(), 14f * scale); a.x += dx * .18f; b.dead = true; a.hold = 0f; a.v = max(a.v, 12f) } } }
        drops.removeAll { it.dead }; drops += fresh; fresh.clear()
        empty = drops.isEmpty() && fineLife <= 0f
    }

    private fun stamp(c: Canvas, x: Float, y: Float, r: Float, kind: Int, sx: Float, sy: Float, rot: Float, flip: Boolean = false) { val s = r * RES * 2.7f / SP; mat.setTranslate(-SP / 2f, -SP / 2f); mat.postScale(if (flip) -s * sx else s * sx, s * sy); if (rot != 0f) mat.postRotate(rot); mat.postTranslate(x * RES, y * RES); c.drawBitmap(sprites[kind], mat, paint) }
    private fun wipeAt(x: Float, y: Float, r: Float) { wipe.color = Color.BLACK; wipe.shader = null; fineC.drawCircle(x * RES, y * RES, r * RES, wipe) }

    fun draw(out: Bitmap) { out.eraseColor(0); val c = Canvas(out); c.drawBitmap(fine, 0f, 0f, null)
        for (d in drops) { val grow = if (d.age < .12f && d.hold <= 0f) .55f + .45f * d.age / .12f else 1f; stamp(c, d.x, d.y, d.r * grow, if (d.v > 14f) 0 else d.kind, d.sx, d.sy, if (d.v > 14f) (-atan2(d.vx, d.v) * 180f / PI.toFloat()).coerceIn(-28f, 28f) else 0f) } }
}

/** Lichtbrechung auf dem Hauptprozessor für Android 10 bis 12: Die Tropfen spiegeln das Landschaftsbild. */
class GlassShade(private val mw: Int, private val mh: Int) {
    private val m = IntArray(mw * mh); private val o = IntArray(mw * mh)
    fun shade(map: Bitmap, scene: IntArray, sw: Int, sh: Int, out: Bitmap) { map.getPixels(m, 0, mw, 0, 0, mw, mh)
        for (y in 0 until mh) { val row = y * mw; val shift = row - 3 * mw
            for (x in 0 until mw) { val v = m[row + x]; val a = v ushr 24; val sa = if (shift >= 0) m[shift + x] ushr 24 else 0
                if (a < 92) { o[row + x] = if (sa > 80) ((min(255, (sa - 80) * 2) * 70 / 255) shl 24) else 0; continue }
                val e = ((a - 92) / 46f).coerceAtMost(1f); val nx = ((v shr 16) and 255) / 127.5f - 1f; val ny = ((v shr 8) and 255) / 127.5f - 1f; val d = (v and 255) / 255f; val r2 = nx * nx + ny * ny
                val sx = ((x.toFloat() / mw - nx * (.10f + .24f * d)) * sw).toInt().coerceIn(0, sw - 1); val sy = ((y.toFloat() / mh * .75f + .12f - ny * (.10f + .30f * d)) * sh).toInt().coerceIn(0, sh - 1); val c = scene[sy * sw + sx]
                val lum = (1.02f + .38f * ny) * (1f - .45f * ((r2 - .38f) / .62f).coerceIn(0f, 1f) * (if (ny < .2f) 1f else .3f)); val add = 14f + 46f * ny.coerceIn(0f, 1f) * (1.1f - r2).coerceIn(0f, 1f)
                val hx = nx + .36f; val hy = ny + .46f; val hl = 215f * (1f - (hx * hx + hy * hy) * 11f).coerceAtLeast(0f).let { it * it } * ((d - .1f) * 2.8f).coerceIn(0f, 1f)
                val rr = (((c shr 16) and 255) * lum + add * .70f + hl).toInt().coerceIn(0, 255); val gg = (((c shr 8) and 255) * lum + add * .85f + hl).toInt().coerceIn(0, 255); val bb = ((c and 255) * lum + add + hl).toInt().coerceIn(0, 255)
                o[row + x] = ((e * 238).toInt() shl 24) or (rr shl 16) or (gg shl 8) or bb } }
        out.setPixels(o, 0, mw, 0, 0, mw, mh) }
}
