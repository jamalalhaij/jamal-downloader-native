package com.jamalnet.downloader
import java.net.HttpURLConnection

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: TextInputEditText
    private lateinit var btnPaste: MaterialButton
    private lateinit var btnFetch: MaterialButton
    private lateinit var btnInfo: ImageButton
    private lateinit var btnCancelDownload: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var layoutFormats: LinearLayout
    private lateinit var layoutPreview: LinearLayout
    private lateinit var ivThumbnail: ImageView
    private lateinit var tvVideoTitle: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private var ytdlInitialized = false
    private var pendingAutoFetchUrl: String? = null
    private var currentDownloadProcessId: String? = null

    private data class TikTokInfo(
        val title: String,
        val cover: String,
        val play: String,
        val hdplay: String,
        val music: String
    )

    private var cachedTikTokInfo: TikTokInfo? = null
    private var lastFetchedTikTokUrl: String? = null

    private val prefs by lazy { getSharedPreferences("jamal_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        btnPaste = findViewById(R.id.btnPaste)
        btnFetch = findViewById(R.id.btnFetch)
        btnInfo = findViewById(R.id.btnInfo)
        btnCancelDownload = findViewById(R.id.btnCancelDownload)
        progressBar = findViewById(R.id.progressBar)
        tvStatus = findViewById(R.id.tvStatus)
        layoutFormats = findViewById(R.id.layoutFormats)
        layoutPreview = findViewById(R.id.layoutPreview)
        ivThumbnail = findViewById(R.id.ivThumbnail)
        tvVideoTitle = findViewById(R.id.tvVideoTitle)

        initYoutubeDL(forceUpdate = false)

        btnPaste.setOnClickListener { pasteFromClipboard(auto = false) }
        btnFetch.setOnClickListener { fetchFormats() }
        btnInfo.setOnClickListener { showInfoDialog() }
        btnCancelDownload.setOnClickListener { cancelCurrentDownload() }

        if (!handleSharedIntent(intent)) {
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
                    tvStatus.text = "تم استلام الرابط، يرجى الانتظار قليلاً..."
                }
                return true
            }
        }
        return false
    }

    private fun initYoutubeDL(forceUpdate: Boolean) {
        val isFirstRun = !prefs.getBoolean("ytdl_updated_once", false)
        val shouldUpdate = forceUpdate || isFirstRun

        runOnUiThread {
            if (shouldUpdate) {
                btnFetch.isEnabled = false
                progressBar.visibility = View.VISIBLE
                progressBar.isIndeterminate = true
                tvStatus.text = "يرجى الانتظار قليلاً، جاري تحميل آخر تحديثات يوتيوب وفيسبوك..."
            }
        }

        executor.execute {
            try {
                if (!ytdlInitialized) {
                    YoutubeDL.getInstance().init(applicationContext)
                    try {
                        FFmpeg.getInstance().init(applicationContext)
                    } catch (_: Exception) {}
                }

                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel._STABLE)
                    prefs.edit().putBoolean("ytdl_updated_once", true).apply()
                } catch (_: Exception) {
                    if (forceUpdate) {
                        runOnUiThread {
                            Toast.makeText(this, "تعذر التحديث، تأكد من اتصال الإنترنت", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                ytdlInitialized = true
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
                    progressBar.isIndeterminate = false

                    if (!pendingAutoFetchUrl.isNullOrEmpty()) {
                        etUrl.setText(pendingAutoFetchUrl)
                        pendingAutoFetchUrl = null
                        fetchFormats()
                    } else if (shouldUpdate) {
                        tvStatus.text = "تم التحديث! المحرك جاهز للتحميل."
                        Toast.makeText(this, "تم تحديث المحرك بنجاح", Toast.LENGTH_SHORT).show()
                    } else {
                        tvStatus.text = "المحرك جاهز للتحميل."
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    btnFetch.isEnabled = true
                    progressBar.visibility = View.GONE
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
                if (auto) {
                    if (ytdlInitialized) {
                        fetchFormats()
                    } else {
                        pendingAutoFetchUrl = text
                        tvStatus.text = "تم التقاط الرابط، جاري تجهيز المحرك وجلب الجودات..."
                    }
                } else {
                    Toast.makeText(this, "تم لصق الرابط", Toast.LENGTH_SHORT).show()
                    if (ytdlInitialized) {
                        fetchFormats()
                    }
                }
            }
        } else if (!auto) {
            Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showInfoDialog() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_info, null)
        dialog.setContentView(view)

        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)

        view.findViewById<View>(R.id.btnInfoWhatsApp).setOnClickListener {
            dialog.dismiss()
            openWhatsAppStatuses()
        }
        view.findViewById<View>(R.id.btnInfoUpdate).setOnClickListener {
            dialog.dismiss()
            initYoutubeDL(forceUpdate = true)
        }
        view.findViewById<View>(R.id.btnInfoTelegram).setOnClickListener {
            dialog.dismiss()
            openExternalUrl("https://t.me/kaizen_jamal")
        }
        view.findViewById<View>(R.id.btnInfoYouTube).setOnClickListener {
            dialog.dismiss()
            openExternalUrl("https://youtube.com/@JAMALMODS")
        }
        view.findViewById<View>(R.id.btnInfoFacebook).setOnClickListener {
            dialog.dismiss()
            openExternalUrl("https://facebook.com/JAMALMODS")
        }
        view.findViewById<View>(R.id.btnInfoTikTok).setOnClickListener {
            dialog.dismiss()
            openExternalUrl("https://tiktok.com/@JAMALMODS")
        }
        view.findViewById<View>(R.id.btnInfoClose).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openWhatsAppStatuses() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            Toast.makeText(this, "اسمح بالوصول للملفات لعرض حالات واتساب", Toast.LENGTH_LONG).show()
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
            return
        }

        val paths = listOf(
            File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            File(Environment.getExternalStorageDirectory(), "WhatsApp/Media/.Statuses"),
            File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
            File(Environment.getExternalStorageDirectory(), "WhatsApp Business/Media/.Statuses")
        )

        val statusFiles = paths
            .filter { it.exists() && it.isDirectory }
            .flatMap { dir ->
                dir.listFiles()?.filter { f ->
                    f.isFile && (f.name.endsWith(".jpg", true) ||
                            f.name.endsWith(".jpeg", true) ||
                            f.name.endsWith(".png", true) ||
                            f.name.endsWith(".mp4", true))
                }.orEmpty()
            }
            .sortedByDescending { it.lastModified() }

        if (statusFiles.isEmpty()) {
            Toast.makeText(this, "لا توجد حالات حالياً (شاهد الحالات في واتساب أولاً)", Toast.LENGTH_LONG).show()
            return
        }

        val displayNames = arrayOf("حفظ الكل (${statusFiles.size} حالة)") + statusFiles.map { f ->
            val type = if (f.name.endsWith(".mp4", true)) "فيديو" else "صورة"
            "$type - ${f.name}"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("حالات واتساب (${statusFiles.size})")
            .setItems(displayNames) { _, which ->
                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "WhatsAppStatuses"
                )
                if (!outDir.exists()) outDir.mkdirs()

                if (which == 0) {
                    var count = 0
                    for (file in statusFiles) {
                        val dest = File(outDir, file.name)
                        try {
                            file.copyTo(dest, overwrite = true)
                            count++
                        } catch (_: Exception) {}
                    }
                    MediaScannerConnection.scanFile(this, arrayOf(outDir.absolutePath), null, null)
                    Toast.makeText(this, "تم حفظ $count حالة في Download/WhatsAppStatuses", Toast.LENGTH_LONG).show()
                    tvStatus.text = "تم حفظ $count حالة واتساب بنجاح."
                } else {
                    val file = statusFiles[which - 1]
                    val dest = File(outDir, file.name)
                    try {
                        file.copyTo(dest, overwrite = true)
                        MediaScannerConnection.scanFile(this, arrayOf(dest.absolutePath), null, null)
                        Toast.makeText(this, "تم الحفظ في Download/WhatsAppStatuses", Toast.LENGTH_LONG).show()
                        tvStatus.text = "تم حفظ الحالة: ${file.name}"
                    } catch (e: Exception) {
                        Toast.makeText(this, "فشل الحفظ: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun fetchTikTokInfo(url: String): TikTokInfo? {
        var connection: HttpURLConnection? = null
        try {
            val apiUrl = "https://www.tikwm.com/api/url=" + URLEncoder.encode(url, "UTF-8")
            val urlObj = URL(apiUrl)
            connection = urlObj.openConnection() as HttpURLConnection
            connection?.apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                connectTimeout = 15000
                readTimeout = 15000
                connect()
            }

            if (connection.responseCode != 200) return null

            val responseString = connection.inputStream.bufferedReader().use { it.readText() }
            val jsonObj = JSONObject(responseString)
            val code = jsonObj.optInt("code", -1)
            if (code != 0) return null

            val dataObj = jsonObj.optJSONObject("data") ?: return null
            val title = dataObj.optString("title", "TikTok Video")
            val cover = dataObj.optString("cover", "")
            val play = dataObj.optString("play", "")
            val hdplay = dataObj.optString("hdplay", "")
            val music = dataObj.optString("music", "")

            return TikTokInfo(title, cover, play, hdplay, music)
        } catch (e: Exception) {
            return null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun getSafeTitle(title: String): String {
        val sanitized = title.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
        return if (sanitized.isEmpty()) "tiktok_video" else sanitized.take(100)
    }

    private fun downloadFileDirectly(fileUrl: String, outputFile: File, processId: String, qualityLabel: String) {
        if (fileUrl.isEmpty()) {
            runOnUiThread {
                currentDownloadProcessId = null
                btnCancelDownload.visibility = View.GONE
                progressBar.visibility = View.GONE
                tvStatus.text = "فشل التحميل: رابط التحميل غير متوفر"
            }
            return
        }

        var connection: HttpURLConnection? = null
        var inputStream: java.io.InputStream? = null
        var outputStream: java.io.FileOutputStream? = null
        try {
            val urlObj = URL(fileUrl)
            connection = urlObj.openConnection() as HttpURLConnection
            connection?.apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                connectTimeout = 30000
                readTimeout = 30000
                connect()
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw RuntimeException("HTTP error code: $responseCode")
            }

            val totalLength: Long = connection.contentLengthLong
            inputStream = connection.inputStream
            outputStream = java.io.FileOutputStream(outputFile)

            val data = ByteArray(8192)
            var totalBytesRead: Long = 0
            var count: Int
            var lastProgress = -1

            while (true) {
                if (currentDownloadProcessId != processId) {
                    break
                }
                count = inputStream.read(data)
                if (count == -1) break
                totalBytesRead += count.toLong()
                outputStream.write(data, 0, count)

                if (totalLength > 0L) {
                    val progress = ((totalBytesRead * 100.0) / totalLength.toDouble()).toInt()
                    if (progress != lastProgress) {
                        lastProgress = progress
                        runOnUiThread {
                            if (currentDownloadProcessId == processId) {
                                progressBar.progress = progress
                                tvStatus.text = "جاري التحميل ($qualityLabel)... $progress%"
                            }
                        }
                    }
                } else {
                    runOnUiThread {
                        if (currentDownloadProcessId == processId) {
                            progressBar.isIndeterminate = true
                            tvStatus.text = "جاري التحميل ($qualityLabel)... ${totalBytesRead / 1024} KB"
                        }
                    }
                }
            }

            outputStream.flush()

            if (currentDownloadProcessId == processId) {
                MediaScannerConnection.scanFile(
                    this@MainActivity,
                    arrayOf(outputFile.absolutePath),
                    null,
                    null
                )
                runOnUiThread {
                    currentDownloadProcessId = null
                    btnCancelDownload.visibility = View.GONE
                    progressBar.visibility = View.GONE
                    progressBar.isIndeterminate = false
                    progressBar.progress = 100
                    tvStatus.text = "تم التحميل في مجلد Download بنجاح!"
                    Toast.makeText(this@MainActivity, "تم التحميل داخل Download", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Exception) {
            if (currentDownloadProcessId != processId) {
                return
            }
            runOnUiThread {
                currentDownloadProcessId = null
                btnCancelDownload.visibility = View.GONE
                progressBar.visibility = View.GONE
                progressBar.isIndeterminate = false
                val errorMsg = e.message ?: "خطأ غير معروف"
                tvStatus.text = "فشل التحميل: ${errorMsg.take(140)}"
            }
        } finally {
            try { inputStream?.close() } catch (_: Exception) {}
            try { outputStream?.close() } catch (_: Exception) {}
            try { connection?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun loadThumbnail(thumbUrl: String?) {
        if (thumbUrl.isNullOrEmpty()) return
        imageExecutor.execute {
            try {
                val stream = URL(thumbUrl).openStream()
                val bitmap = BitmapFactory.decodeStream(stream)
                stream.close()
                if (bitmap != null) {
                    runOnUiThread {
                        ivThumbnail.setImageBitmap(bitmap)
                    }
                }
            } catch (_: Exception) {}
        }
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
        layoutPreview.visibility = View.GONE
        ivThumbnail.setImageDrawable(null)
        btnFetch.isEnabled = false
        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = true
        tvStatus.text = "جاري جلب معلومات الفيديو..."

        executor.execute {
            try {
                if (url.contains("tiktok.com", ignoreCase = true)) {
                    val tikInfo = fetchTikTokInfo(url)
                    if (tikInfo != null) {
                        cachedTikTokInfo = tikInfo
                        lastFetchedTikTokUrl = url
                        runOnUiThread {
                            layoutFormats.removeAllViews()
                            tvVideoTitle.text = tikInfo.title
                            layoutPreview.visibility = View.VISIBLE
                            loadThumbnail(tikInfo.cover)

                            tvStatus.text = "اختر الجودة المطلوبة للتحميل"
                            addDownloadButton(
                                "جودة عالية (فيديو + صوت)",
                                "HD",
                                "HD",
                                url,
                                isAudio = false,
                                qualityLabel = "HD"
                            )
                            addDownloadButton(
                                "جودة خفيفة (توفير الباقة)",
                                "SD",
                                "SD",
                                url,
                                isAudio = false,
                                qualityLabel = "SD"
                            )
                            addDownloadButton(
                                "صوت فقط (Audio)",
                                "Audio",
                                "Audio",
                                url,
                                isAudio = true,
                                qualityLabel = "Audio"
                            )
                        }
                        return@execute
                    }
                    // Fall back to yt-dlp if TikWM API fails
                }

                val infoRequest = YoutubeDLRequest(url)
                infoRequest.addOption("--ignore-no-formats-error")
                infoRequest.addOption("--no-check-formats")
                val info = YoutubeDL.getInstance().getInfo(infoRequest)

                runOnUiThread {
                    layoutFormats.removeAllViews()

                    val title = info.title ?: "فيديو"
                    tvVideoTitle.text = title
                    layoutPreview.visibility = View.VISIBLE
                    loadThumbnail(info.thumbnail)

                    tvStatus.text = "اختر الجودة المطلوبة للتحميل"
                    addDownloadButton(
                        "جودة عالية (فيديو + صوت)",
                        "HD",
                        "bv*+ba/b",
                        url,
                        isAudio = false,
                        qualityLabel = "HD"
                    )
                    addDownloadButton(
                        "جودة خفيفة (توفير الباقة)",
                        "SD",
                        "b[height<=480]/b[ext=mp4]/b/bv*[height<=480]+ba",
                        url,
                        isAudio = false,
                        qualityLabel = "SD"
                    )
                    addDownloadButton(
                        "صوت فقط (Audio)",
                        "Audio",
                        "ba/b",
                        url,
                        isAudio = true,
                        qualityLabel = "Audio"
                    )
                }
            } catch (e: Exception) {
                runOnUiThread {
                    val errorLine = e.message?.lines()?.lastOrNull { it.contains("ERROR", true) } ?: e.message
                    tvStatus.text = "خطأ أثناء جلب المعلومات: ${errorLine?.take(140)}"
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

    private fun addDownloadButton(label: String, badge: String, formatId: String, url: String, isAudio: Boolean, qualityLabel: String = badge) {
        val density = resources.displayMetrics.density
        val padH = (14 * density).toInt()
        val padV = (12 * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_btn_format)
            setPadding(padH, padV, padH, padV)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * density).toInt()
            }
            setOnClickListener { startDownload(url, formatId, isAudio, qualityLabel) }
        }

        val icon = ImageView(this).apply {
            setImageResource(if (isAudio) R.drawable.ic_audio else R.drawable.ic_download)
            layoutParams = LinearLayout.LayoutParams((22 * density).toInt(), (22 * density).toInt())
        }

        val tvLabel = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (12 * density).toInt()
                marginEnd = (8 * density).toInt()
            }
        }

        val tvBadge = TextView(this).apply {
            text = badge
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 11f
            setBackgroundResource(R.drawable.bg_badge)
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
        }

        card.addView(icon)
        card.addView(tvLabel)
        card.addView(tvBadge)
        layoutFormats.addView(card)
    }

    private fun cancelCurrentDownload() {
        val processId = currentDownloadProcessId
        if (!processId.isNullOrEmpty()) {
            try {
                YoutubeDL.getInstance().destroyProcessById(processId)
            } catch (_: Exception) {}
            currentDownloadProcessId = null
        }
        runOnUiThread {
            btnCancelDownload.visibility = View.GONE
            progressBar.visibility = View.GONE
            progressBar.progress = 0
            tvStatus.text = "تم إلغاء التحميل."
            Toast.makeText(this, "تم إلغاء التحميل", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startDownload(url: String, formatId: String, isAudio: Boolean = false, qualityLabel: String = "HD") {
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val processId = "dl_${System.currentTimeMillis()}"
        currentDownloadProcessId = processId

        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = false
        progressBar.progress = 0
        btnCancelDownload.visibility = View.VISIBLE
        tvStatus.text = "جاري بدء التحميل..."

        executor.execute {
            try {
                if (url.contains("tiktok.com", ignoreCase = true)) {
                    val tikInfo = if (cachedTikTokInfo != null && lastFetchedTikTokUrl == url) {
                        cachedTikTokInfo
                    } else {
                        fetchTikTokInfo(url)
                    }

                    if (tikInfo != null) {
                        val safeTitle = getSafeTitle(tikInfo.title)
                        val (fileUrl, ext, suffix) = when (qualityLabel) {
                            "Audio" -> Triple(tikInfo.music, "mp3", "Audio")
                            "HD" -> Triple(if (tikInfo.hdplay.isNotEmpty()) tikInfo.hdplay else tikInfo.play, "mp4", "HD")
                            else -> Triple(tikInfo.play, "mp4", "SD")
                        }
                        val outFile = File(downloadDir, "${safeTitle}_$suffix.$ext")
                        downloadFileDirectly(fileUrl, outFile, processId, qualityLabel)
                        return@execute
                    }
                    // Fallback to yt-dlp if TikWM API fails
                }

                val outFile = File(downloadDir, "%(title).100s_%(id)s_$qualityLabel.%(ext)s")
                val request = YoutubeDLRequest(url)
                val ffmpegAvailable = File(filesDir, "youtubedl/ffmpeg").exists()

                if (url.contains("tiktok.com", ignoreCase = true)) {
                    when (qualityLabel) {
                        "HD" -> {
                            request.addOption("-f", "best[format_id$=-0][ext=mp4]/best[ext=mp4]/best")
                        }
                        "SD" -> {
                            request.addOption("-f", "best[format_id$=-0][vcodec^=h264][ext=mp4]/best[format_id$=-0][height<=720]/best[ext=mp4]/best")
                        }
                        "Audio" -> {
                            request.addOption("-f", "ba/b")
                            request.addOption("--extract-audio")
                            request.addOption("--audio-format", "mp3")
                            request.addOption("--audio-quality", "0")
                        }
                        else -> {
                            request.addOption("-f", formatId)
                        }
                    }
                } else {
                    when (qualityLabel) {
                        "HD" -> {
                            request.addOption("-f", "bv*+ba/b")
                            request.addOption("--merge-output-format", "mp4")
                        }
                        "SD" -> {
                            request.addOption("-f", "b[height<=480]/b[ext=mp4]/b/bv*[height<=480]+ba")
                        }
                        "Audio" -> {
                            request.addOption("-f", "ba/b")
                            request.addOption("--extract-audio")
                            request.addOption("--audio-format", "mp3")
                            request.addOption("--audio-quality", "0")
                        }
                        else -> {
                            request.addOption("-f", formatId)
                            if (!isAudio) {
                                request.addOption("--merge-output-format", "mp4")
                            }
                        }
                    }
                }

                request.addOption("-o", outFile.absolutePath)
                request.addOption("--restrict-filenames")
                request.addOption("--no-overwrites")
                request.addOption("--no-check-certificates")
                request.addOption("--no-warnings")
                if (url.contains("tiktok.com", ignoreCase = true)) {
                    request.addOption("--socket-timeout", "60")
                } else {
                    request.addOption("--socket-timeout", "30")
                }
                request.addOption("--retries", "5")
                request.addOption("--fragment-retries", "15")
                request.addOption("--force-ipv4")

                when {
                    url.contains("facebook.com", ignoreCase = true) || url.contains("fb.watch", ignoreCase = true) -> {
                        request.addOption("--add-header", "Referer: https://www.facebook.com/")
                    }
                    url.contains("instagram.com", ignoreCase = true) -> {
                        request.addOption("--add-header", "Referer: https://www.instagram.com/")
                    }
                }

                YoutubeDL.getInstance().execute(request, processId) { progress, _, line ->
                    if (currentDownloadProcessId == processId) {
                        runOnUiThread {
                            if (progress >= 0) {
                                progressBar.progress = progress.toInt()
                                tvStatus.text = "جاري التحميل... ${progress.toInt()}%"
                            } else {
                                tvStatus.text = line.take(100)
                            }
                        }
                    }
                }

                if (currentDownloadProcessId != processId) return@execute

                MediaScannerConnection.scanFile(
                    this@MainActivity,
                    arrayOf(downloadDir.absolutePath),
                    null,
                    null
                )

                runOnUiThread {
                    currentDownloadProcessId = null
                    btnCancelDownload.visibility = View.GONE
                    progressBar.progress = 100
                    tvStatus.text = "تم التحميل في مجلد Download بنجاح!"
                    Toast.makeText(this, "تم التحميل داخل Download", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                if (currentDownloadProcessId != processId) return@execute
                runOnUiThread {
                    currentDownloadProcessId = null
                    btnCancelDownload.visibility = View.GONE
                    progressBar.visibility = View.GONE
                    val errorLine = e.message?.lines()?.lastOrNull { it.contains("ERROR", true) } ?: e.message
                    tvStatus.text = "فشل التحميل: ${errorLine?.take(140)}"
                }
            }
        }
    }
}
