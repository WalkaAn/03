package com.example.sidiksuara

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Jejak nada: f0 per bingkai (Hz, 0 = tidak bernada), center = posisi tengah bingkai (indeks sampel asli). */
class PitchTrack(
    val fs: Int,
    val hop: Int,          // sampel asli antar bingkai
    val center: IntArray,
    val f0: FloatArray,
    val aperiod: FloatArray
) {
    val frames: Int get() = f0.size

    fun voicedCount(): Int = f0.count { it > 0f }

    fun medianF0(): Float {
        val v = f0.filter { it > 0f }.sorted()
        return if (v.isEmpty()) 0f else v[v.size / 2]
    }

    /** f0 pada posisi sampel t (interpolasi antar bingkai bernada; 0 bila tidak ada). */
    fun f0At(t: Int): Float {
        if (frames == 0) return 0f
        val pos = (t - center[0]).toDouble() / hop
        val i = pos.toInt().coerceIn(0, frames - 1)
        val j = min(i + 1, frames - 1)
        val a = f0[i]
        val b = f0[j]
        if (a <= 0f && b <= 0f) return 0f
        if (a <= 0f) return b
        if (b <= 0f) return a
        val fr = (pos - i).coerceIn(0.0, 1.0).toFloat()
        return a + (b - a) * fr
    }
}

object Pitch {
    const val FMIN = 70f
    const val FMAX = 900f
    const val HOP_SEC = 0.005f

    /** Pelacak nada gaya YIN pada sinyal yang diturunkan laju sampelnya (sekitar 8 kHz). */
    fun track(x: FloatArray, fs: Int): PitchTrack {
        val dec = max(1, fs / 8000)
        val fsd = fs.toFloat() / dec
        val n = x.size / dec
        val y = FloatArray(n)
        for (i in 0 until n) {
            var s = 0f
            for (k in 0 until dec) s += x[i * dec + k]
            y[i] = s / dec
        }
        val minLag = max(2, (fsd / FMAX).toInt())
        val maxLag = (fsd / FMIN).toInt()
        val w = (fsd * 0.03f).toInt()
        val hopD = max(1, (fsd * HOP_SEC).toInt())
        val count = (n - w - maxLag - 2) / hopD + 1
        if (count <= 0) return PitchTrack(fs, hopD * dec, IntArray(0), FloatArray(0), FloatArray(0))
        val center = IntArray(count) { (it * hopD + w / 2) * dec }
        val f0 = FloatArray(count)
        val ap = FloatArray(count) { 1f }
        val d = FloatArray(maxLag + 2)
        val cm = FloatArray(maxLag + 2)
        for (f in 0 until count) {
            val s0 = f * hopD
            var energy = 0.0
            for (j in 0 until w) energy += y[s0 + j].toDouble() * y[s0 + j]
            if (sqrt(energy / w) < 0.002) continue
            for (tau in 1..maxLag + 1) {
                var s = 0.0
                for (j in 0 until w) {
                    val df = y[s0 + j] - y[s0 + j + tau]
                    s += df * df
                }
                d[tau] = s.toFloat()
            }
            var run = 0.0
            cm[0] = 1f
            for (tau in 1..maxLag + 1) {
                run += d[tau]
                cm[tau] = if (run > 0.0) (d[tau] * tau / run).toFloat() else 1f
            }
            var best = -1
            var tau = minLag
            while (tau <= maxLag) {
                if (cm[tau] < 0.15f) {
                    while (tau + 1 <= maxLag && cm[tau + 1] < cm[tau]) tau++
                    best = tau
                    break
                }
                tau++
            }
            if (best < 0) {
                var bm = 1f
                for (t in minLag..maxLag) if (cm[t] < bm) { bm = cm[t]; best = t }
                if (bm > 0.30f) best = -1
            }
            if (best < 0) continue
            var tf = best.toFloat()
            if (best in 2..maxLag) {
                val a = cm[best - 1]
                val b = cm[best]
                val c = cm[best + 1]
                val den = a - 2f * b + c
                if (abs(den) > 1e-9f) tf = best + 0.5f * (a - c) / den
            }
            f0[f] = fsd / tf
            ap[f] = cm[best]
        }
        // retirar bingkai bernada yang terisolasi (kurang dari 4 berturut-turut)
        var i = 0
        while (i < count) {
            if (f0[i] > 0f) {
                var j = i
                while (j < count && f0[j] > 0f) j++
                if (j - i < 4) for (k in i until j) f0[k] = 0f
                i = j
            } else i++
        }
        return PitchTrack(fs, hopD * dec, center, f0, ap)
    }

