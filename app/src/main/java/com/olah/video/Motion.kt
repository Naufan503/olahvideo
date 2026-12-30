package com.olah.video
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.*

class Analysis(val path: Array<FloatArray>, val w: Int, val h: Int, val fps: Double)

private const val W = 320

private fun gray(b: Bitmap, h: Int): IntArray {
    val s = Bitmap.createScaledBitmap(b, W, h, true)
    val p = IntArray(W * h); s.getPixels(p, 0, W, 0, 0, W, h)
    for (i in p.indices) { val c = p[i]; p[i] = ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10 }
    return p
}

/** return: dx, dy, rotasi (rad), log skala */
private fun motion(a: IntArray, b: IntArray, h: Int): FloatArray {
    val pts = ArrayList<FloatArray>()
    for (j in 1..4) for (i in 1..6) {
        val x = W * i / 7; val y = h * j / 5
        fun sad(dx: Int, dy: Int): Int {
            var e = 0
            for (v in -8 until 8 step 2) for (u in -8 until 8 step 2)
                e += abs(a[(y + v) * W + x + u] - b[(y + v + dy).coerceIn(0, h - 1) * W + (x + u + dx).coerceIn(0, W - 1)])
            return e
        }
        var lo = 255; var hi = 0
        for (v in -8 until 8) for (u in -8 until 8) { val g = a[(y + v) * W + x + u]; lo = min(lo, g); hi = max(hi, g) }
        if (hi - lo < 25) continue
        var bx = 0; var by = 0; var be = sad(0, 0)
        fun test(dx: Int, dy: Int) { val e = sad(dx, dy); if (e < be) { be = e; bx = dx; by = dy } }
        for (dy in -20..20 step 2) for (dx in -20..20 step 2) test(dx, dy)
        val cx = bx; val cy = by
        for (dy in cy - 1..cy + 1) for (dx in cx - 1..cx + 1) test(dx, dy)
        fun sub(l: Int, r: Int): Float { val q = l - 2 * be + r; return if (q > 0) (0.5f * (l - r) / q).coerceIn(-.5f, .5f) else 0f }
        pts.add(floatArrayOf(x - W / 2f, y - h / 2f, bx + sub(sad(bx - 1, by), sad(bx + 1, by)), by + sub(sad(bx, by - 1), sad(bx, by + 1))))
    }
    var use: List<FloatArray> = pts
    var t = floatArrayOf(0f, 0f, 0f, 0f)
    repeat(3) {
        if (use.size < 3) return t
        val m = FloatArray(4) { k -> use.map { it[k] }.average().toFloat() }
        var s = 0f; var r = 0f; var d = 0f
        for (p in use) {
            val x = p[0] - m[0]; val y = p[1] - m[1]; val u = p[2] - m[2]; val v = p[3] - m[3]
            s += x * u + y * v; r += x * v - y * u; d += x * x + y * y
        }
        if (d == 0f) return t
        s /= d; r /= d
        t = floatArrayOf(m[2] - s * m[0] + r * m[1], m[3] - r * m[0] - s * m[1], atan2(r, 1 + s), ln(hypot(1 + s, r)))
        val err = use.map { p -> hypot(p[2] - (t[0] + s * p[0] - r * p[1]), p[3] - (t[1] + r * p[0] + s * p[1])) }
        val med = err.sorted()[err.size / 2]
        use = use.filterIndexed { i, _ -> err[i] <= med * 2 + .5f }
    }
    return t
}

fun analyze(ctx: Context, uri: Uri, progress: (Int, Int) -> Unit): Analysis {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(ctx, uri)
        fun meta(k: Int) = r.extractMetadata(k)!!.toLong()
        val n = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT).toInt()
        val fps = n * 1000.0 / meta(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val path = Array(n) { FloatArray(4) }
        var prev: IntArray? = null; var w = 0; var h = 0; var gh = 0; var i = 0
        while (i < n) {
            val frames = r.getFramesAtIndex(i, min(8, n - i))
            for (f in frames) {
                if (prev == null) { w = f.width; h = f.height; gh = W * h / w }
                val g = gray(f, gh)
                val m = prev?.let { motion(it, g, gh) } ?: FloatArray(4)
                if (i > 0) for (k in 0..3) path[i][k] = path[i - 1][k] + m[k]
                prev = g; f.recycle(); i++
            }
            progress(i, n)
        }
        return Analysis(path, w, h, fps)
    } finally { r.release() }
}
