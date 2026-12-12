package ru.centertv.app

import android.app.ActivityOptions
import android.app.Dialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import kotlinx.coroutines.launch
import ru.centertv.app.data.Channel
import ru.centertv.app.data.ChannelRepository
import ru.centertv.app.databinding.ActivityMainBinding
import ru.centertv.app.databinding.DialogWhatsNewBinding
import ru.centertv.app.ui.ChannelAdapter
import ru.centertv.app.update.ApkInstaller
import ru.centertv.app.update.UpdateChecker
import ru.centertv.app.update.UpdateInfo

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private var updateInfo: UpdateInfo? = null
    private var downloadId: Long = -1L
    private var downloadInProgress = false

    private val updateBanner: View by lazy { findViewById(R.id.updateBanner) }
    private val updateProgress: View by lazy { findViewById(R.id.updateProgress) }
    private val updateStatus: TextView by lazy { findViewById(R.id.updateStatus) }
    private val btnInstall: Button by lazy { findViewById(R.id.btnInstall) }
    private val btnLater: Button by lazy { findViewById(R.id.btnLater) }

    private val prefs by lazy {
        getSharedPreferences("centertv", Context.MODE_PRIVATE)
    }

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (id == downloadId) {
                handleDownloadFinished(id)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        goFullscreen()
        setupGrid()
        setupUpdateBanner()

        binding.versionLabel.text = "v${BuildConfig.VERSION_NAME}"
        checkForUpdates()
        maybeShowWhatsNew()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            downloadReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        checkPendingDownload()
    }

    override fun onStop() {
        try {
            unregisterReceiver(downloadReceiver)
        } catch (ignored: IllegalArgumentException) {
        }
        super.onStop()
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun setupGrid() {
        val density = resources.displayMetrics.density
        val screenWidthPx = resources.displayMetrics.widthPixels
        val screenWidthDp = screenWidthPx / density
        val spanCount = if (screenWidthDp >= 640f) 4 else 2

        val outerPadding = (38f * density * 2).toInt()
        val itemPadding = (10f * density * 2).toInt()
        val tileWidth = (screenWidthPx - outerPadding) / spanCount - itemPadding
        val tileHeight = (tileWidth * 9f / 16f).toInt()

        val adapter = ChannelAdapter(
            channels = ChannelRepository.channels,
            tileHeight = tileHeight
        ) { channel, view -> openChannel(channel, view) }

        binding.channelGrid.layoutManager = GridLayoutManager(this, spanCount)
        binding.channelGrid.adapter = adapter
        binding.channelGrid.itemAnimator = null
        binding.channelGrid.setHasFixedSize(true)

        binding.channelGrid.post {
            val first = (binding.channelGrid.layoutManager as? GridLayoutManager)
                ?.findViewByPosition(0)
            if (first != null) first.requestFocus() else binding.channelGrid.requestFocus()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val index = channelIndexForKey(keyCode)
        if (index != null && index in ChannelRepository.channels.indices) {
            val view = (binding.channelGrid.layoutManager as? GridLayoutManager)
                ?.findViewByPosition(index) ?: binding.channelGrid
            openChannel(ChannelRepository.channels[index], view)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun channelIndexForKey(keyCode: Int): Int? = when (keyCode) {
        in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_1
        KeyEvent.KEYCODE_0 -> 9
        else -> null
    }

    private fun openChannel(channel: Channel, view: View) {
        val options = ActivityOptions
            .makeScaleUpAnimation(view, 0, 0, view.width, view.height)
            .toBundle()

        val intent = Intent(this, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_CHANNEL_ID, channel.id)

        startActivity(intent, options)
    }

    private fun maybeShowWhatsNew() {
        if (prefs.getString(KEY_WHATS_NEW_VERSION, null) == BuildConfig.VERSION_NAME) return

        prefs.edit().putString(KEY_WHATS_NEW_VERSION, BuildConfig.VERSION_NAME).apply()
        showWhatsNewDialog()
    }

    private fun showWhatsNewDialog() {
        val dialog = Dialog(this, R.style.Theme_CenterTV_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogWhatsNewBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.7f)

        dialogBinding.btnWhatsNewOk.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener { dialogBinding.btnWhatsNewOk.requestFocus() }
        dialog.show()

        val density = resources.displayMetrics.density
        val width = (resources.displayMetrics.widthPixels * 0.46f).toInt()
            .coerceIn((320f * density).toInt(), (720f * density).toInt())
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun setupUpdateBanner() {
        btnLater.setOnClickListener {
            updateInfo?.let {
                prefs.edit().putString(KEY_SKIPPED_VERSION, it.version).apply()
            }
            hideBanner()
        }

        btnInstall.setOnClickListener {
            val info = updateInfo ?: return@setOnClickListener
            if (downloadInProgress) return@setOnClickListener

            if (ApkInstaller.cachedApk(this).exists()) {
                ApkInstaller.install(this)
                return@setOnClickListener
            }

            startDownload(info)
        }
    }

    private fun checkForUpdates() {
        lifecycleScope.launch {
            val info = UpdateChecker.check(BuildConfig.VERSION_NAME) ?: return@launch
            if (prefs.getString(KEY_SKIPPED_VERSION, null) == info.version) return@launch

            updateInfo = info
            showBanner()
        }
    }

    private fun showBanner() {
        updateBanner.visibility = View.VISIBLE
        updateBanner.alpha = 0f
        updateBanner.translationY = -32f
        updateBanner.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(280L)
            .start()
    }

    private fun hideBanner() {
        updateBanner.animate()
            .alpha(0f)
            .translationY(-32f)
            .setDuration(200L)
            .withEndAction { updateBanner.visibility = View.GONE }
            .start()
    }

    private fun startDownload(info: UpdateInfo) {
        downloadInProgress = true
        btnInstall.isEnabled = false
        updateProgress.visibility = View.VISIBLE
        updateStatus.text = getString(R.string.update_downloading)
        updateStatus.visibility = View.VISIBLE

        try {
            downloadId = ApkInstaller.enqueue(this, info.apkUrl)
        } catch (error: Exception) {
            resetDownloadState()
            Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun checkPendingDownload() {
        if (!downloadInProgress || downloadId == -1L) return

        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
            if (cursor != null && cursor.moveToFirst()) {
                val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val status = if (statusIndex >= 0) cursor.getInt(statusIndex) else -1
                if (status == DownloadManager.STATUS_SUCCESSFUL ||
                    status == DownloadManager.STATUS_FAILED
                ) {
                    handleDownloadFinished(downloadId)
                }
            }
        }
    }

    private fun handleDownloadFinished(id: Long) {
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(id)

        manager.query(query).use { cursor ->
            if (cursor != null && cursor.moveToFirst()) {
                val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val status = if (statusIndex >= 0) cursor.getInt(statusIndex) else -1

                resetDownloadState()

                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    if (ApkInstaller.canInstall(this)) {
                        ApkInstaller.install(this)
                    } else {
                        Toast.makeText(
                            this,
                            R.string.update_install_permission,
                            Toast.LENGTH_LONG
                        ).show()
                        ApkInstaller.openInstallPermissionSettings(this)
                    }
                } else {
                    Toast.makeText(this, R.string.update_download_failed, Toast.LENGTH_LONG).show()
                }
            } else {
                resetDownloadState()
            }
        }
    }

    private fun resetDownloadState() {
        downloadInProgress = false
        btnInstall.isEnabled = true
        updateProgress.visibility = View.GONE
        updateStatus.visibility = View.GONE
    }

    private companion object {
        const val KEY_SKIPPED_VERSION = "skipped_update_version"
        const val KEY_WHATS_NEW_VERSION = "whats_new_version"
    }
}
