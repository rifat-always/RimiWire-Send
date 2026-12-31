package com.example.sharedrop.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.FileProvider
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.InstalledAppItem
import com.example.sharedrop.domain.SharedFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Play-policy-compliant helper that lists launchable apps using <queries> MAIN/LAUNCHER
 * (without QUERY_ALL_PACKAGES or REQUEST_INSTALL_PACKAGES) and stages APKs for offline sharing.
 */
object InstalledAppsHelper {

    suspend fun loadLaunchableApps(context: Context): List<InstalledAppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val seen = HashSet<String>()
        val result = mutableListOf<InstalledAppItem>()
        for (resolveInfo in activities) {
            val appInfo = resolveInfo.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val apkPath = appInfo.publicSourceDir ?: appInfo.sourceDir ?: continue
            val apkFile = File(apkPath)
            if (!apkFile.exists() || !apkFile.canRead()) continue
            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkg)
                .ifBlank { pkg }
            val version = runCatching {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                pkgInfo.versionName ?: "1.0"
            }.getOrDefault("1.0")
            result.add(
                InstalledAppItem(
                    packageName = pkg,
                    label = label,
                    versionName = version,
                    apkPath = apkPath,
                    sizeBytes = apkFile.length()
                )
            )
        }
        result.sortedBy { it.label.lowercase() }
    }

    suspend fun stageApkForSharing(
        context: Context,
        app: InstalledAppItem
    ): Result<SharedFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(app.apkPath)
            check(source.exists() && source.canRead()) { "Couldn't read APK for ${app.label}." }
            val cacheDir = FolderZipUtils.sharedCacheDir(context)
            val safeBase = FileUtils.sanitizeFileName("${app.label}_v${app.versionName}".replace(' ', '_'), "app")
            val fileName = if (safeBase.endsWith(".apk", ignoreCase = true)) safeBase else "$safeBase.apk"
            val dest = File(cacheDir, fileName)
            if (!dest.exists() || dest.length() != source.length()) {
                source.inputStream().use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            SharedFileItem(
                id = UUID.randomUUID().toString(),
                uriString = uri.toString(),
                name = dest.name,
                sizeBytes = dest.length(),
                mimeType = "application/vnd.android.package-archive",
                category = FileCategory.APKS,
                lastModified = dest.lastModified(),
                localPath = dest.absolutePath
            )
        }
    }

    fun loadAppIconBitmap(context: Context, packageName: String): Bitmap? {
        return runCatching {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                return@runCatching drawable.bitmap
            }
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
    }
}
