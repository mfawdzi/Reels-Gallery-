package id.galerireels

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

data class Video(val uri: Uri, val name: String)

/** Satu ExoPlayer dipakai bergantian oleh halaman yang sedang tampil: hemat memori di HP murah. */
class VideoAdapter : RecyclerView.Adapter<VideoAdapter.VH>() {
    var items: List<Video> = emptyList()
    var player: ExoPlayer? = null
    var currentIndex = 0

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val playerView: PlayerView = v.findViewById(R.id.player_view)
        val name: TextView = v.findViewById(R.id.name)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_video, parent, false))

    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: VH, position: Int) { holder.name.text = items[position].name }
    override fun onViewAttachedToWindow(holder: VH) { bind(holder) }
    override fun onViewDetachedFromWindow(holder: VH) { holder.playerView.player = null }

    private fun bind(h: VH) {
        h.playerView.player = if (h.bindingAdapterPosition == currentIndex) player else null
    }

    fun refresh(rv: RecyclerView) {
        for (i in 0 until rv.childCount) bind(rv.getChildViewHolder(rv.getChildAt(i)) as VH)
    }
}

class MainActivity : AppCompatActivity() {
    private lateinit var pager: ViewPager2
    private lateinit var rv: RecyclerView
    private lateinit var counter: TextView
    private lateinit var gate: View
    private lateinit var status: TextView
    private lateinit var grant: Button

    private val adapter = VideoAdapter()
    private var player: ExoPlayer? = null
    private var videos: List<Video> = emptyList()
    private var playingIndex = -1
    private var resumeIndex = 0
    private var resumeMs = 0L
    private var errorStreak = 0
    private var gateOpensSettings = false

    private val perm = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    private val askPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) loadVideos() else {
            gateOpensSettings = !shouldShowRequestPermissionRationale(perm)
            showGate("Izin ditolak. Tanpa izin ini aplikasi tidak bisa membaca video di galeri.",
                if (gateOpensSettings) "Buka pengaturan" else "Izinkan akses video")
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) errorStreak = 0
            if (state == Player.STATE_ENDED) goNext()
        }
        override fun onPlayerError(error: PlaybackException) {
            errorStreak++
            if (errorStreak >= videos.size) {
                Toast.makeText(this@MainActivity,
                    "Video tidak bisa diputar (${error.errorCodeName}).", Toast.LENGTH_LONG).show()
                return
            }
            Toast.makeText(this@MainActivity,
                "Video dilewati, tidak bisa diputar (${error.errorCodeName}).", Toast.LENGTH_SHORT).show()
            goNext()
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        pager = findViewById(R.id.pager)
        counter = findViewById(R.id.counter)
        gate = findViewById(R.id.gate)
        status = findViewById(R.id.status)
        grant = findViewById(R.id.grant)

        pager.orientation = ViewPager2.ORIENTATION_VERTICAL
        pager.adapter = adapter
        rv = pager.getChildAt(0) as RecyclerView
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { if (position != playingIndex) playIndex(position) }
        })
        grant.setOnClickListener {
            if (gateOpensSettings)
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            else askPerm.launch(perm)
        }
    }

    override fun onStart() {
        super.onStart()
        player = ExoPlayer.Builder(this).build().also { it.addListener(listener); adapter.player = it }
        playingIndex = -1
        if (hasPerm()) loadVideos()
        else { gateOpensSettings = false; showGate("Izinkan aplikasi membaca video di galeri supaya langsung tampil di sini.", "Izinkan akses video") }
    }

    override fun onStop() {
        player?.let {
            resumeIndex = playingIndex.coerceAtLeast(0)
            resumeMs = it.currentPosition
            adapter.player = null
            adapter.refresh(rv)
            it.release()
        }
        player = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    private fun hasPerm() = ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED

    private fun showGate(message: String, buttonLabel: String?) {
        gate.visibility = View.VISIBLE
        counter.visibility = View.GONE
        status.text = message
        grant.visibility = if (buttonLabel == null) View.GONE else View.VISIBLE
        grant.text = buttonLabel
    }

    private fun loadVideos() {
        Thread {
            try {
                val list = queryVideos()
                runOnUiThread { if (!isFinishing) applyVideos(list) }
            } catch (e: Exception) {
                runOnUiThread { showGate("Gagal membaca galeri: ${e.javaClass.simpleName}. Coba buka ulang aplikasi.", null) }
            }
        }.start()
    }

    private fun queryVideos(): List<Video> {
        val col = if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME)
        val out = ArrayList<Video>()
        contentResolver.query(col, proj, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            while (c.moveToNext()) out.add(Video(ContentUris.withAppendedId(col, c.getLong(idCol)), c.getString(nameCol) ?: "Video"))
        }
        return out
    }

    private fun applyVideos(list: List<Video>) {
        if (player == null) return
        videos = list
        if (list.isEmpty()) { showGate("Tidak ada video di galeri HP ini.", null); return }
        gate.visibility = View.GONE
        counter.visibility = View.VISIBLE
        adapter.items = list
        adapter.notifyDataSetChanged()
        val idx = resumeIndex.coerceIn(0, list.lastIndex)
        pager.setCurrentItem(idx, false)
        playIndex(idx, resumeMs)
        resumeMs = 0
    }

    private fun playIndex(i: Int, startMs: Long = 0) {
        val p = player ?: return
        if (i !in videos.indices) return
        playingIndex = i
        adapter.currentIndex = i
        adapter.refresh(rv)
        counter.text = "${i + 1} / ${videos.size}"
        p.setMediaItem(MediaItem.fromUri(videos[i].uri), startMs)
        p.prepare()
        p.playWhenReady = true
    }

    private fun goNext() {
        val next = playingIndex + 1
        when {
            next < videos.size -> pager.setCurrentItem(next, true)
            playingIndex > 0 -> {
                Toast.makeText(this, "Kembali ke video pertama.", Toast.LENGTH_SHORT).show()
                pager.setCurrentItem(0, false)
            }
            else -> { player?.seekTo(0); player?.play() }
        }
    }
}
