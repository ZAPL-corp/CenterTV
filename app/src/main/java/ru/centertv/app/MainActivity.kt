package ru.centertv.app

import android.app.ActivityOptions
import android.app.Dialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.centertv.app.connect.QrCode
import ru.centertv.app.connect.TvConnection
import ru.centertv.app.connect.TvConnectionHolder
import ru.centertv.app.data.Channel
import ru.centertv.app.data.ChannelRepository
import ru.centertv.app.databinding.ActivityMainBinding
import ru.centertv.app.databinding.DialogConnectBinding
import ru.centertv.app.databinding.DialogSettingsBinding
import ru.centertv.app.databinding.DialogWhatsNewBinding
import ru.centertv.app.ui.ChannelAdapter
import ru.centertv.app.update.ApkInstaller
import ru.centertv.app.update.UpdateChecker
import ru.centertv.app.update.UpdateInfo

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var connection: TvConnection

    private var my3 = false
    private var updateInfo: UpdateInfo? = null
    private var downloadId: Long = -1L
    private var downloadInProgress = false
    private var updateCheckJob: Job? = null
    private var lastUpdateCheckMs = 0L

    private var connectDialog: Dialog? = null
    private var connectBinding: DialogConnectBinding? = null

    private lateinit var yearReview: YearReviewView
    private val yearReviewCard: View by lazy { findViewById(R.id.yearReviewCard) }

    private val updateBanner: View by lazy { findViewById(R.id.updateBanner) }
    private val updateTitle: TextView by lazy { findViewById(R.id.updateTitle) }
    private val updateMessage: TextView by lazy { findViewById(R.id.updateMessage) }
    private val updateProgress: ProgressBar by lazy { findViewById(R.id.updateProgress) }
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

    private val tvListener = object : TvConnection.Listener {
        override fun onPlaylist(tracks: List<ru.centertv.app.connect.RemoteTrack>, index: Int) {
            if (isFinishing || isDestroyed) return
            if (!MusicActivity.isOpen) {
                startActivity(Intent(this@MainActivity, MusicActivity::class.java))
                overridePendingTransition(R.anim.slide_in_right, R.anim.hold)
            }
        }

        override fun onVideo(url: String) {
            if (isFinishing || isDestroyed || url.isEmpty()) return
            if (!VideoActivity.isOpen) {
                startActivity(Intent(this@MainActivity, VideoActivity::class.java))
                overridePendingTransition(R.anim.slide_in_right, R.anim.hold)
            }
        }

        override fun onPaired(phoneName: String) {
            if (connectDialog?.isShowing == true) showConnectSuccess()
        }

        override fun onDisconnected() {
            if (connectDialog?.isShowing == true) showConnectPairing()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        my3 = ThemePrefs.isMy3(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        connection = TvConnectionHolder.get(this)

        goFullscreen()
        applyTheme()
        setupGrid()
        setupUpdateBanner()
        setupYearReview()

        binding.versionLabel.text = "v${BuildConfig.VERSION_NAME}"
        binding.btnSettings.setOnClickListener { showSettingsDialog() }
        binding.btnPhone.setOnClickListener { showConnectDialog() }

        maybeShowWhatsNew()
    }

    override fun onStart() {
        super.onStart()
        connection.start()
        connection.addListener(tvListener)
        ContextCompat.registerReceiver(
            this,
            downloadReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        if (my3) binding.my3Background.setActive(true)
        checkPendingDownload()
        checkForUpdates()
    }

    override fun onPause() {
        binding.my3Background.setActive(false)
        super.onPause()
    }

    override fun onStop() {
        connection.removeListener(tvListener)
        try {
            unregisterReceiver(downloadReceiver)
        } catch (ignored: IllegalArgumentException) {
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) connection.stop()
        super.onDestroy()
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun applyTheme() {
        if (!my3) {
            binding.my3Background.visibility = View.GONE
            binding.my3Background.setActive(false)
            return
        }

        binding.root.setBackgroundColor(ContextCompat.getColor(this, R.color.my3_bg))
        binding.my3Background.visibility = View.VISIBLE
        binding.my3Background.setActive(true)

        binding.btnSettings.setBackgroundResource(R.drawable.bg_my3_circle)
        binding.btnPhone.setBackgroundResource(R.drawable.bg_my3_circle)
        binding.appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
        binding.appSubtitle.setTextColor(
            ContextCompat.getColor(this, R.color.my3_on_surface_variant)
        )
        binding.versionLabel.setTextColor(
            ContextCompat.getColor(this, R.color.my3_on_surface_variant)
        )

        val horizontal = dp(40)
        binding.channelGrid.setPadding(horizontal, dp(10), horizontal, dp(40))

        applyMy3Banner()
    }

    private fun applyMy3Banner() {
        val params = updateBanner.layoutParams as ViewGroup.MarginLayoutParams
        params.marginStart = dp(32)
        params.marginEnd = dp(32)
        params.topMargin = dp(14)
        params.bottomMargin = dp(4)
        updateBanner.layoutParams = params
        updateBanner.setPadding(dp(28), dp(18), dp(28), dp(18))
        updateBanner.setBackgroundResource(R.drawable.bg_my3_banner)

        val dark = ContextCompat.getColor(this, R.color.my3_on_banner)
        updateTitle.setTextColor(dark)
        updateMessage.setTextColor(dark)
        updateStatus.setTextColor(dark)
        updateProgress.indeterminateTintList = ColorStateList.valueOf(dark)

        btnInstall.setBackgroundResource(R.drawable.bg_my3_primary_button)
        btnInstall.setTextColor(Color.WHITE)
        btnLater.setBackgroundColor(Color.TRANSPARENT)
        btnLater.setTextColor(dark)
    }

    private fun setupYearReview() {
        val radius = dp(20).toFloat()
        yearReviewCard.clipToOutline = true
        yearReviewCard.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        yearReviewCard.setOnFocusChangeListener { view, hasFocus ->
            val scale = if (hasFocus) 1.03f else 1f
            view.animate().scaleX(scale).scaleY(scale).setDuration(160L).start()
        }

        yearReview = YearReviewView(this)
        yearReview.listener = object : YearReviewView.Listener {
            override fun onClosed() {
                yearReviewCard.requestFocus()
            }
        }
        (binding.root as ViewGroup).addView(
            yearReview,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        yearReviewCard.setOnClickListener { yearReview.open() }
    }

    private fun setupGrid() {
        val density = resources.displayMetrics.density
        val screenWidthPx = resources.displayMetrics.widthPixels
        val screenWidthDp = screenWidthPx / density
        val spanCount = if (screenWidthDp >= 640f) 4 else 2

        val sidePadding = if (my3) 40f else 38f
        val outerPadding = (sidePadding * density * 2).toInt()
        val itemPadding = (10f * density * 2).toInt()
        val tileWidth = (screenWidthPx - outerPadding) / spanCount - itemPadding
        val tileHeight = (tileWidth * 9f / 16f).toInt()

        val adapter = ChannelAdapter(
            channels = ChannelRepository.channels,
            tileHeight = tileHeight,
            my3 = my3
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::yearReview.isInitialized && yearReview.isShowing) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                yearReview.handleKey(event.keyCode)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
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

    private fun showConnectDialog() {
        if (connectDialog?.isShowing == true) {
            connectBinding?.btnConnectClose?.requestFocus()
            return
        }

        val dialog = Dialog(this, R.style.Theme_CenterTV_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogConnectBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.84f)

        connectDialog = dialog
        connectBinding = dialogBinding

        val listener = object : TvConnection.Listener {
            override fun onTvState(state: TvConnection.State) {
                updateConnectState(state)
            }

            override fun onPaired(phoneName: String) {
                showConnectSuccess()
            }

            override fun onDisconnected() {
                if (connectDialog?.isShowing == true) showConnectPairing()
            }
        }

        connection.addListener(listener)
        connection.start()

        dialogBinding.btnConnectClose.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnConnectOk.setOnClickListener { dialog.dismiss() }

        dialog.setOnDismissListener {
            connection.removeListener(listener)
            if (connectDialog === dialog) {
                connectDialog = null
                connectBinding = null
            }
        }

        dialog.setOnShowListener {
            if (connection.state().paired) {
                showConnectSuccess()
            } else {
                updateConnectState(connection.state())
                dialogBinding.btnConnectClose.requestFocus()
            }
        }

        dialog.show()

        val density = resources.displayMetrics.density
        val width = (resources.displayMetrics.widthPixels * 0.5f).toInt()
            .coerceIn((360f * density).toInt(), (640f * density).toInt())
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun updateConnectState(state: TvConnection.State) {
        val dialogBinding = connectBinding ?: return
        if (state.paired) {
            showConnectSuccess()
            return
        }

        if (state.listening && state.port > 0) {
            dialogBinding.connectStatus.text = getString(R.string.connect_waiting)
            dialogBinding.connectDetails.text =
                getString(R.string.connect_details, state.ip, state.port, state.token)
            dialogBinding.connectQr.setImageBitmap(
                QrCode.make(QrCode.pairingUri(connection), 640)
            )
        } else {
            dialogBinding.connectStatus.text = getString(R.string.connect_preparing)
            dialogBinding.connectDetails.text = ""
        }
    }

    private fun showConnectSuccess() {
        val dialogBinding = connectBinding ?: return
        if (dialogBinding.connectSuccess.visibility == View.VISIBLE) return

        dialogBinding.connectSuccess.visibility = View.VISIBLE
        dialogBinding.connectSuccess.alpha = 0f
        dialogBinding.connectSuccess.animate()
            .alpha(1f)
            .setDuration(300L)
            .start()
        dialogBinding.connectPairing.animate()
            .alpha(0f)
            .setDuration(220L)
            .withEndAction {
                if (connectBinding === dialogBinding) {
                    dialogBinding.connectPairing.visibility = View.GONE
                }
            }
            .start()
        dialogBinding.btnConnectOk.requestFocus()
    }

    private fun showConnectPairing() {
        val dialogBinding = connectBinding ?: return
        if (dialogBinding.connectPairing.visibility == View.VISIBLE) return

        dialogBinding.connectPairing.visibility = View.VISIBLE
        dialogBinding.connectPairing.alpha = 0f
        dialogBinding.connectPairing.animate()
            .alpha(1f)
            .setDuration(300L)
            .start()
        dialogBinding.connectSuccess.animate()
            .alpha(0f)
            .setDuration(220L)
            .withEndAction {
                if (connectBinding === dialogBinding) {
                    dialogBinding.connectSuccess.visibility = View.GONE
                }
            }
            .start()
        updateConnectState(connection.state())
        dialogBinding.btnConnectClose.requestFocus()
    }

    private fun showSettingsDialog() {
        val dialog = Dialog(this, R.style.Theme_CenterTV_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogSettingsBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.7f)

        dialogBinding.settingsVersion.text =
            getString(R.string.info_version, BuildConfig.VERSION_NAME)
        dialogBinding.switchMy3.isChecked = my3
        dialogBinding.switchArtPulse.isChecked = ThemePrefs.isArtPulseEnabled(this)

        dialogBinding.switchArtPulse.setOnCheckedChangeListener { _, checked ->
            ThemePrefs.setArtPulseEnabled(this, checked)
        }

        if (my3) {
            dialogBinding.root.setBackgroundResource(R.drawable.bg_my3_dialog)
            dialogBinding.btnSettingsClose.setBackgroundResource(R.drawable.bg_my3_button)
            dialogBinding.btnSettingsClose.setTextColor(Color.WHITE)
            dialogBinding.switchMy3.thumbTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.my3_primary))
            dialogBinding.switchMy3.trackTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.my3_primary_dark))
        }

        dialogBinding.switchMy3.setOnCheckedChangeListener { _, checked ->
            if (checked == my3) return@setOnCheckedChangeListener
            ThemePrefs.setMy3(this, checked)
            dialog.dismiss()
            recreate()
            overridePendingTransition(0, 0)
        }

        dialogBinding.btnSettingsClose.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener { dialogBinding.switchMy3.requestFocus() }
        dialog.show()

        val density = resources.displayMetrics.density
        val width = (resources.displayMetrics.widthPixels * 0.5f).toInt()
            .coerceIn((320f * density).toInt(), (640f * density).toInt())
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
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

        if (my3) {
            dialogBinding.root.setBackgroundResource(R.drawable.bg_my3_dialog)
            dialogBinding.btnWhatsNewOk.setBackgroundResource(R.drawable.bg_my3_button)
            dialogBinding.btnWhatsNewOk.setTextColor(Color.WHITE)
        }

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

            val cached = ApkInstaller.cachedApk(this)
            // Устанавливаем только если файл в папке действительно новый
            // (совпадает SHA-256 с APK релиза). Иначе старый файл удаляем
            // и качаем обновление заново.
            if (cached.exists() && info.sha256 != null &&
                ApkInstaller.matchesHash(cached, info.sha256)
            ) {
                ApkInstaller.install(this)
                return@setOnClickListener
            }
            if (cached.exists()) ApkInstaller.clearCachedApk(this)

            startDownload(info)
        }
    }

    private fun checkForUpdates() {
        val now = System.currentTimeMillis()
        if (now - lastUpdateCheckMs < UPDATE_CHECK_INTERVAL_MS) return
        if (updateCheckJob?.isActive == true) return

        lastUpdateCheckMs = now
        updateCheckJob = lifecycleScope.launch {
            val info = UpdateChecker.check(BuildConfig.VERSION_NAME) ?: return@launch
            if (prefs.getString(KEY_SKIPPED_VERSION, null) == info.version) return@launch

            updateInfo = info
            showBanner()
        }
    }

    private fun showBanner() {
        if (updateBanner.visibility == View.VISIBLE) return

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
                    val cached = ApkInstaller.cachedApk(this)
                    val expected = updateInfo?.sha256
                    if (!expected.isNullOrBlank() && !ApkInstaller.matchesHash(cached, expected)) {
                        // Скачался не тот файл (например, старый APK из кэша) —
                        // удаляем и просим нажать «Установить» ещё раз.
                        ApkInstaller.clearCachedApk(this)
                        Toast.makeText(
                            this,
                            R.string.update_download_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (ApkInstaller.canInstall(this)) {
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val KEY_SKIPPED_VERSION = "skipped_update_version"
        const val KEY_WHATS_NEW_VERSION = "whats_new_version"
        const val UPDATE_CHECK_INTERVAL_MS = 30_000L
    }
}
