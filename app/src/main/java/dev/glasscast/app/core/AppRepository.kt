package dev.glasscast.app.core

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class LaunchableApp(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: ImageBitmap?,
)

class AppRepository(private val context: Context) {
    private val _apps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val apps: StateFlow<List<LaunchableApp>> = _apps.asStateFlow()
    private val cachedApps = mutableMapOf<String, LaunchableApp>()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val ownPkg = context.packageName
        val currentKeys = LinkedHashSet<String>(resolved.size)
        val loaded = resolved
            .asSequence()
            .filter { it.activityInfo.packageName != ownPkg }
            .mapNotNull { info ->
                val key = "${info.activityInfo.packageName}/${info.activityInfo.name}"
                if (!currentKeys.add(key)) return@mapNotNull null
                cachedApps[key] ?: run {
                    val label = info.loadLabel(pm)?.toString() ?: info.activityInfo.packageName
                    val icon = runCatching { drawableToImageBitmap(info.loadIcon(pm)) }.getOrNull()
                    LaunchableApp(
                        label = label,
                        packageName = info.activityInfo.packageName,
                        activityName = info.activityInfo.name,
                        icon = icon,
                    ).also { cachedApps[key] = it }
                }
            }
            .sortedBy { it.label.lowercase() }
            .toList()

        cachedApps.keys.retainAll(currentKeys)
        if (_apps.value != loaded) _apps.value = loaded
    }

    fun launch(app: LaunchableApp, anchorView: View? = null, sourceBounds: Rect? = null): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (sourceBounds != null) this.sourceBounds = sourceBounds
        }
        if (anchorView != null && sourceBounds != null) {
            val animated = runCatching {
                val options = ActivityOptions.makeClipRevealAnimation(
                    anchorView,
                    sourceBounds.left,
                    sourceBounds.top,
                    sourceBounds.width().coerceAtLeast(1),
                    sourceBounds.height().coerceAtLeast(1),
                ).toBundle()
                context.startActivity(intent, options)
            }
            if (animated.isSuccess) return true
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int = 96): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap.asImageBitmap()
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
