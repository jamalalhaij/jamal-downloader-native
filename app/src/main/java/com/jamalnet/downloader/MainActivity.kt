package com.jamalnet.downloader

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: TextInputEditText
    private lateinit var btnPaste: MaterialButton
    private lateinit var btnFetch: MaterialButton
    private lateinit var btnInfo: ImageButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var layoutFormats: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private var ytdlInitialized = false
    private var pendingAutoFetchUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        btnPaste = findViewById(R.id.btnPaste)
        btnFetch = findViewById(R.id.btnFetch)
        btnInfo = findViewById(R.id.btnInfo)
        progressBar = findViewById(R.id.progressBar)
        tvStatus = findViewById(R.id.tvStatus)
        layoutFormats = findViewById(R.id.layoutFormats)

        initYoutubeDL()
package com.jamalnet.downloader

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: TextInputEditText
    private lateinit var btnPaste: MaterialButton
    private lateinit var btnFetch: MaterialButton
    private lateinit var btnInfo: ImageButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var layoutFormats: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private var ytdlInitialized = false
    private var pendingAutoFetchUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        btnPaste = findViewById(R.id.btnPaste)
        btnFetch = findViewById(R.id.btnFetch)
        btnInfo = findViewById(R.id.btnInfo)
        progressBar = findViewById(R.id.progressBar)
        tvStatus = findViewById(R.id.tvStatus)
        layoutFormats = findViewById(R.id.layoutFormats)

        initYoutubeDL()

        btnPaste.setOnClickListener { pasteFromClipboard(auto = false) }
        btnFetch.setOnClickListener { fetchFormats() }
        btnInfo.setOnClickListener { showInfoDialog() }

        // التعامل مع الرابط القادم من "مشاركة / إرسال إلى" إن وجد
        if (!handleSharedIntent(intent)) {
            // وإلا يلصق تلقائياً من الحافظة عند فتح التطبيق
            window.decorView.post { pasteFromClipboard(auto = true) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedIntent(intent)
    }

    private fun handleSharedIntent(intent: Intent?): Boolean {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val urlRegex = Regex("""https?://\S+""")
            val extractedUrl = urlRegex.find(sharedText)?.value ?: sharedText
            if (extractedUrl.startsWith("http")) {
                etUrl.setText(extractedUrl)
                Toast.makeText(this, "تم استلام الرابط من المشاركة", Toast.LENGTH_SHORT).show()
                if (ytdlInitialized) {
                    fetchFormats()
                } else {
                    pendingAutoFetchUrl = extractedUrl
                    tvStatus.text = "تم استلام الرابط، جاري تجهيز وتحديث المحرك..."
                }
                return true
            }
        }
        return false
    }

    private fun initYoutubeDL() {
        executor.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                runOnUiThread {
                    tvStatus.text = "جاري تحديث محرك التحميل..."
                }
                // تحديث yt-dlp تلقائياً في الخلفية ليتجاوز أخطاء يوتيوب وفيسبوك
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext)
                } catch (_: Exception) {
                    // يتجاهل خطأ التحديث إذا لم يتوفر نت
                }
                ytdlInitialized = true
                runOnUiThread {
                    if (!pendingAutoFetchUrl.isNullOrEmpty()) {
                        etUrl.setText(pendingAutoFetchUrl)
                        pendingAutoFetchUrl = null
                        fetchFormats()
                    } else {
                        tvStatus.text = "المحرك جاهز."
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "خطأ في تهيئة المحرك: ${e.message}"
                }
            }
        }
    }

    private fun pasteFromClipboard(auto: Boolean) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            if (!auto || text.startsWith("http")) {
                etUrl.setText(text)
                Toast.makeText(this, "تم لصق النص", Toast.LENGTH_SHORT).show()
                tvStatus.text = "تم لصق الرابط."
            }
        } else if (!auto) {
            Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showInfoDialog() {
        val items = arrayOf(
            "تليجرام (Telegram)",
            "يوتيوب (YouTube)",
            "فيسبوك (Facebook)",
            "تيك توك (TikTok)"
        )
        val urls = arrayOf(
            "https://t.me/kaizen_jamal",
            "https://youtube.com/@JAMALMODS",
            "https://facebook.com/JAMALMODS",
            "https://tiktok.com/@JAMALMODS"
        )
        AlertDialog.Builder(this)
            .setTitle("تواصل معنا وتابعنا")
            .setItems(items) { _, which ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urls[which])))
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun fetchFormats() {
        val url = etUrl.text?.toString()?.trim().orEmpty()
        if (url.isEmpty()) {
            Toast.makeText(this, "أدخل رابط الفيديو أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ytdlInitialized) {
            Toast.makeText(this, "جاري تجهيز المحرك، انتظر لحظة...", Toast.LENGTH_SHORT).show()
            return
        }

        layoutFormats.removeAllViews()
        btnFetch.isEnabled = false
        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = true
        tvStatus.text = "جاري جلب الجودات..."

        executor.execute {
            try {
                val info = YoutubeDL.getInstance().getInfo(url)
                val formats = info.formats.orEmpty()
                    .filter { it.ext == "mp4" || it.ext == "webm" }
                    .distinctBy { "${it.height}p" }
                    .sortedByDescending { it.height }

                runOnUiThread {
                    tvStatus.text = "تم العثور على: ${info.title ?: "فيديو"}"
                    addDownloadButton("أفضل جودة متاحة (فيديو + صوت)", "best", url)
                    addDownloadButton("صوت فقط (Audio)", "bestaudio/best", url)

                    for (f in formats) {
                        if (f.height > 0) {
                            addDownloadButton("${f.height}p (${f.ext})", "${f.formatId}+bestaudio/best", url)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "خطأ أثناء جلب الجودات: ${e.message}"
                }
            } finally {
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    progressBar.isIndeterminate = false
                }
            }
        }
    }

    private fun addDownloadButton(label: String, formatId: String, url: String) {
        val btn = MaterialButton(this).apply {
            text = "تحميل - $label"
            setOnClickListener { startDownload(url, formatId) }
        }
        layoutFormats.addView(btn)
    }

    private fun startDownload(url: String, formatId: String) {
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outFile = File(downloadDir, "Jamal_%(id)s.%(ext)s")

        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = false
        progressBar.progress = 0
        tvStatus.text = "جاري بدء التحميل..."

        executor.execute {
            try {
                val request = YoutubeDLRequest(url)
                request.addOption("-f", formatId)
                request.addOption("-o", outFile.absolutePath)
                request.addOption("--restrict-filenames")

                YoutubeDL.getInstance().execute(request) { progress, _, line ->
                    runOnUiThread {
                        if (progress >= 0) {
                            progressBar.progress = progress.toInt()
                            tvStatus.text = "جاري التحميل... ${progress.toInt()}%"
                        } else {
                            tvStatus.text = line
                        }
                    }
                }

                runOnUiThread {
                    progressBar.progress = 100
                    tvStatus.text = "تم التحميل في مجلد Download بنجاح!"
                    Toast.makeText(this, "تم التحميل داخل Download", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "فشل التحميل: ${e.message}"
                }
            }
        }
    }
}
