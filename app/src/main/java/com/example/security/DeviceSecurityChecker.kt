package com.example.security

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ClipboardManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Debug
import android.provider.Settings
import android.view.Display
import com.example.BuildConfig
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class DeviceSecurityReport(
    val deviceId: String,
    val sessionInfo: String,
    val isDebuggerOrAdbActive: Boolean,
    val isEmulator: Boolean,
    val isRootedOrHooked: Boolean = false,
    val hasExternalDisplay: Boolean = false,
    val externalDisplayNames: List<String> = emptyList(),
    val lockTaskModeState: Int
) {
    val isLockTaskActive: Boolean
        get() = lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    val lockTaskLabel: String
        get() = when (lockTaskModeState) {
            ActivityManager.LOCK_TASK_MODE_LOCKED -> "Terkunci (Device Owner)"
            ActivityManager.LOCK_TASK_MODE_PINNED -> "Screen Pinning Aktif"
            else -> "Siap Disematkan"
        }

    val hasHardwareRisk: Boolean
        get() = isDebuggerOrAdbActive || isEmulator || isRootedOrHooked || hasExternalDisplay

    fun securityBlockReasons(enforceStrictHardwareChecks: Boolean = !BuildConfig.DEBUG): List<String> {
        val reasons = mutableListOf<String>()
        if (hasExternalDisplay) {
            val detail = externalDisplayNames.takeIf { it.isNotEmpty() }?.joinToString(", ")
            reasons += if (detail != null) {
                "Layar eksternal / screen mirroring aktif ($detail). Putuskan sambungan terlebih dahulu."
            } else {
                "Layar eksternal / screen mirroring aktif. Putuskan sambungan terlebih dahulu."
            }
        }
        if (isRootedOrHooked) {
            reasons += "Perangkat terdeteksi root atau memakai framework modifikasi (Frida/Xposed)."
        }
        if (enforceStrictHardwareChecks) {
            if (isDebuggerOrAdbActive) {
                reasons += "USB Debugging / Wireless ADB aktif. Nonaktifkan di Opsi Pengembang perangkat."
            }
            if (isEmulator) {
                reasons += "Ujian tidak dapat dijalankan di emulator atau mesin virtual."
            }
        }
        return reasons
    }
}

object DeviceSecurityChecker {

    private var fallbackUuid: String? = null

    private val rootBinaryPaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/vendor/bin/su",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su",
        "/system/app/Superuser.apk",
        "/system/priv-app/Superuser.apk",
        "/sbin/magisk",
        "/system/bin/magisk"
    )

    private val hookLibraryMarkers = listOf(
        "frida-agent",
        "frida-gadget",
        "re.frida.server",
        "xposedbridge",
        "libxposed",
        "lsposed",
        "edxposed",
        "libsubstrate"
    )

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val androidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }
        val raw = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
            androidId
        } else {
            fallbackUuid ?: UUID.randomUUID().toString().also { fallbackUuid = it }
        }
        return sha256Short(raw)
    }

    fun getSessionInfo(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val model = Build.MODEL.orEmpty().trim()
        val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model".trim()
        }
        return "$deviceName · ExambroPro v${BuildConfig.VERSION_NAME}"
    }

    fun isDebuggerOrAdbActive(context: Context): Boolean {
        val debuggerConnected = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val adbEnabled = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
        val wirelessAdbEnabled = try {
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Exception) {
            false
        }
        return debuggerConnected || adbEnabled || wirelessAdbEnabled
    }

    fun isEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val device = Build.DEVICE.lowercase()
        val product = Build.PRODUCT.lowercase()
        val hardware = Build.HARDWARE.lowercase()

        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("vbox") ||
            fingerprint.contains("test-keys") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for x86") ||
            manufacturer.contains("genymotion") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }

    fun isRootedOrHooked(): Boolean {
        val buildTags = Build.TAGS.orEmpty()
        if (buildTags.contains("test-keys", ignoreCase = true)) {
            return true
        }
        if (rootBinaryPaths.any { path ->
                try {
                    File(path).exists()
                } catch (_: Exception) {
                    false
                }
            }
        ) {
            return true
        }
        return hasInjectedHookLibrary()
    }

    internal fun containsHookArtifact(line: String): Boolean {
        val lower = line.lowercase()
        return hookLibraryMarkers.any { marker -> lower.contains(marker) }
    }

    private fun hasInjectedHookLibrary(): Boolean {
        return try {
            val mapsFile = File("/proc/self/maps")
            if (!mapsFile.canRead()) return false
            mapsFile.bufferedReader().useLines { lines ->
                lines.any { containsHookArtifact(it) }
            }
        } catch (_: Exception) {
            false
        }
    }

    fun detectExternalDisplays(context: Context): List<String> {
        return try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return emptyList()
            dm.displays
                .filter { display ->
                    val isSecondary = display.displayId != Display.DEFAULT_DISPLAY
                    val isActive = display.state != Display.STATE_OFF
                    val isPublicOrPresentation =
                        (display.flags and Display.FLAG_PRIVATE) == 0 ||
                            (display.flags and Display.FLAG_PRESENTATION) != 0
                    isSecondary && isActive && isPublicOrPresentation
                }
                .map { display ->
                    display.name?.takeIf { it.isNotBlank() } ?: "Display #${display.displayId}"
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearClipboard(context: Context) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.clearPrimaryClip()
        } catch (_: Exception) {
        }
    }

    fun getLockTaskModeState(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return am?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
    }

    fun inspect(context: Context): DeviceSecurityReport {
        val externalDisplays = detectExternalDisplays(context)
        return DeviceSecurityReport(
            deviceId = getDeviceId(context),
            sessionInfo = getSessionInfo(),
            isDebuggerOrAdbActive = isDebuggerOrAdbActive(context),
            isEmulator = isEmulator(),
            isRootedOrHooked = isRootedOrHooked(),
            hasExternalDisplay = externalDisplays.isNotEmpty(),
            externalDisplayNames = externalDisplays,
            lockTaskModeState = getLockTaskModeState(context)
        )
    }

    private fun sha256Short(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            "and-" + digest.take(12).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            "and-${input.take(24)}"
        }
    }
}
