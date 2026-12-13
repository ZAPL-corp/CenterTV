package ru.centertv.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import ru.centertv.app.connect.RemoteTrack
import ru.centertv.app.connect.TvConnection
import ru.centertv.app.connect.TvConnectionHolder
import ru.centertv.app.connect.YouTube
import ru.centertv.app.databinding.ActivityVideoBinding

class VideoActivity : AppCompatActivity(), TvConnection.Listener {

    companion object {
        @Volatile
        var isOpen: Boolean = false
            private set
    }

    private lateinit var binding: ActivityVideoBinding
    private lateinit var connection: TvConnection
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        goFullscreen()

        connection = TvConnectionHolder.get(this)
        connection.addListener(this)

        binding.btnVideoClose.setOnClickListener { closeVideo() }
        binding.videoError.setText(R.string.video_error)
        binding.videoContainer.descendantFocusability =
            android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS

        val web = try {
            WebView(this)
        } catch (error: Exception) {
            null
        }

        if (web == null) {
            showError()
            return
        }

        web.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        web.setBackgroundColor(Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            allowFileAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                binding.videoProgress.visibility = View.GONE
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) showError()
            }
        }
        binding.videoContainer.addView(web)
        webView = web
        binding.btnVideoClose.requestFocus()

        val initial = connection.lastVideoUrl
        if (initial.isEmpty()) {
            showError()
        } else {
            loadVideo(initial)
        }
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
        try {
            webView?.loadUrl("about:blank")
            webView?.destroy()
        } catch (ignored: Exception) {
        }
        webView = null
        super.onDestroy()
    }

    override fun onBackPressed() {
        closeVideo()
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun loadVideo(raw: String) {
        val web = webView
        if (web == null) {
            showError()
            return
        }
        val url = YouTube.embedUrl(raw) ?: raw
        binding.videoError.visibility = View.GONE
        binding.videoProgress.visibility = View.VISIBLE
        binding.videoContainer.visibility = View.VISIBLE
        binding.videoTitle.text = getString(R.string.video_from_phone)
        web.loadUrl(url)
    }

    private fun showError() {
        binding.videoProgress.visibility = View.GONE
        binding.videoContainer.visibility = View.INVISIBLE
        binding.videoError.visibility = View.VISIBLE
    }

    private fun closeVideo() {
        connection.sendState("idle")
        finish()
        overridePendingTransition(R.anim.slide_out_right, R.anim.hold)
    }

    override fun onPlaylist(tracks: List<RemoteTrack>, index: Int) {
        if (isFinishing || isDestroyed || tracks.isEmpty()) return
        startActivity(Intent(this, MusicActivity::class.java))
        finish()
        overridePendingTransition(R.anim.slide_in_right, R.anim.hold)
    }

    override fun onVideo(url: String) {
        if (isFinishing || isDestroyed) return
        if (url.isEmpty()) {
            closeVideo()
        } else {
            loadVideo(url)
        }
    }
}
