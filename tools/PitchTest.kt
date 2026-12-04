import com.example.sidiksuara.*
import kotlin.math.*

var failed2 = 0
fun chk(name: String, ok: Boolean, info: String = "") { println((if (ok) "OK   " else "GAGAL") + " $name $info"); if (!ok) failed2++ }

fun voice(fs: Int, sec: Float, f0of: (Float) -> Float, noise: Double = 0.004, seed: Long = 3): FloatArray {
    val n = (fs * sec).toInt()
    val rnd = java.util.Random(seed)
    val src = DoubleArray(n)
    var ph = 0.0
    var lp = 0.0
    for (i in 0 until n) {
        val t = i.toFloat() / fs
        ph += f0of(t) / fs
        var pulse = 0.0
        if (ph >= 1.0) { ph -= 1.0; pulse = 1.0 }
        lp = 0.97 * lp + pulse
        src[i] = lp + rnd.nextGaussian() * noise
    }
    var cur = src
    for ((fc, bw) in listOf(700.0 to 80.0, 1200.0 to 90.0, 2600.0 to 120.0)) {
        val r = exp(-PI * bw / fs); val th = 2 * PI * fc / fs
        val a1 = 2 * r * cos(th); val a2 = -r * r
        val o = DoubleArray(n); var y1 = 0.0; var y2 = 0.0
        for (i in 0 until n) { val y = cur[i] + a1 * y1 + a2 * y2; o[i] = y; y2 = y1; y1 = y }
        cur = o
    }
    var mx = 0.0; for (v in cur) mx = max(mx, abs(v))
    return FloatArray(n) { (cur[it] / mx * 0.5).toFloat() }
}

fun cents(f: Float, ref: Float) = (1200.0 * ln(f.toDouble() / ref) / ln(2.0)).toFloat()

fun main() {
    val fs = 48000
    val x = voice(fs, 3f, { t -> 140f + 20f * t / 3f })
    val tr = Pitch.track(x, fs)
    val med = tr.medianF0()
    chk("pelacak: nada tengah ~150 Hz", abs(med - 150f) < 3f, "%.1f".format(med))
    chk("pelacak: bagian bernada > 90%", tr.voicedCount().toFloat() / tr.frames > 0.9f, "%.2f".format(tr.voicedCount().toFloat() / tr.frames))
    // galat per bingkai
    var maxErrC = 0f
    for (i in 0 until tr.frames) if (tr.f0[i] > 0f) {
        val t = tr.center[i].toFloat() / fs; val tru = 140f + 20f * t / 3f
        maxErrC = max(maxErrC, abs(cents(tr.f0[i], tru)))
    }
    chk("pelacak: galat per bingkai < 40 sen", maxErrC < 40f, "%.1f sen".format(maxErrC))

    for (st in listOf(4f, -5f, 7f)) {
        val t0 = System.nanoTime()
        val r = PitchFx.render(x, fs, st, 0f, 0f, 0f)
        val ms = (System.nanoTime() - t0) / 1e6
        // pembanding ideal: suara yang sama dinyanyikan langsung pada nada baru (bentuk rongga sama)
        val k = 2.0.pow(st / 12.0).toFloat()
        val ideal = voice(fs, 3f, { t -> (140f + 20f * t / 3f) * k })
        val li = LeakMeter.compare(Gauge.measure(x, fs), Gauge.measure(ideal, fs))
        println("   geser %+.0f st: nada %+.2f st, spektrum LSD %.2f dB (ideal %.2f), tempo %+.2f%%, bernada %+.1f%%, HNR %+.1f dB  (%.0f ms)".format(st, r.leak.dSemitone, r.leak.lsdDb, li.lsdDb, r.leak.dTempoPct, r.leak.dVoicedPct, r.leak.dHnrDb, ms))
        chk("geser $st st: nada terukur sesuai", abs(r.leak.dSemitone - st) < 0.25f, "%.2f".format(r.leak.dSemitone))
        chk("geser $st st: tempo tak berubah", abs(r.leak.dTempoPct) < 0.01f)
        chk("geser $st st: spektrum tak lebih bocor dari suara ideal + 2 dB", r.leak.lsdDb < li.lsdDb + 2f, "%.2f vs %.2f".format(r.leak.lsdDb, li.lsdDb))
        chk("geser $st st: HNR bocor kecil (<6 dB)", abs(r.leak.dHnrDb) < 6f, "%.2f".format(r.leak.dHnrDb))
    }

    // kontrol: pembacaan cepat biasa (resample) harus tampak bocor besar di meter
    run {
        val ratio = 2.0.pow(4.0 / 12.0)
        val n2 = (x.size / ratio).toInt()
        val y = FloatArray(n2) { val p = it * ratio; val i = p.toInt(); val f = (p - i).toFloat(); x[i] * (1 - f) + x[min(i + 1, x.size - 1)] * f }
        val l = LeakMeter.compare(Gauge.measure(x, fs), Gauge.measure(y, fs))
        println("   KONTROL kecepatan +4 st: nada %+.2f st, LSD %.2f dB, tempo %+.1f%%".format(l.dSemitone, l.lsdDb, l.dTempoPct))
        val ps = PitchFx.render(x, fs, 4f, 0f, 0f, 0f).leak
        chk("meter melihat kebocoran kecepatan > PSOLA", l.lsdDb > ps.lsdDb + 1f && abs(l.dTempoPct) > 5f, "LSD %.2f vs %.2f".format(l.lsdDb, ps.lsdDb))
    }

    // meluruskan: sebaran nada mengecil
    run {
        val r = PitchFx.render(x, fs, 0f, 1f, 0f, 0f)
        val t2 = Pitch.track(r.audio, fs)
        fun sd(t: PitchTrack): Float { val v = t.f0.toList().subList(12, t.frames - 12).filter { it > 0f }; val m = v.average(); return sqrt(v.sumOf { (it - m) * (it - m) } / v.size).toFloat() }
        println("   lurus: sebaran nada %.2f Hz -> %.2f Hz".format(sd(tr), sd(t2)))
        chk("meluruskan mengecilkan sebaran nada", sd(t2) < sd(tr) * 0.4f, "%.2f -> %.2f".format(sd(tr), sd(t2)))
    }
    // getar: nada ikut bergoyang
    run {
        val flat = voice(fs, 3f, { 150f })
        val r = PitchFx.render(flat, fs, 0f, 0f, 60f, 5f)
        val t2 = Pitch.track(r.audio, fs)
        val c = t2.f0.filter { it > 0f }.map { cents(it, 150f) }
        val m = c.average(); val rms = sqrt(c.sumOf { (it - m) * (it - m) } / c.size).toFloat()
        println("   getar 60 sen @5 Hz: rms terukur %.1f sen (harapan sekitar 42)".format(rms))
        chk("getar menghasilkan lengkung nada ~ 42 sen rms", rms in 28f..58f, "%.1f".format(rms))
        chk("getar: tempo tak berubah", abs(r.leak.dTempoPct) < 0.01f)
    }
    // sinyal tanpa nada: tidak merusak
    run {
        val rnd = java.util.Random(5); val noise = FloatArray(fs) { (rnd.nextGaussian() * 0.05).toFloat() }
        val r = PitchFx.render(noise, fs, 3f, 0f, 0f, 0f)
        chk("derau tanpa nada diteruskan apa adanya", r.audio.indices.all { r.audio[it] == noise[it] })
    }
    println(if (failed2 == 0) "SEMUA LULUS" else "GAGAL: $failed2")
}
