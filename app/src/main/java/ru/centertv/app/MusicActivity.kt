package ru.centertv.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.palette.graphics.Palette
import ru.centertv.app.connect.RemoteTrack
import ru.centertv.app.connect.TvConnection
import ru.centertv.app.connect.TvConnectionHolder
import ru.centertv.app.databinding.ActivityMusicBinding
import java.io.File

class MusicActivity : AppCompatActivity(), TvConnection.Listener {

    companion object {
        @Volatile
        var isOpen: Boolean = false
            private set
    }

    private lateinit var binding: ActivityMusicBinding
    private lateinit var connection: TvConnection

    private var player: MediaPlayer? = null
    private var index = 0
    private var awaitingId: String? = null
    private var currentTrack: RemoteTrack? = null
    private var pulseEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMusicBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        goFullscreen()

        connection = TvConnectionHolder.get(this)
        connection.addListener(this)
        pulseEnabled = ThemePrefs.isArtPulseEnabled(this)

        binding.musicEqualizer.onLevel = { level ->
            if (pulseEnabled) {
                val scale = 1f + level * 0.045f
                binding.musicArtwork.scaleX = scale
                binding.musicArtwork.scaleY = scale
            } else {
                binding.musicArtwork.scaleX = 1f
                binding.musicArtwork.scaleY = 1f
            }
        }

        binding.btnMusicClose.setOnClickListener { closeMusic() }
        binding.btnMusicStop.setOnClickListener { closeMusic() }
        binding.btnMusicPrev.setOnClickListener { playIndex(index - 1) }
        binding.btnMusicNext.setOnClickListener { playIndex(index + 1) }

        val tracks = connection.tracks
        if (tracks.isEmpty()) {
            finish()
            return
        }

        index = connection.currentIndex.coerceIn(0, tracks.size - 1)
        playIndex(index)
    }

    override fun onStart() {
        super.onStart()
        isOpen = true
    }

    override fun onStop() {
        isOpen = false
        super.onStop()
    }

    override fun onDestroy() {
        isOpen = false
        connection.removeListener(this)
        binding.musicEqualizer.stop()
        releasePlayer()
        super.onDestroy()
    }

    override fun onBackPressed() {
        closeMusic()
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun playIndex(position: Int) {
        val tracks = connection.tracks
        if (tracks.isEmpty()) {
            closeMusic()
            return
        }

        index = ((position % tracks.size) + tracks.size) % tracks.size
        val track = tracks[index]
        currentTrack = track
        awaitingId = track.id

        binding.musicProgress.visibility = View.VISIBLE
        binding.musicTitle.text = track.title
        binding.musicArtist.text = track.artist.ifEmpty {
            getString(R.string.music_unknown_artist)
        }
        binding.musicArtwork.scaleX = 1f
        binding.musicArtwork.scaleY = 1f
        setArtwork(decodeArtwork(track.artwork))

        connection.setPlaylist(tracks, index)
        connection.requestTrack(track.id)
        connection.sendState("music", track.id, track.title, false)
    }

    private fun setArtwork(bitmap: Bitmap?) {
        if (bitmap != null) {
            val rounded = RoundedBitmapDrawableFactory.create(resources, bitmap)
            rounded.cornerRadius = 28f * resources.displayMetrics.density
            rounded.setAntiAlias(true)
            binding.musicArtwork.setImageDrawable(rounded)
            binding.musicArtwork.background = null
            binding.musicArtworkPlaceholder.visibility = View.GONE
            applyGradient(bitmap)
        } else {
            binding.musicArtwork.setImageDrawable(null)
            binding.musicArtwork.background =
                ContextCompat.getDrawable(this, R.drawable.bg_artwork_placeholder)
            binding.musicArtworkPlaceholder.visibility = View.VISIBLE
            applyFallbackGradient()
        }
    }

    private fun decodeArtwork(encoded: String?): Bitmap? {
        if (encoded.isNullOrEmpty()) return null
        return try {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            val maxSide = maxOf(options.outWidth, options.outHeight)
            var sample = 1
            while (maxSide / sample > 1024) sample *= 2
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
        } catch (ignored: Exception) {
            null
        }
    }

    private fun applyGradient(bitmap: Bitmap) {
        val fallback = Color.parseColor("#2A2D36")
        Palette.from(bitmap)
            .maximumColorCount(24)
            .generate { palette ->
                if (isFinishing || isDestroyed) return@generate
                val vibrant = palette?.getVibrantColor(fallback) ?: fallback
                val muted = palette?.getMutedColor(fallback) ?: fallback
                val dark = palette?.getDarkVibrantColor(fallback) ?: fallback
                val top = blend(vibrant, Color.BLACK, 0.32f)
                val middle = blend(muted, Color.BLACK, 0.58f)
                val bottom = blend(dark, Color.BLACK, 0.82f)
                binding.musicBackground.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(top, middle, bottom)
                )
                window.decorView.setBackgroundColor(bottom)
            }
    }

    private fun applyFallbackGradient() {
        binding.musicBackground.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#2A2D36"),
                Color.parseColor("#171A20"),
                Color.parseColor("#0B0C0F")
            )
        )
    }

    private fun blend(color: Int, target: Int, amount: Float): Int {
        val r = (Color.red(color) * (1f - amount) + Color.red(target) * amount).toInt()
        val g = (Color.green(color) * (1f - amount) + Color.green(target) * amount).toInt()
        val b = (Color.blue(color) * (1f - amount) + Color.blue(target) * amount).toInt()
        return Color.rgb(r, g, b)
    }

    private fun playFile(file: File) {
        releasePlayer()
        val mediaPlayer = MediaPlayer()
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mediaPlayer.setDataSource(file.absolutePath)
            mediaPlayer.setOnPreparedListener { prepared ->
                binding.musicProgress.visibility = View.GONE
                prepared.start()
                binding.musicEqualizer.start()
                currentTrack?.let { track ->
                    connection.sendState("music", track.id, track.title, true)
                }
            }
            mediaPlayer.setOnCompletionListener {
                playIndex(index + 1)
            }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                binding.musicProgress.visibility = View.GONE
                Toast.makeText(this, R.string.music_error, Toast.LENGTH_SHORT).show()
                true
            }
            player = mediaPlayer
            mediaPlayer.prepareAsync()
        } catch (error: Exception) {
            binding.musicProgress.visibility = View.GONE
            Toast.makeText(this, R.string.music_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun releasePlayer() {
        val current = player
        player = null
        if (current != null) {
            try {
                current.stop()
            } catch (ignored: Exception) {
            }
            try {
                current.release()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun closeMusic() {
        connection.sendState("idle")
        releasePlayer()
        finish()
        overridePendingTransition(R.anim.slide_out_right, R.anim.hold)
    }

    override fun onTrackFile(trackId: String, file: File) {
        if (isFinishing || isDestroyed) return
        if (awaitingId != trackId) return
        awaitingId = null
        playFile(file)
    }

    override fun onPlaylist(tracks: List<RemoteTrack>, index: Int) {
        if (tracks.isEmpty()) {
            closeMusic()
            return
        }
        playIndex(index)
    }

    override fun onDisconnected() {
        binding.musicProgress.visibility = View.GONE
        Toast.makeText(this, R.string.music_connection_lost, Toast.LENGTH_LONG).show()
    }

    override fun onVideo(url: String) {
        if (isFinishing || isDestroyed || url.isEmpty()) return
        releasePlayer()
        startActivity(Intent(this, VideoActivity::class.java))
        finish()
        overridePendingTransition(R.anim.slide_in_right, R.anim.hold)
    }
}
