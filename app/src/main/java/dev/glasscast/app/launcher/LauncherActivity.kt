package dev.glasscast.app.launcher

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.os.Parcelable
import android.provider.CalendarContract
import android.provider.Settings
import android.view.SurfaceControl
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.glasscast.app.GlassCastApp
import dev.glasscast.app.core.FavoriteContact
import dev.glasscast.app.core.UpcomingEvent
import dev.glasscast.app.core.icons.SpecialDirectionType
import dev.glasscast.app.ui.theme.GlassCastTheme
import java.time.LocalDate
import java.time.ZoneId
import java.util.function.Consumer
import kotlinx.coroutines.launch

class LauncherActivity : ComponentActivity() {
    private val iconBounds = mutableMapOf<String, Rect>()

    /** Whether the system can blur the wallpaper behind us; Settings thickens its scrim when not. */
    private var crossWindowBlur by mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    private val blurListener = Consumer<Boolean> { crossWindowBlur = it }
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            lifecycleScope.launch { GlassCastApp.instance.specialDataRepository.refresh() }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        updateWallpaperBlur(progress = 0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Invoked immediately with the current value, then on every change (battery saver, tunneling).
            windowManager.addCrossWindowBlurEnabledListener(blurListener)
        }
        val app = GlassCastApp.instance

        setContent {
            val tint by app.appearanceStore.tint.collectAsState()
            GlassCastTheme(tint = tint) {
                LauncherScreen(
                    appRepository = app.appRepository,
                    clipboardStore = app.clipboardStore,
                    snippetStore = app.snippetStore,
                    currencyRates = app.currencyRates,
                    aiSettingsStore = app.aiSettingsStore,
                    appearanceStore = app.appearanceStore,
                    iconMapper = app.appIconMapper,
                    favoritesStore = app.favoritesStore,
                    gestureSlotsStore = app.gestureSlotsStore,
                    specialDataRepository = app.specialDataRepository,
                    onRequestSpecialPermission = ::requestSpecialPermission,
                    onOpenContact = ::openContact,
                    onOpenEvent = ::openEvent,
                    onOpenCalendarDate = ::openCalendarDate,
                    onUpdateIconBounds = { bounds ->
                        iconBounds.clear()
                        iconBounds.putAll(bounds)
                    },
                    onLaunchApp = { launchable, bounds ->
                        app.appRepository.launch(launchable, window.decorView, bounds)
                    },
                    onBlurProgressChanged = ::updateWallpaperBlur,
                    onExpandNotifications = ::expandNotificationsPanel,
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
                    onOpenWallpaperPicker = ::openWallpaperPicker,
                    crossWindowBlur = crossWindowBlur,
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

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        }
        super.onDestroy()
    }

    private fun openWallpaperPicker() {
        runCatching {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
        }.onFailure {
            Toast.makeText(this, "No wallpaper picker available", Toast.LENGTH_SHORT).show()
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
            app.specialDataRepository.refresh()
        }
    }

    private fun requestSpecialPermission(special: SpecialDirectionType) {
        val repo = GlassCastApp.instance.specialDataRepository
        when (special) {
            SpecialDirectionType.FAVORITE_CONTACTS -> {
                if (!repo.hasContactsPermission()) {
                    permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                } else {
                    lifecycleScope.launch { repo.refresh() }
                }
            }
            SpecialDirectionType.UPCOMING_EVENTS -> {
                if (!repo.hasCalendarPermission()) {
                    permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                } else {
                    lifecycleScope.launch { repo.refresh() }
                }
            }
            SpecialDirectionType.RECENT_CLIPBOARD -> Unit
        }
    }

    private fun openContact(contact: FavoriteContact) {
        val intent = Intent(Intent.ACTION_VIEW, contact.lookupUri)
        runCatching { startActivity(intent) }
    }

    private fun openEvent(event: UpcomingEvent) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startMillis)
        }
        runCatching { startActivity(intent) }
    }

    private fun openCalendarDate(date: LocalDate) {
        val millis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(millis.toString()).build()
        val intent = Intent(Intent.ACTION_VIEW, uri)
        runCatching { startActivity(intent) }
    }

    private fun updateWallpaperBlur(progress: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val clamped = progress.coerceIn(0f, 1f)
        val rawPx = (clamped * 72f).toInt()
        // Quantize intermediate blur steps to 3px to cut WindowManager IPC churn during 120Hz springs.
        val radiusPx = when {
            rawPx <= 0 -> 0
            rawPx >= 72 -> 72
            else -> ((rawPx + 1) / 3) * 3
        }
        val params = window.attributes
        if (params.blurBehindRadius == radiusPx && (radiusPx > 0) == ((params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0)) {
            return
        }

        if (radiusPx == 0) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.setBackgroundBlurRadius(0)
            params.blurBehindRadius = 0
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.setBackgroundBlurRadius(radiusPx)
            params.blurBehindRadius = radiusPx
        }
        window.attributes = params
    }

    private fun isGlassCastImeEnabled(): Boolean {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    @Suppress("WrongConstant", "PrivateApi")
    private fun expandNotificationsPanel() {
        runCatching {
            val service = getSystemService("statusbar") ?: return
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            statusBarManager.getMethod("expandNotificationsPanel").invoke(service)
        }
    }
}