    /** Penanda nada per segmen bernada: daftar indeks sampel (urut), satu array per segmen. */
    fun marks(x: FloatArray, tr: PitchTrack): List<IntArray> {
        val fs = tr.fs
        val segs = ArrayList<IntArray>()
        var i = 0
        while (i < tr.frames) {
            if (tr.f0[i] <= 0f) { i++; continue }
            var j = i
            while (j < tr.frames && tr.f0[j] > 0f) j++
            val s0 = max(0, tr.center[i] - tr.hop / 2)
            val s1 = min(x.size - 1, tr.center[j - 1] + tr.hop / 2)
            val list = ArrayList<Int>()
            val t0 = fs / tr.f0At(s0).coerceAtLeast(FMIN)
            // polaritas: puncak terbesar pada periode pertama
            var pk = s0
            var pv = 0f
            val e0 = min(s1, s0 + t0.toInt() + 1)
            for (t in s0..e0) if (abs(x[t]) > pv) { pv = abs(x[t]); pk = t }
            val sign = if (x[pk] >= 0f) 1f else -1f
            list.add(pk)
            var t = pk
            while (true) {
                val f = tr.f0At(t)
                if (f <= 0f) break
                val per = fs / f
                val expect = t + per
                if (expect > s1 - per * 0.3f) break
                val lo = max(t + (per * 0.6f).toInt(), (expect - per * 0.3f).toInt())
                val hi = min(s1, (expect + per * 0.3f).toInt())
                var bt = expect.toInt()
                var bv = -1e9f
                for (u in lo..hi) {
                    val v = sign * x[u]
                    if (v > bv) { bv = v; bt = u }
                }
                if (bt <= t) break
                list.add(bt)
                t = bt
            }
            if (list.size >= 3) segs.add(list.toIntArray())
            i = j
        }
        return segs
    }

    /**
     * TD-PSOLA: mengubah nada tanpa mengubah tempo dan (sebagian besar) bentuk spektrum.
     * ratioAt(waktu detik, f0 lokal) = rasio nada (1 = tetap). Bagian tidak bernada disalin apa adanya.
     */
    fun shift(x: FloatArray, tr: PitchTrack, ratioAt: (Float, Float) -> Float): FloatArray {
        val fs = tr.fs
        val out = x.copyOf()
        val segs = marks(x, tr)
        val fade = (fs * 0.008f).toInt().coerceAtLeast(8)
        for (m in segs) {
            val segStart = m[0]
            val segEnd = m[m.size - 1]
            val len = segEnd - segStart + 1
            val ps = FloatArray(len + 4 * 2048)
            val off = 2048 // ruang di awal untuk butir yang menjorok ke kiri
            var ts = segStart.toDouble()
            var idx = 0
            while (ts <= segEnd) {
                while (idx + 1 < m.size && abs(m[idx + 1] - ts) <= abs(m[idx] - ts)) idx++
                val mk = m[idx]
                // periode lokal diambil dari jejak nada yang halus (bukan dari jarak antar penanda yang bergetar)
                val fTrk = tr.f0At(mk)
                val tin = (if (fTrk > 0f) fs / fTrk else when {
                    idx in 1 until m.size - 1 -> (m[idx + 1] - m[idx - 1]) / 2f
                    idx == 0 -> (m[1] - m[0]).toFloat()
                    else -> (m[idx] - m[idx - 1]).toFloat()
                }).coerceIn(fs / FMAX, fs / FMIN)
                val f0loc = fs / tin
                val r = ratioAt((ts / fs).toFloat(), f0loc).coerceIn(0.5f, 2f)
                val tout = tin / r
                val half = tin.roundToInt()
                for (k in -half..half) {
                    val src = mk + k
                    if (src < 0 || src >= x.size) continue
                    val wv = 0.5f - 0.5f * cos(PI.toFloat() * (k + half) / half)
                    val dst = (ts + k).roundToInt() - segStart + off
                    if (dst < 0 || dst >= ps.size) continue
                    ps[dst] += x[src] * wv * (tout / tin)
                }
                ts += tout
            }
            for (t in segStart..segEnd) {
                val a = t - segStart
                val b = segEnd - t
                val env = min(1f, min(a, b).toFloat() / fade)
                out[t] = x[t] * (1f - env) + ps[t - segStart + off] * env
            }
        }
        return out
    }
}

