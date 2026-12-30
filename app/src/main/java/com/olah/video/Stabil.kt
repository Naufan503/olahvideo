package com.olah.video
import android.graphics.Matrix
import kotlin.math.*

/** urutan: X, Y, rotasi, skala. mode: 0 crop, 1 tanpa crop, 2 utuh */
class Settings(val on: BooleanArray, val smooth: IntArray, val mode: Int)

fun stabilize(a: Analysis, s: Settings): Array<Matrix> {
    val n = a.path.size
    val c = Array(n) { FloatArray(4) }
    for (k in 0..3) if (s.on[k]) {
        val rad = max(1, s.smooth[k])
        for (f in 0 until n) {
            var sum = 0.0; var tot = 0.0
            for (i in -rad..rad) {
                val g = exp(-4.5 * i * i / (rad * rad))
                sum += a.path[(f + i).coerceIn(0, n - 1)][k] * g; tot += g
            }
            c[f][k] = (sum / tot).toFloat() - a.path[f][k]
        }
    }
    val asp = a.w.toFloat() / a.h
    fun base(v: FloatArray) = Matrix().apply {
        postScale(asp * exp(v[3]), exp(v[3]))
        postRotate(-Math.toDegrees(v[2].toDouble()).toFloat())
        postScale(1 / asp, 1f)
        postTranslate(v[0] * 2 / 320f, -v[1] * 2 / (320f / asp))
    }
    val m = Array(n) { base(c[it]) }
    val box = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f)
    var zoom = 1f
    if (s.mode == 0) for (x in m) { // tiap sudut layar harus berada di dalam gambar
        var lo = 1f; var hi = 2f
        repeat(12) {
            val z = (lo + hi) / 2
            val inv = Matrix(); Matrix(x).apply { postScale(z, z) }.invert(inv)
            val p = box.clone(); inv.mapPoints(p)
            if (p.all { abs(it) <= 1.001f }) hi = z else lo = z
        }
        zoom = max(zoom, hi)
    }
    if (s.mode == 2) for (x in m) { // tiap sudut gambar harus berada di dalam layar
        val p = box.clone(); x.mapPoints(p)
        zoom = min(zoom, 1 / p.maxOf { abs(it) })
    }
    m.forEach { it.postScale(zoom, zoom) }
    return m
}
