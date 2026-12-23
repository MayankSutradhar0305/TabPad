package com.tabpad.midi

import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tabpad.midi.ui.KeysGridView
import com.tabpad.midi.ui.PadGridView
import com.tabpad.midi.ui.TabPadAppScreen

class MainActivity : ComponentActivity() {
    private lateinit var settingsStore: AppSettingsStore
    private lateinit var presetRepository: PresetRepository
    private lateinit var usbTransport: UsbMidiTransport
    private lateinit var bleTransport: BleMidiTransport
    private lateinit var rtpTransport: RtpMidiTransport
    private var wifiStatusMessage by mutableStateOf("Wi-Fi RTP-MIDI idle")

    private var activePadGridView: PadGridView? = null
    private var activeKeysGridView: KeysGridView? = null
    private val gestureExclusions = ArrayList<Rect>(2)

    private var pendingExportJson: String? = null
    private var pendingImportCallback: ((String) -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        if (!granted) {
            Toast.makeText(this, "Bluetooth permission needed for BLE MIDI", Toast.LENGTH_SHORT).show()
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val json = pendingExportJson ?: return@registerForActivityResult
        pendingExportJson = null
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "Exported JSON cleanly", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(this, "Export failed: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val cb = pendingImportCallback ?: return@registerForActivityResult
        pendingImportCallback = null
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                if (!text.isNullOrBlank()) {
                    cb(text)
                    Toast.makeText(this, "Imported JSON cleanly", Toast.LENGTH_SHORT).show()
                }
            } catch (t: Throwable) {
                Toast.makeText(this, "Import failed: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        selectHighestRefreshRate()

        settingsStore = AppSettingsStore(applicationContext)
        presetRepository = PresetRepository(applicationContext)
        usbTransport = UsbMidiTransport(applicationContext)
        bleTransport = BleMidiTransport(applicationContext)
        rtpTransport = RtpMidiTransport { connected, msg ->
            runOnUiThread {
                wifiStatusMessage = msg
                if (connected || !connected && usbTransport.linkType.value == com.tabpad.core.LinkType.WIFI) {
                    usbTransport.setWifiLinkState(connected, msg)
                }
            }
        }
        usbTransport.start()

        setContent {
            TabPadAppScreen(
                transport = usbTransport,
                bleTransport = bleTransport,
                rtpTransport = rtpTransport,
                wifiStatusMessage = wifiStatusMessage,
                settingsStore = settingsStore,
                presetRepository = presetRepository,
                onRequestBlePermissions = {
                    permissionLauncher.launch(BleMidiTransport.requiredPermissions())
                },
                onExportJsonDocument = { fileName, json ->
                    pendingExportJson = json
                    exportLauncher.launch(fileName)
                },
                onImportJsonDocument = { cb ->
                    pendingImportCallback = cb
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onPadViewReady = { view -> activePadGridView = view },
                onKeysViewReady = { view -> activeKeysGridView = view }
            )
        }

        applyImmersiveAndGestureExclusion()
        @Suppress("DEPRECATION")
        window.decorView.setOnSystemUiVisibilityChangeListener { visibility ->
            if ((visibility and View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                window.decorView.postDelayed({
                    if (hasWindowFocus()) {
                        applyImmersiveAndGestureExclusion()
                    }
                }, 250L)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveAndGestureExclusion()
        usbTransport.rescan()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveAndGestureExclusion()
            window.decorView.postDelayed({
                if (hasWindowFocus()) applyImmersiveAndGestureExclusion()
            }, 300L)
            usbTransport.rescan()
        }
    }

    override fun onPause() {
        activePadGridView?.releaseAllActiveNotes()
        activeKeysGridView?.releaseAllActiveNotes()
        bleTransport.stopScan()
        usbTransport.onAppBackgrounded()
        super.onPause()
    }

    override fun onDestroy() {
        bleTransport.stopScan()
        rtpTransport.disconnect()
        usbTransport.stop()
        super.onDestroy()
    }

    private fun selectHighestRefreshRate() {
        val dm = getSystemService(DisplayManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay ?: dm.displays.firstOrNull() ?: return
        val activeMode = display.mode
        val bestMode = display.supportedModes
            .filter { it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?: return
        if (bestMode.modeId != activeMode.modeId) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
        }
    }

    private fun applyImmersiveAndGestureExclusion() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )

        val root = window.decorView
        root.post {
            val w = root.width
            val h = root.height
            if (w <= 0 || h <= 0) return@post
            val density = resources.displayMetrics.density
            val edgeWidthPx = (40f * density).toInt()
            val maxBandHeight = (196f * density).toInt().coerceAtMost(h)
            val top = ((h - maxBandHeight) / 2).coerceAtLeast(0)
            val bottom = (top + maxBandHeight).coerceAtMost(h)

            gestureExclusions.clear()
            gestureExclusions.add(Rect(0, top, edgeWidthPx, bottom))
            gestureExclusions.add(Rect((w - edgeWidthPx).coerceAtLeast(0), top, w, bottom))
            ViewCompat.setSystemGestureExclusionRects(root, gestureExclusions)
        }
    }
}
