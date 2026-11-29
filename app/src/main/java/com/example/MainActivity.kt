package com.example

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.security.DeviceSecurityChecker
import com.example.security.NetworkMonitor
import com.example.ui.ExamStage
import com.example.ui.ExamViewModel
import com.example.ui.KioskCommand
import com.example.ui.screens.EntryScreen
import com.example.ui.screens.ExamScreen
import com.example.ui.screens.LockedScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.ExambroProTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: ExamViewModel by viewModels()
    private lateinit var networkMonitor: NetworkMonitor
    private var displayManager: DisplayManager? = null

    private var focusLostJob: Job? = null
    private var suppressFocusViolationUntilMs: Long = 0L
    private var awaitingSecuritySettingsReturn: Boolean = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshSecurityReport()
        override fun onDisplayRemoved(displayId: Int) = refreshSecurityReport()
        override fun onDisplayChanged(displayId: Int) = refreshSecurityReport()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 1. Block screenshots, screen recording, and Recent Apps preview from initial creation
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                window.setHideOverlayWindows(true)
            } catch (_: SecurityException) {
                // Ignore if system denies on specific OEM builds
            }
        }
        window.decorView.filterTouchesWhenObscured = true

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        networkMonitor = NetworkMonitor(this)
        networkMonitor.start()

        displayManager = (getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)?.also { dm ->
            dm.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                networkMonitor.isConnected.collect { connected ->
                    viewModel.updateConnectivity(connected)
                }
            }
        }

        refreshSecurityReport()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }
            val rootView = LocalView.current

            LaunchedEffect(rootView) {
                rootView.filterTouchesWhenObscured = true
            }

            // Handle one-shot Kiosk / LockTask / Notice commands
            LaunchedEffect(Unit) {
                viewModel.kioskCommands.collect { command ->
                    when (command) {
                        is KioskCommand.StartLockTask -> {
                            suppressFocusViolationUntilMs = SystemClock.elapsedRealtime() + 3500L
                            try {
                                startLockTask()
                            } catch (_: Exception) {
                                // Device policy or user cancelled pinning; handled by status banner & focus detection
                            }
                            refreshSecurityReport()
                        }
                        is KioskCommand.StopLockTask -> {
                            try {
                                stopLockTask()
                            } catch (_: Exception) {
                            }
                            refreshSecurityReport()
                        }
                        is KioskCommand.ClearClipboard -> {
                            DeviceSecurityChecker.clearClipboard(this@MainActivity)
                        }
                        is KioskCommand.OpenSecuritySettings -> {
                            openSecuritySettingsForPinning()
                        }
                        is KioskCommand.InstallApk -> {
                            installApkFile(command.apkFilePath)
                        }
                        is KioskCommand.OpenUnknownSourcesSettings -> {
                            openUnknownSourcesSettings()
                        }
                        is KioskCommand.OpenBrowserUrl -> {
                            openExternalUrl(command.url)
                        }
                        is KioskCommand.ShowNotice -> {
                            snackbarHostState.showSnackbar(command.message)
                        }
                    }
                }
            }

            // Periodically inspect LockTask state while exam is in progress
            LaunchedEffect(uiState.stage::class) {
                if (uiState.stage is ExamStage.InProgress) {
                    while (true) {
                        refreshSecurityReport()
                        delay(2000L)
                    }
                }
            }

            ExambroProTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (val stage = uiState.stage) {
                        is ExamStage.Entry -> {
                            EntryScreen(
                                state = stage,
                                isConnected = uiState.isConnected,
                                securityReport = uiState.securityReport,
                                availableUpdate = uiState.availableUpdate,
                                showUpdateDialog = uiState.showUpdateDialog,
                                updateDownloadState = uiState.updateDownloadState,
                                onOpenUpdateDialog = viewModel::openUpdateDialog,
                                onDismissUpdateDialog = viewModel::dismissUpdateDialog,
                                onStartUpdate = {
                                    viewModel.startInAppUpdate(
                                        cacheDir = cacheDir,
                                        canRequestPackageInstalls = packageManager.canRequestPackageInstalls()
                                    )
                                },
                                onCancelUpdateDownload = viewModel::cancelUpdateDownload,
                                onInstallUpdate = {
                                    viewModel.installDownloadedUpdate(
                                        canRequestPackageInstalls = packageManager.canRequestPackageInstalls()
                                    )
                                },
                                onEntryModeSelected = viewModel::setEntryMode,
                                onTokenChanged = viewModel::onTokenChanged,
                                onResolveToken = viewModel::resolveManualToken,
                                onQrScanned = viewModel::onQrScanned,
                                onResumeScanner = viewModel::resumeQrScanner,
                                onPauseScanner = viewModel::pauseQrScanner,
                                onClearPackage = viewModel::clearResolvedPackage,
                                onNisChanged = viewModel::onNisChanged,
                                onPinChanged = viewModel::onPinChanged,
                                onVerifyAndStart = viewModel::verifyAndStartExam
                            )
                        }
                        is ExamStage.InProgress -> {
                            ExamScreen(
                                state = stage,
                                isConnected = uiState.isConnected,
                                securityReport = uiState.securityReport,
                                hasWindowFocus = uiState.hasWindowFocus,
                                pinningPromptNonce = uiState.pinningPromptNonce,
                                onSelectAnswer = viewModel::selectAnswer,
                                onToggleDoubtful = viewModel::toggleDoubtful,
                                onNavigateQuestion = viewModel::navigateToQuestion,
                                onPrevious = viewModel::previousQuestion,
                                onNext = viewModel::nextQuestion,
                                onOpenQuestionGrid = { viewModel.setQuestionGridVisible(true) },
                                onDismissQuestionGrid = { viewModel.setQuestionGridVisible(false) },
                                onOpenSubmitDialog = viewModel::openSubmitDialog,
                                onDismissSubmitDialog = viewModel::dismissSubmitDialog,
                                onConfirmSubmit = { viewModel.submitExam(isAutoTimeout = false) },
                                onDismissViolationWarning = viewModel::dismissViolationWarning,
                                onRequestPinning = viewModel::requestLockTaskPinning,
                                onOpenSecuritySettings = viewModel::openSecuritySettingsForPinning,
                                onBackBlocked = viewModel::notifyBackBlocked
                            )
                        }
                        is ExamStage.Locked -> {
                            LockedScreen(
                                state = stage,
                                onCheckUnlockStatus = viewModel::checkUnlockStatus,
                                onBackBlocked = viewModel::notifyBackBlocked
                            )
                        }
                        is ExamStage.Submitted -> {
                            ResultScreen(
                                state = stage,
                                onExitExamMode = viewModel::exitExamMode
                            )
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 76.dp)
                    ) { data ->
                        Snackbar(snackbarData = data)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val returnedFromSecuritySettings = awaitingSecuritySettingsReturn
        awaitingSecuritySettingsReturn = false
        refreshSecurityReport()
        viewModel.syncInstallPermissionOnResume(packageManager.canRequestPackageInstalls())
        if (returnedFromSecuritySettings) {
            val latestState = viewModel.uiState.value
            if (latestState.stage is ExamStage.InProgress &&
                !latestState.stage.isSubmitting &&
                latestState.securityReport?.isLockTaskActive != true
            ) {
                suppressFocusViolationUntilMs = SystemClock.elapsedRealtime() + 2500L
                viewModel.requestLockTaskPinning()
            }
        }
        if (isInMultiWindowMode) {
            reportIfExamInProgress(
                violationType = "SPLIT_SCREEN",
                detail = "Aplikasi dijalankan dalam mode Split-Screen / Multi-Window"
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        viewModel.updateWindowFocus(hasFocus)
        refreshSecurityReport()

        if (hasFocus) {
            focusLostJob?.cancel()
            focusLostJob = null
            return
        }

        val stage = viewModel.uiState.value.stage
        if (stage is ExamStage.InProgress &&
            !stage.isSubmitting &&
            !stage.showSubmitDialog &&
            !stage.showQuestionGridSheet
        ) {
            if (awaitingSecuritySettingsReturn || SystemClock.elapsedRealtime() < suppressFocusViolationUntilMs) {
                return
            }
            focusLostJob?.cancel()
            focusLostJob = lifecycleScope.launch {
                // Grace delay distinguishes brief system pinning dialogs from pulling notification shade or switching apps
                delay(1500L)
                val latestStage = viewModel.uiState.value.stage
                if (!awaitingSecuritySettingsReturn &&
                    latestStage is ExamStage.InProgress &&
                    !latestStage.isSubmitting &&
                    !latestStage.showSubmitDialog &&
                    !latestStage.showQuestionGridSheet
                ) {
                    reportIfExamInProgress(
                        violationType = "FOCUS_LOST",
                        detail = "Siswa kehilangan fokus jendela ujian atau membuka panel notifikasi"
                    )
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!awaitingSecuritySettingsReturn && SystemClock.elapsedRealtime() >= suppressFocusViolationUntilMs) {
            reportIfExamInProgress(
                violationType = "BACKGROUND_ATTEMPT",
                detail = "Siswa mencoba keluar aplikasi melalui tombol Home atau Recent Apps"
            )
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations &&
            !awaitingSecuritySettingsReturn &&
            SystemClock.elapsedRealtime() >= suppressFocusViolationUntilMs
        ) {
            reportIfExamInProgress(
                violationType = "BACKGROUND_ATTEMPT",
                detail = "Jendela ujian berpindah ke latar belakang"
            )
        }
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (isInMultiWindowMode) {
            reportIfExamInProgress(
                violationType = "SPLIT_SCREEN",
                detail = "Terdeteksi masuk mode Split-Screen / Multi-Window saat ujian aktif"
            )
        }
    }

    override fun onDestroy() {
        focusLostJob?.cancel()
        displayManager?.unregisterDisplayListener(displayListener)
        networkMonitor.stop()
        super.onDestroy()
    }

    private fun refreshSecurityReport() {
        viewModel.updateSecurityReport(DeviceSecurityChecker.inspect(this))
    }

    private fun reportIfExamInProgress(violationType: String, detail: String) {
        val stage = viewModel.uiState.value.stage
        if (stage is ExamStage.InProgress && !stage.isSubmitting) {
            viewModel.reportViolation(violationType = violationType, detail = detail)
        }
    }

    private fun installApkFile(apkFilePath: String) {
        try {
            val file = File(apkFilePath)
            if (!file.exists()) return
            val contentUri = FileProvider.getUriForFile(
                this,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openUnknownSourcesSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
            } catch (_: Exception) {
            }
        }
    }

    private fun openSecuritySettingsForPinning() {
        val state = viewModel.uiState.value
        if (state.stage !is ExamStage.InProgress || state.securityReport?.isLockTaskActive == true) return

        awaitingSecuritySettingsReturn = true
        val intents = listOf(
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        awaitingSecuritySettingsReturn = false
        viewModel.notifySecuritySettingsUnavailable()
    }

    private fun openExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
