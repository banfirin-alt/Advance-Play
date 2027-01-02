package com.moinstudioz.advanceplay

import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.provider.DocumentsContract
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Your downloaded videos: tap to stream, hold to delete. */
class LibraryActivity : ComponentActivity() {
    private val items = ArrayList<Library.Item>()
    private lateinit var list: ListView
    private lateinit var head: TextView
    private lateinit var empty: TextView
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    private fun shape(fill: Int, stroke: Int, w: Int) = GradientDrawable().apply {
        cornerRadius = dp(22).toFloat(); setColor(fill); setStroke(dp(w), stroke)
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, cv: View?, parent: ViewGroup): View {
            val v = items[i]
            val row = LinearLayout(this@LibraryActivity).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14))
                isFocusable = true; isClickable = true
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), shape(0xFF1F1F1F.toInt(), Color.WHITE, 3))
                    addState(intArrayOf(android.R.attr.state_pressed), shape(0xFF1F1F1F.toInt(), 0xFF3A3A3A.toInt(), 1))
                    addState(intArrayOf(), shape(0xFF141414.toInt(), 0xFF262626.toInt(), 1))
                }
                setOnClickListener {
                    startActivity(Intent(this@LibraryActivity, PlayerActivity::class.java)
                        .putExtra("uri", v.uri.toString()).putExtra("name", v.name))
                }
                setOnLongClickListener { options(v); true }
            }
            val ic = ImageView(this@LibraryActivity).apply {
                setImageResource(R.drawable.ic_play); imageTintList = ColorStateList.valueOf(Color.WHITE)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF2A2A2A.toInt()) }
            }
            row.addView(ic, dp(48), dp(48))
            val col = LinearLayout(this@LibraryActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
            col.addView(TextView(this@LibraryActivity).apply {
                text = v.name.substringBeforeLast('.'); setTextColor(Color.WHITE); textSize = 16f
                typeface = Typeface.DEFAULT_BOLD; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(this@LibraryActivity).apply {
                text = Formatter.formatFileSize(this@LibraryActivity, v.size) + "  \u00B7  " +
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(v.modified))
                setTextColor(0xFF9A9A9A.toInt()); textSize = 12f
            })
            row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            return row
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            val i = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val e = if (Dev.isTv(this)) dp(32) else 0
            col.setPadding(i.left + e, i.top + e, i.right + e, i.bottom + e); ins
        }
        head = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 24f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(20), dp(18), dp(20), dp(10)); text = "Library"
        }
        col.addView(head, MATCH, WRAP)
        val bar = LinearLayout(this).apply { setPadding(dp(14), 0, dp(14), dp(8)) }
        bar.addView(android.widget.Button(this).apply { text = "Paste link"; setOnClickListener { pasteLink() } })
        cancelBtn = android.widget.Button(this).apply { setOnClickListener { cancelDialog() } }
        bar.addView(cancelBtn)
        col.addView(bar, MATCH, WRAP)
        list = ListView(this).apply {
            divider = null; dividerHeight = dp(10); setPadding(dp(14), dp(4), dp(14), dp(14)); clipToPadding = false
            itemsCanFocus = true; adapter = this@LibraryActivity.adapter; selector = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        }
        col.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        empty = TextView(this).apply {
            setTextColor(0xFF9A9A9A.toInt()); textSize = 15f; gravity = Gravity.CENTER; visibility = View.GONE
            text = "No videos yet.\nDownloaded videos appear here."
        }
        root.addView(col, MATCH, MATCH)
        root.addView(empty, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        setContentView(root)
        val perms = if (android.os.Build.VERSION.SDK_INT >= 33)
            arrayOf("android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO")
        else arrayOf("android.permission.READ_EXTERNAL_STORAGE")
        if (perms.any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED })
            requestPermissions(perms, 1)
    }

    private lateinit var cancelBtn: android.widget.Button
    private var seen = 0
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            cancelBtn.visibility = if (DL.active) View.VISIBLE else View.GONE
            cancelBtn.text = "Cancel download (${DL.pct}%)"
            if (seen != DL.doneSeq) { seen = DL.doneSeq; reload() }
            h.postDelayed(this, 1000)
        }
    }

    override fun onResume() { super.onResume(); seen = DL.doneSeq; reload(); h.post(tick) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) {
        super.onRequestPermissionsResult(r, p, g); reload()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun cancelDialog() {
        fun send(a: String) { startService(Intent(this, DownloadService::class.java).setAction(a)) }
        AlertDialog.Builder(this).setTitle("Cancel download?").setMessage(DL.title)
            .setPositiveButton("Cancel this") { _, _ -> send("cancel") }
            .setNeutralButton("Cancel all") { _, _ -> send("cancelAll") }
            .setNegativeButton("Keep", null).show()
    }

    private fun pasteLink() {
        val et = android.widget.EditText(this).apply { hint = "YouTube, Facebook or Instagram link"; setSingleLine(true) }
        val clip = getSystemService(android.content.ClipboardManager::class.java).primaryClip
        et.setText(clip?.getItemAt(0)?.text ?: "")
        AlertDialog.Builder(this).setTitle("Download a link").setView(et)
            .setPositiveButton("Download") { _, _ ->
                toast(Dl.enqueue(this, et.text.toString().trim()) ?: "Added to download queue")
            }.setNegativeButton("Close", null).show()
    }

    private fun options(v: Library.Item) {
        val names = if (Dev.isTv(this)) arrayOf("Delete") else arrayOf("Save to Gallery", "Delete")
        AlertDialog.Builder(this).setTitle(v.name).setItems(names) { _, i ->
            if (names[i] == "Delete") confirmDelete(v) else toGallery(v)
        }.show()
    }

    /** Phone only: copies the video from the card into the phone's own gallery. */
    private fun toGallery(v: Library.Item) {
        if (android.os.Build.VERSION.SDK_INT < 29) { toast("Needs Android 10 or newer"); return }
        toast("Saving to Gallery...")
        val app = applicationContext
        Thread {
            val cr = app.contentResolver
            var dest: android.net.Uri? = null
            val msg = try {
                val audio = v.name.endsWith(".m4a", true)
                val M = android.provider.MediaStore.MediaColumns.DISPLAY_NAME
                val values = android.content.ContentValues().apply {
                    put(M, v.name)
                    put("mime_type", if (audio) "audio/mp4" else "video/mp4")
                    put("relative_path", if (audio) "Music/AdvancePlay" else "Movies/AdvancePlay")
                    put("is_pending", 1)
                }
                val vol = android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
                val coll = if (audio) android.provider.MediaStore.Audio.Media.getContentUri(vol)
                           else android.provider.MediaStore.Video.Media.getContentUri(vol)
                dest = cr.insert(coll, values) ?: throw java.io.IOException("could not create file")
                cr.openInputStream(v.uri)!!.use { i -> cr.openOutputStream(dest!!)!!.use { o -> i.copyTo(o, 1 shl 20) } }
                cr.update(dest!!, android.content.ContentValues().apply { put("is_pending", 0) }, null, null)
                "Saved to Gallery"
            } catch (e: Exception) {
                dest?.let { runCatching { cr.delete(it, null, null) } }
                "Could not save: ${e.message}"
            }
            runOnUiThread { toast(msg) }
        }.start()
    }

    private fun reload() {
        Thread {
            val l = try { Library.list(this) } catch (e: Exception) { emptyList() }
            runOnUiThread {
                items.clear(); items.addAll(l); adapter.notifyDataSetChanged()
                if (l.isNotEmpty() && currentFocus == null) list.post { list.getChildAt(0)?.requestFocus() }
                val total = l.sumOf { it.size }
                head.text = "Library  \u00B7  ${l.size} video" + (if (l.size == 1) "" else "s") +
                    (if (l.isNotEmpty()) "  \u00B7  " + Formatter.formatFileSize(this, total) else "")
                empty.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE
            }
        }.start()
    }

    private fun confirmDelete(v: Library.Item) {
        AlertDialog.Builder(this).setTitle("Delete this video?").setMessage(v.name)
            .setPositiveButton("Delete") { _, _ ->
                Thread {
                    val media = Prefs.media(this) != null      // USB drive (MediaStore) mode
                    var problem: String? = null
                    try {
                        if (v.uri.scheme == "file") File(v.uri.path!!).delete()
                        else if (media) {
                            // MediaStore mode: delete the row, Android deletes the file on the USB too
                            if (contentResolver.delete(v.uri, null, null) <= 0) problem = "Could not delete this video"
                        }
                        else DocumentsContract.deleteDocument(contentResolver, v.uri)
                    } catch (e: SecurityException) {
                        // includes RecoverableSecurityException: Android did not allow us to delete a file we did not create
                        if (media) problem = "Android did not allow deleting this video"
                    } catch (e: Exception) {
                        if (media) problem = "Could not delete: " + (e.message ?: e.javaClass.simpleName).take(80)
                    }
                    val msg: String? = problem
                    runOnUiThread {
                        if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        reload()
                    }
                }.start()
            }.setNegativeButton("Cancel", null).show()
    }
}
