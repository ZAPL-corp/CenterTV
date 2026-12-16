package ru.centertv.app.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/**
 * Скачивает APK обновления в приватную папку приложения и открывает
 * системный установщик Android TV.
 */
object ApkInstaller {

    const val APK_NAME = "CenterTV-update.apk"
    private const val DIR = "updates"

    fun enqueue(context: Context, url: String): Long {
        cachedApk(context).delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("CenterTV")
            .setDescription("Загрузка обновления")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, DIR, APK_NAME)
            .addRequestHeader("User-Agent", "CenterTV-Updater")

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return manager.enqueue(request)
    }

    fun cachedApk(context: Context): File =
        File(File(context.getExternalFilesDir(null), DIR), APK_NAME)

    fun clearCachedApk(context: Context) {
        cachedApk(context).delete()
    }

    /**
     * Проверяет, что скачанный файл действительно соответствует нужному
     * релизу (сравнение по SHA-256). Это защищает от установки старого
     * файла, оставшегося в папке от предыдущего обновления.
     */
    fun matchesHash(file: File, expectedSha256: String?): Boolean {
        if (!file.exists() || expectedSha256.isNullOrBlank()) return false
        val actual = sha256(file) ?: return false
        return actual.equals(expectedSha256, ignoreCase = true)
    }

    fun sha256(file: File): String? {
        if (!file.exists()) return null
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (error: Exception) {
            null
        }
    }

    fun install(context: Context) {
        val file = cachedApk(context)
        if (!file.exists()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canInstall(context)) {
            openInstallPermissionSettings(context)
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            context.startActivity(intent)
        } catch (error: Exception) {
            openInstallPermissionSettings(context)
        }
    }

    fun canInstall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (error: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
