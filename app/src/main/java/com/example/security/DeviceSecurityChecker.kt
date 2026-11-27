package com.example.security

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.provider.Settings
import com.example.BuildConfig
import java.security.MessageDigest
import java.util.UUID

data class DeviceSecurityReport(
    val deviceId: String,
    val sessionInfo: String,
    val isDebuggerOrAdbActive: Boolean,
    val isEmulator: Boolean,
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
}

object DeviceSecurityChecker {

    private var fallbackUuid: String? = null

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
        return debuggerConnected || adbEnabled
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

    fun getLockTaskModeState(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return am?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
    }

    fun inspect(context: Context): DeviceSecurityReport {
        return DeviceSecurityReport(
            deviceId = getDeviceId(context),
            sessionInfo = getSessionInfo(),
            isDebuggerOrAdbActive = isDebuggerOrAdbActive(context),
            isEmulator = isEmulator(),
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
