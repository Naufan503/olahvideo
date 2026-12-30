package com.olah.video
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.MatrixTransformation
import androidx.media3.transformer.*
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private var uri: Uri? = null
    private var data: Analysis? = null
    private lateinit var box: LinearLayout
    private lateinit var status: TextView

    private fun text(s: String) = TextView(this).apply { text = s; setPadding(0, 16, 0, 0); box.addView(this) }
    private fun button(s: String, f: () -> Unit) = Button(this).apply { text = s; setOnClickListener { f() }; box.addView(this) }
    private fun slider(s: String, max: Int, start: Int): SeekBar {
        val t = text("$s: $start")
        return SeekBar(this).apply {
            this.max = max; progress = start; box.addView(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar?, v: Int, u: Boolean) { t.text = "$s: $v" }
                override fun onStartTrackingTouch(b: SeekBar?) {}
                override fun onStopTrackingTouch(b: SeekBar?) {}
            })
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 64, 32, 64) }
        setContentView(ScrollView(this).apply { addView(box) })
        status = text("Pilih video.")
        button("Pilih video") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "video/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 1)
        }
        button("Analisis") { runAnalysis() }
        val axes = listOf("X", "Y", "Rotasi", "Scale").map { name ->
            val c = CheckBox(this).apply { text = "Stabil $name"; isChecked = name != "Scale"; box.addView(this) }
            c to slider("Smoothness $name (frame)", 90, 20)
        }
        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, listOf("Crop", "Tanpa crop", "Utuh (video mengecil)"))
            box.addView(this)
        }
        val nl = slider("Noise: bintik", 100, 40)
        val nc = slider("Noise: warna", 100, 70)
        val nd = slider("Lindungi detail", 100, 60)
        val nk = slider("Fokus area gelap", 100, 50)
        button("Ekspor") {
            export(Settings(BooleanArray(4) { axes[it].first.isChecked }, IntArray(4) { axes[it].second.progress }, mode.selectedItemPosition),
                Denoise(nl.progress / 100f, nc.progress / 100f, nd.progress / 100f, nk.progress / 100f))
        }
    }

    override fun onActivityResult(req: Int, res: Int, i: Intent?) {
        super.onActivityResult(req, res, i)
        if (res == RESULT_OK) { uri = i?.data; data = null; status.text = "Video dipilih. Tekan Analisis." }
    }

    private var busy = false

    private fun runAnalysis() {
        val u = uri ?: return
        if (busy) return
        busy = true
        thread {
            val result = runCatching { analyze(this, u) { i, n -> runOnUiThread { status.text = "Analisis $i/$n" } } }
            runOnUiThread {
                busy = false
                data = if (uri == u) result.getOrNull() else null
                status.text = result.fold({ "Analisis selesai. Atur lalu Ekspor." }, { "Gagal: ${it.message}" })
            }
        }
    }

    private fun export(s: Settings, noise: Denoise) {
        val u = uri ?: return
        val a = data ?: run { status.text = "Analisis dulu."; return }
        if (busy) return
        busy = true; status.text = "Mengekspor, tunggu..."
        val m = stabilize(a, s)
        val move = MatrixTransformation { t -> m[(t * a.fps / 1e6).roundToInt().coerceIn(0, m.size - 1)] }
        val out = File(cacheDir, "hasil.mp4")
        val item = EditedMediaItem.Builder(MediaItem.fromUri(u)).setEffects(Effects(listOf(), listOf(noise, move))).build()
        Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) = save(out)
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    busy = false; status.text = "Gagal: ${exportException.message}"
                }
            }).build().start(item, out.absolutePath)
    }

    private fun save(f: File) {
        val result = runCatching {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "olah_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/OlahVideo")
            }
            val dest = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
            contentResolver.openOutputStream(dest)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        }
        busy = false
        status.text = result.fold({ "Tersimpan di Movies/OlahVideo" }, { "Gagal simpan: ${it.message}" })
    }
}
