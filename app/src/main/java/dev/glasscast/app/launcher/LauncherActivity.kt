package dev.glasscast.app.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.os.Parcelable
import android.provider.Settings
import android.view.SurfaceControl
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dev.glasscast.app.GlassCastApp
import dev.glasscast.app.ui.theme.GlassCastTheme
import kotlinx.coroutines.launch

class LauncherActivity : ComponentActivity() {
    private val iconBounds = mutableMapOf<String, Rect>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        updateWallpaperBlur(overlayOpen = false)
        val app = GlassCastApp.instance

        setContent {
            GlassCastTheme {
                LauncherScreen(
                    appRepository = app.appRepository,
                    clipboardStore = app.clipboardStore,
                    snippetStore = app.snippetStore,
                    aiSettingsStore = app.aiSettingsStore,
                    iconMapper = app.appIconMapper,
                    favoritesStore = app.favoritesStore,
                    gestureSlotsStore = app.gestureSlotsStore,
                    onUpdateIconBounds = { bounds ->
                        iconBounds.clear()
                        iconBounds.putAll(bounds)
                    },
                    onLaunchApp = { launchable, bounds ->
                        app.appRepository.launch(launchable, window.decorView, bounds)
                    },
                    onOverlayChanged = ::updateWallpaperBlur,
                    isImeEnabled = { isGlassCastImeEnabled() },
                    onOpenImeSettings = {
                        startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    },
                    onOpenImePicker = {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                    onOpenHomeSettings = {
                        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    },
                    onOpenUrl = { url ->
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onToast = { msg ->
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        runCatching { replyToPlatformGestureContract(intent) }
        runCatching { replyToParcelableGestureContract(intent) }
    }

    private fun endPosition(component: ComponentName): RectF? =
        iconBounds[component.packageName]?.let(::RectF)

    @Suppress("DEPRECATION")
    private fun replyToParcelableGestureContract(intent: Intent) {
        val contract = intent.getParcelableExtra<Parcelable>("android.intent.extra.GESTURE_NAV_CONTRACT") ?: return
        val type = contract.javaClass
        val component = runCatching { type.getField("componentName").get(contract) }.getOrNull()
            ?: type.getMethod("getComponentName").invoke(contract)
        val position = endPosition(component as? ComponentName ?: return) ?: return
        type.getMethod("sendEndPosition", RectF::class.java, SurfaceControl::class.java)
            .invoke(contract, position, null)
    }

    @Suppress("DEPRECATION")
    private fun replyToPlatformGestureContract(intent: Intent) {
        // AOSP Quickstep sends a Bundle containing a Messenger callback.
        val contract = intent.getBundleExtra("gesture_nav_contract_v1") ?: return
        val component = contract.getParcelable<ComponentName>(Intent.EXTRA_COMPONENT_NAME) ?: return
        val position = endPosition(component) ?: return
        val callback = contract.getParcelable<Message>("android.intent.extra.REMOTE_CALLBACK") ?: return
        val recipient = callback.replyTo ?: return
        val response = Message.obtain().apply {
            copyFrom(callback)
            data = Bundle().apply { putParcelable("gesture_nav_contract_icon_position", position) }
        }
        recipient.send(response)
    }

    override fun onResume() {
        super.onResume()
        val app = GlassCastApp.instance
        app.clipboardStore.captureCurrent()
        lifecycleScope.launch {
            app.appRepository.refresh()
            app.favoritesStore.seedIfNeeded(app.appRepository.apps.value)
        }
    }

    private fun updateWallpaperBlur(overlayOpen: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val radiusPx = if (overlayOpen) 72 else 24
        val params = window.attributes
        if (params.blurBehindRadius == radiusPx) return

        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.setBackgroundBlurRadius(radiusPx)
        params.blurBehindRadius = radiusPx
        window.attributes = params
    }

    private fun isGlassCastImeEnabled(): Boolean {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }
}