/** Ukuran dasar sebuah suara, untuk meter kebocoran. */
class Meter(
    val medianF0: Float,
    val hnrDb: Float,
    val voicedFrac: Float,
    val durationSec: Float,
    val ltas: FloatArray
)

object Gauge {
    fun measure(x: FloatArray, fs: Int, tr: PitchTrack = Pitch.track(x, fs)): Meter {
        val med = tr.medianF0()
        var hs = 0.0
        var hc = 0
        for (i in 0 until tr.frames) {
            if (tr.f0[i] > 0f) {
                val r = (1f - tr.aperiod[i]).coerceIn(0.01f, 0.99f)
                hs += (10.0 * log10((r / (1f - r)).toDouble())).coerceIn(-5.0, 30.0)
                hc++
            }
        }
        val hnr = if (hc > 0) (hs / hc).toFloat() else 0f
        val vf = if (tr.frames > 0) tr.voicedCount().toFloat() / tr.frames else 0f
        // LTAS dari bagian bernada saja
        val n = Spec.FFT_N
        val acc = DoubleArray(n / 2 + 1)
        val pb = DoubleArray(n / 2 + 1)
        var used = 0
        var pos = 0
        while (pos + n <= x.size) {
            var vc = 0
            var tot = 0
            for (i in 0 until tr.frames) {
                val c = tr.center[i]
                if (c >= pos && c < pos + n) { tot++; if (tr.f0[i] > 0f) vc++ }
            }
            if (tot > 0 && vc.toFloat() / tot >= 0.7f) {
                Spec.powerBins(x, pos, pb)
                for (k in acc.indices) acc[k] += pb[k]
                used++
            }
            pos += n / 2
        }
        val grid = FloatArray(Grid.N) { -120f }
        if (used > 0) {
            for (k in acc.indices) acc[k] /= used.toDouble()
            Spec.toGrid(acc, fs.toFloat(), grid)
        }
        return Meter(med, hnr, vf, x.size.toFloat() / fs, Smooth.run(grid, 1f / 3f))
    }
}

/** Selisih antara suara asli dan hasil: seberapa banyak yang "bocor" ke faktor lain. */
class Leak(val dSemitone: Float, val lsdDb: Float, val dTempoPct: Float, val dVoicedPct: Float, val dHnrDb: Float)

object LeakMeter {
    fun compare(a: Meter, b: Meter): Leak {
        val ds = if (a.medianF0 > 0f && b.medianF0 > 0f) (12.0 * ln(b.medianF0.toDouble() / a.medianF0) / ln(2.0)).toFloat() else 0f
        val lo = Grid.indexOf(300f).roundToInt()
        val hi = Grid.indexOf(4000f).roundToInt()
        var mean = 0.0
        for (i in lo..hi) mean += b.ltas[i] - a.ltas[i]
        mean /= (hi - lo + 1)
        var ss = 0.0
        for (i in lo..hi) {
            val e = (b.ltas[i] - a.ltas[i]) - mean
            ss += e * e
        }
        val lsd = sqrt(ss / (hi - lo + 1)).toFloat()
        val dt = (b.durationSec / a.durationSec - 1f) * 100f
        val dv = (b.voicedFrac - a.voicedFrac) * 100f
        return Leak(ds, lsd, dt, dv, b.hnrDb - a.hnrDb)
    }
}

object PitchFx {
    class Result(val audio: FloatArray, val leak: Leak, val before: Meter, val after: Meter)

    /**
     * semis: geser nada tetap (semiton). straighten 0..1: meluruskan garis nada menuju nada tengah.
     * vibCents/vibHz: getar (membengkokkan garis).
     */
    fun render(x: FloatArray, fs: Int, semis: Float, straighten: Float, vibCents: Float, vibHz: Float): Result {
        val tr = Pitch.track(x, fs)
        val med = tr.medianF0()
        val before = Gauge.measure(x, fs, tr)
        val base = 2.0.pow(semis / 12.0).toFloat()
        val ratio = { t: Float, f0: Float ->
            var r = base
            if (straighten > 0f && med > 0f && f0 > 0f) r *= (med / f0).pow(straighten)
            if (vibCents != 0f && vibHz > 0f) r *= 2.0.pow(vibCents / 1200.0 * sin(2.0 * PI * vibHz * t)).toFloat()
            r
        }
        val y = if (tr.voicedCount() >= 4) Pitch.shift(x, tr, ratio) else x.copyOf()
        val after = Gauge.measure(y, fs)
        return Result(y, LeakMeter.compare(before, after), before, after)
    }
}
