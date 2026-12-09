package dev.glasscast.app.core.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.glasscast.app.ui.shaders.WallpaperShaderPreset
import dev.glasscast.app.ui.theme.GlassTint
import dev.glasscast.app.ui.theme.TintPalette
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

internal val WallpaperFeatureSizeRange = 50..200

/** Persists appearance preferences: accent tint and custom shader wallpaper settings. */
class AppearanceStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val currentTint = MutableStateFlow(TintPalette.byId(preferences.getString(KEY_TINT, null)))
    val tint: StateFlow<GlassTint> = currentTint.asStateFlow()

    private val currentWallpaperEnabled = MutableStateFlow(preferences.getBoolean(KEY_WALLPAPER_ENABLED, false))
    val wallpaperEnabled: StateFlow<Boolean> = currentWallpaperEnabled.asStateFlow()

    private val currentWallpaperShader = MutableStateFlow(
        WallpaperShaderPreset.byId(preferences.getString(KEY_WALLPAPER_SHADER, null)),
    )
    val wallpaperShader: StateFlow<WallpaperShaderPreset> = currentWallpaperShader.asStateFlow()

    private val currentWallpaperStrength = MutableStateFlow(
        preferences.getInt(KEY_WALLPAPER_STRENGTH, 100).coerceIn(0, 100),
    )
    val wallpaperStrength: StateFlow<Int> = currentWallpaperStrength.asStateFlow()

    private val currentWallpaperFeatureSize = MutableStateFlow(
        preferences.getInt(KEY_WALLPAPER_FEATURE_SIZE, 100).coerceIn(WallpaperFeatureSizeRange),
    )
    val wallpaperFeatureSize: StateFlow<Int> = currentWallpaperFeatureSize.asStateFlow()

    private val currentWallpaperGyro = MutableStateFlow(preferences.getBoolean(KEY_WALLPAPER_GYRO, true))
    val wallpaperGyro: StateFlow<Boolean> = currentWallpaperGyro.asStateFlow()

    private val wallpaperFile = File(appContext.filesDir, WALLPAPER_FILENAME)

    private val currentWallpaperVersion = MutableStateFlow(if (wallpaperFile.exists()) 1 else 0)
    val wallpaperVersion: StateFlow<Int> = currentWallpaperVersion.asStateFlow()

    fun setTint(tint: GlassTint) {
        if (currentTint.value == tint) return
        preferences.edit().putString(KEY_TINT, tint.id).apply()
        currentTint.value = tint
    }

    fun setWallpaperEnabled(enabled: Boolean) {
        if (currentWallpaperEnabled.value == enabled) return
        preferences.edit().putBoolean(KEY_WALLPAPER_ENABLED, enabled).apply()
        currentWallpaperEnabled.value = enabled
    }

    fun setWallpaperShader(preset: WallpaperShaderPreset) {
        if (currentWallpaperShader.value == preset) return
        preferences.edit().putString(KEY_WALLPAPER_SHADER, preset.id).apply()
        currentWallpaperShader.value = preset
    }

    fun setWallpaperStrength(percent: Int) {
        val strength = percent.coerceIn(0, 100)
        if (currentWallpaperStrength.value == strength) return
        preferences.edit().putInt(KEY_WALLPAPER_STRENGTH, strength).apply()
        currentWallpaperStrength.value = strength
    }

    fun setWallpaperFeatureSize(percent: Int) {
        val featureSize = percent.coerceIn(WallpaperFeatureSizeRange)
        if (currentWallpaperFeatureSize.value == featureSize) return
        preferences.edit().putInt(KEY_WALLPAPER_FEATURE_SIZE, featureSize).apply()
        currentWallpaperFeatureSize.value = featureSize
    }

    fun setWallpaperGyro(enabled: Boolean) {
        if (currentWallpaperGyro.value == enabled) return
        preferences.edit().putBoolean(KEY_WALLPAPER_GYRO, enabled).apply()
        currentWallpaperGyro.value = enabled
    }

    fun hasWallpaperPhoto(): Boolean = wallpaperFile.exists()

    /** Decodes and stores a screen-sized copy of [uri] in app-private storage (zero permissions). */
    suspend fun saveWallpaperPhoto(uri: Uri, maxEdge: Int = 1920): Boolean = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return@runCatching null
            var sample = 1
            while (longest / (sample * 2) >= maxEdge) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull() ?: return@withContext false

        val saved = runCatching {
            val tmp = File(appContext.filesDir, "$WALLPAPER_FILENAME.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (!tmp.renameTo(wallpaperFile)) {
                tmp.copyTo(wallpaperFile, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
        bitmap.recycle()
        if (saved) currentWallpaperVersion.value = currentWallpaperVersion.value + 1
        saved
    }

    /** Deletes the saved custom wallpaper photo and reverts to the procedural backdrop. */
    suspend fun clearWallpaperPhoto() = withContext(Dispatchers.IO) {
        if (wallpaperFile.exists()) wallpaperFile.delete()
        currentWallpaperVersion.value = currentWallpaperVersion.value + 1
    }

    /** Loads the saved custom wallpaper photo (or null if none is stored). */
    suspend fun loadWallpaperPhoto(maxEdge: Int = 1920): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!wallpaperFile.exists()) return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(wallpaperFile.absolutePath, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return@runCatching null
            var sample = 1
            while (longest / (sample * 2) >= maxEdge) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(wallpaperFile.absolutePath, decodeOpts)?.asImageBitmap()
        }.getOrNull()
    }

    private companion object {
        const val PREFS = "glasscast_appearance"
        const val KEY_TINT = "tint_id"
        const val KEY_WALLPAPER_ENABLED = "wallpaper_enabled"
        const val KEY_WALLPAPER_SHADER = "wallpaper_shader"
        const val KEY_WALLPAPER_STRENGTH = "wallpaper_strength"
        const val KEY_WALLPAPER_FEATURE_SIZE = "wallpaper_feature_size"
        const val KEY_WALLPAPER_GYRO = "wallpaper_gyro"
        const val WALLPAPER_FILENAME = "shader_wallpaper.jpg"
    }
}
