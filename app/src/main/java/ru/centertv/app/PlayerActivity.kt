package ru.centertv.app

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.launch
import ru.centertv.app.data.Channel
import ru.centertv.app.data.ChannelRepository
import ru.centertv.app.data.ResolvedStream
import ru.centertv.app.data.StreamResolver
import ru.centertv.app.databinding.ActivityPlayerBinding
import ru.centertv.app.databinding.DialogInfoBinding
import ru.centertv.app.databinding.DialogQualityBinding

class PlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlayerBinding
    private lateinit var channel: Channel

    private val resolver = StreamResolver()
    private val handler = Handler(Looper.getMainLooper())

    private var exoPlayer: ExoPlayer? = null
    private var channelIndex = 0
    private var playbackToken = 0
    private var sourceIndex = 0
    private var playerReady = false
    private var panelVisible = true
    private var selectedHeight: Int? = null

    private val hidePanelRunnable = Runnable { hideInfoPanel() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val found = ChannelRepository.find(intent.getStringExtra(EXTRA_CHANNEL_ID))
        if (found == null) {
            finish()
            return
        }
        channel = found
        channelIndex = ChannelRepository.channels
            .indexOfFirst { it.id == found.id }
            .coerceAtLeast(0)

        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        goFullscreen()

        binding.tvChannelName.text = channel.name.uppercase()
        binding.tvProgram.text = channel.nowPlaying
        binding.playerRoot.isFocusable = true
        binding.playerRoot.setOnClickListener { showInfoPanel() }
        binding.playerRoot.requestFocus()

        binding.btnMenu.setOnClickListener { finishPlayer() }
        binding.btnInfo.setOnClickListener { showInfoDialog() }
        binding.btnQuality.setOnClickListener { showQualityDialog() }
        binding.btnRetry.setOnClickListener { startPlayback() }

        binding.btnMenu.setOnFocusChangeListener { view, focused -> onControlFocus(view, focused) }
        binding.btnInfo.setOnFocusChangeListener { view, focused -> onControlFocus(view, focused) }
        binding.btnQuality.setOnFocusChangeListener { view, focused ->
            onControlFocus(view, focused)
        }

        showInfoPanel(withTimer = false)
        startPlayback()
    }

    override fun onBackPressed() {
        finishPlayer()
    }

    override fun onDestroy() {
        handler.removeCallbacks(hidePanelRunnable)
        releasePlayer()
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        exoPlayer?.pause()
    }

    override fun onResume() {
        super.onResume()
        if (playerReady) exoPlayer?.play()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finishPlayer()
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                switchChannel(1)
                return true
            }

            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_PAGE_UP -> {
                switchChannel(-1)
                return true
            }

            KeyEvent.KEYCODE_INFO -> {
                if (panelVisible) hideInfoPanel() else showInfoPanel()
                return true
            }

            KeyEvent.KEYCODE_MENU -> {
                finishPlayer()
                return true
            }

            KeyEvent.KEYCODE_SETTINGS -> {
                if (exoPlayer != null) showQualityDialog()
                return true
            }

            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayback()
                return true
            }
        }

        val numberIndex = channelIndexForNumber(keyCode)
        if (numberIndex != null) {
            if (numberIndex in ChannelRepository.channels.indices &&
                numberIndex != channelIndex
            ) {
                setChannel(numberIndex)
            }
            return true
        }

        val navigationKey = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

        if (!panelVisible && navigationKey) {
            showInfoPanel()
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun channelIndexForNumber(keyCode: Int): Int? = when (keyCode) {
        in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_1
        KeyEvent.KEYCODE_0 -> 9
        else -> null
    }

    private fun switchChannel(delta: Int) {
        val count = ChannelRepository.channels.size
        if (count < 2) return

        var next = (channelIndex + delta) % count
        if (next < 0) next += count
        if (next != channelIndex) setChannel(next)
    }

    private fun setChannel(index: Int) {
        channelIndex = index
        channel = ChannelRepository.channels[index]
        selectedHeight = null

        binding.tvChannelName.text = channel.name.uppercase()
        binding.tvProgram.text = channel.nowPlaying
        binding.errorPanel.visibility = View.GONE

        updateQualityLabel()
        startPlayback()
        showInfoPanel()
    }

    private fun togglePlayback() {
        val player = exoPlayer ?: return
        if (!playerReady) return
        player.playWhenReady = !player.playWhenReady
        showInfoPanel()
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun startPlayback() {
        playbackToken++
        val token = playbackToken

        releasePlayer()
        binding.errorPanel.visibility = View.GONE
        binding.loading.visibility = View.VISIBLE
        playerReady = false
        sourceIndex = 0
        resolveAndPrepare(token)
    }

    private fun resolveAndPrepare(token: Int) {
        lifecycleScope.launch {
            try {
                val stream = resolver.resolve(channel, sourceIndex)
                if (token != playbackToken) return@launch
                preparePlayer(stream)
            } catch (error: Exception) {
                if (token == playbackToken) showError()
            }
        }
    }

    private fun preparePlayer(stream: ResolvedStream) {
        releasePlayer()

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(StreamResolver.USER_AGENT)
            .setDefaultRequestProperties(stream.headers)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 60_000, 2_500, 4_000)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()

        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        binding.loading.visibility = View.GONE
                        playerReady = true
                        updateQualityLabel()
                        if (panelVisible) scheduleHide()
                    }

                    Player.STATE_BUFFERING -> {
                        if (!playerReady) binding.loading.visibility = View.VISIBLE
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                tryNextSource()
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateQualityLabel()
            }
        })

        binding.playerView.player = player
        player.setMediaItem(MediaItem.fromUri(stream.url))
        player.prepare()
        player.playWhenReady = true
        exoPlayer = player
        sourceIndex = stream.sourceIndex
    }

    private fun tryNextSource() {
        val nextIndex = sourceIndex + 1
        if (nextIndex < channel.sources.size) {
            sourceIndex = nextIndex
            binding.loading.visibility = View.VISIBLE
            resolveAndPrepare(playbackToken)
        } else {
            showError()
        }
    }

    private fun showError() {
        releasePlayer()
        binding.loading.visibility = View.GONE
        binding.errorPanel.visibility = View.VISIBLE
        hideInfoPanel()
        binding.btnRetry.requestFocus()
    }

    private fun releasePlayer() {
        binding.playerView.player = null
        exoPlayer?.release()
        exoPlayer = null
    }

    private fun showInfoPanel(withTimer: Boolean = true) {
        panelVisible = true
        handler.removeCallbacks(hidePanelRunnable)

        binding.infoPanel.visibility = View.VISIBLE
        binding.rightScrim.visibility = View.VISIBLE
        binding.rail.visibility = View.VISIBLE

        binding.infoPanel.animate().translationX(0f).alpha(1f).setDuration(260L).start()
        binding.rightScrim.animate().alpha(1f).setDuration(260L).start()
        binding.rail.animate().alpha(1f).setDuration(200L).start()

        if (withTimer && playerReady) scheduleHide()
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hidePanelRunnable)
        handler.postDelayed(hidePanelRunnable, PANEL_VISIBLE_MS)
    }

    private fun hideInfoPanel() {
        if (!panelVisible) return
        panelVisible = false
        handler.removeCallbacks(hidePanelRunnable)

        val shift = binding.infoPanel.width.toFloat() + 140f * resources.displayMetrics.density

        binding.infoPanel.animate()
            .translationX(shift)
            .alpha(0f)
            .setDuration(420L)
            .withEndAction {
                if (!panelVisible) binding.infoPanel.visibility = View.INVISIBLE
            }
            .start()

        binding.rightScrim.animate().alpha(0f).setDuration(420L).start()
        binding.rail.animate().alpha(0f).setDuration(300L).withEndAction {
            if (!panelVisible) binding.rail.visibility = View.INVISIBLE
        }.start()

        binding.playerRoot.requestFocus()
    }

    private fun onControlFocus(view: View, focused: Boolean) {
        val color = if (focused) Color.BLACK else Color.WHITE
        if (view is android.widget.ImageButton) {
            view.imageTintList = ColorStateList.valueOf(color)
        }
        view.scaleX = if (focused) 1.08f else 1f
        view.scaleY = if (focused) 1.08f else 1f

        if (focused) {
            handler.removeCallbacks(hidePanelRunnable)
        } else if (playerReady && panelVisible) {
            scheduleHide()
        }
    }

    private fun showInfoDialog() {
        val dialog = Dialog(this, R.style.Theme_CenterTV_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogInfoBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.7f)

        dialogBinding.infoVersion.text =
            getString(R.string.info_version, BuildConfig.VERSION_NAME)

        dialogBinding.btnClose.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener { dialogBinding.btnClose.requestFocus() }
        dialog.show()
        applyDialogSize(dialog)
    }

    private fun showQualityDialog() {
        val dialog = Dialog(this, R.style.Theme_CenterTV_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogQualityBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.7f)

        val heights = videoHeights()
        val options = listOf<Int?>(null) + heights
        var firstButton: Button? = null

        options.forEachIndexed { index, height ->
            val button = layoutInflater
                .inflate(R.layout.item_quality_option, dialogBinding.qualityOptions, false) as Button

            val label = height?.let { "${it}p" } ?: getString(R.string.quality_auto)
            button.text = if (height == selectedHeight) "$label  •" else label
            button.setOnClickListener {
                applyQuality(height)
                dialog.dismiss()
            }

            dialogBinding.qualityOptions.addView(button)
            if (index == 0) firstButton = button
        }

        dialogBinding.btnQualityClose.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener { firstButton?.requestFocus() }
        dialog.show()
        applyDialogSize(dialog)
    }

    private fun applyDialogSize(dialog: Dialog) {
        val density = resources.displayMetrics.density
        val width = (resources.displayMetrics.widthPixels * 0.52f).toInt()
            .coerceIn((320f * density).toInt(), (560f * density).toInt())
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun applyQuality(height: Int?) {
        selectedHeight = height
        val player = exoPlayer ?: return

        val parameters = player.trackSelectionParameters.buildUpon().apply {
            if (height == null) {
                setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                setMaxVideoBitrate(Int.MAX_VALUE)
            } else {
                setMaxVideoSize(height * 16 / 9, height)
                setMaxVideoBitrate(Int.MAX_VALUE)
            }
        }.build()

        player.trackSelectionParameters = parameters
        updateQualityLabel()
        showInfoPanel()
    }

    private fun videoHeights(): List<Int> {
        val tracks = exoPlayer?.currentTracks ?: return emptyList()
        val heights = mutableListOf<Int>()

        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (trackIndex in 0 until group.length) {
                val height = group.getTrackFormat(trackIndex).height
                if (height > 0) heights += height
            }
        }

        return heights.distinct().sortedDescending()
    }

    private fun updateQualityLabel() {
        val quality = selectedHeight?.let { "${it}p" } ?: getString(R.string.quality_auto)
        binding.btnQuality.text = "${getString(R.string.quality)} · $quality"
    }

    private fun finishPlayer() {
        finish()
        overridePendingTransition(0, R.anim.player_exit)
    }

    companion object {
        const val EXTRA_CHANNEL_ID = "channel_id"
        private const val PANEL_VISIBLE_MS = 4_000L
    }
}
