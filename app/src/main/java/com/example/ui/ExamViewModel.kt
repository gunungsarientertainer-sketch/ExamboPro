package com.example.ui

import android.app.ActivityManager
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.model.ExamQuestion
import com.example.data.model.ExamResult
import com.example.data.model.PackagePreview
import com.example.data.model.StudentInfo
import com.example.data.model.VerifyRequest
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.AvailableUpdate
import com.example.data.repository.ApiResult
import com.example.data.repository.ExamRepository
import com.example.data.repository.QrParseResult
import com.example.security.DeviceSecurityReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

enum class EntryMode {
    QR_SCAN,
    MANUAL_TOKEN
}

enum class SaveSyncStatus {
    IDLE,
    SAVING,
    SAVED,
    OFFLINE_QUEUED,
    ERROR
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long = 0L
    ) : UpdateDownloadState

    data class ReadyToInstall(
        val apkFilePath: String,
        val needsInstallPermission: Boolean
    ) : UpdateDownloadState

    data class Failed(val message: String) : UpdateDownloadState
}

sealed interface KioskCommand {
    data object StartLockTask : KioskCommand
    data object StopLockTask : KioskCommand
    data object ClearClipboard : KioskCommand
    data object OpenSecuritySettings : KioskCommand
    data class InstallApk(val apkFilePath: String) : KioskCommand
    data object OpenUnknownSourcesSettings : KioskCommand
    data class OpenBrowserUrl(val url: String) : KioskCommand
    data class ShowNotice(val message: String) : KioskCommand
}

sealed interface ExamStage {
    data class Entry(
        val entryMode: EntryMode = EntryMode.QR_SCAN,
        val tokenInput: String = "",
        val nisInput: String = "",
        val pinInput: String = "",
        val lastQrPayload: String? = null,
        val lastResolvedToken: String? = null,
        val isResolvingPackage: Boolean = false,
        val resolvedPackage: PackagePreview? = null,
        val resolveError: String? = null,
        val isVerifying: Boolean = false,
        val verifyError: String? = null,
        val isScannerPaused: Boolean = false,
        val sessionNotice: String? = null
    ) : ExamStage

    data class InProgress(
        val student: StudentInfo,
        val packageInfo: PackagePreview,
        val questions: List<ExamQuestion>,
        val currentQuestionIndex: Int = 0,
        val selectedAnswers: Map<Int, String> = emptyMap(),
        val doubtfulQuestions: Set<Int> = emptySet(),
        val pendingSyncQuestionIds: Set<Int> = emptySet(),
        val saveSyncStatus: SaveSyncStatus = SaveSyncStatus.IDLE,
        val remainingSeconds: Int = 0,
        val violationCount: Int = 0,
        val maxViolationsAllowed: Int = 3,
        val isSubmitting: Boolean = false,
        val submitError: String? = null,
        val showSubmitDialog: Boolean = false,
        val showQuestionGridSheet: Boolean = false,
        val lastViolationWarning: String? = null
    ) : ExamStage {
        val currentQuestion: ExamQuestion?
            get() = questions.getOrNull(currentQuestionIndex)

        val answeredCount: Int
            get() = questions.count { selectedAnswers.containsKey(it.id) }
    }

    data class Locked(
        val student: StudentInfo? = null,
        val packageInfo: PackagePreview? = null,
        val violationCount: Int = 0,
        val maxViolationsAllowed: Int = 3,
        val lockReason: String = "Terdeteksi pelanggaran keamanan ujian.",
        val isCheckingUnlock: Boolean = false,
        val unlockMessage: String? = null
    ) : ExamStage

    data class Submitted(
        val student: StudentInfo? = null,
        val packageInfo: PackagePreview? = null,
        val result: ExamResult,
        val answeredCount: Int? = null,
        val totalQuestions: Int = 0,
        val submittedAtMillis: Long = System.currentTimeMillis()
    ) : ExamStage
}

data class ExamUiState(
    val stage: ExamStage = ExamStage.Entry(),
    val isConnected: Boolean = true,
    val securityReport: DeviceSecurityReport? = null,
    val availableUpdate: AvailableUpdate? = null,
    val showUpdateDialog: Boolean = false,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle
)

class ExamViewModel @JvmOverloads constructor(
    private val repository: ExamRepository = ExamRepository(),
    private val enforceStrictHardwareChecks: Boolean = !BuildConfig.DEBUG,
    private val sessionSyncIntervalMs: Long = 10_000L
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamUiState())
    val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

    private val _kioskCommands = MutableSharedFlow<KioskCommand>(extraBufferCapacity = 8)
    val kioskCommands: SharedFlow<KioskCommand> = _kioskCommands.asSharedFlow()

    private var timerJob: Job? = null
    private var sessionSyncJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var lastSubmittedVerifyRequest: VerifyRequest? = null

    private val answerFlushMutex = Mutex()
    private val pendingAnswerQueue = linkedMapOf<Int, String>()
    private val pendingViolationQueue = mutableListOf<Pair<String, String>>()

    private var lastViolationReportElapsedMs: Long = 0L
    private var wasLockTaskObservedActive: Boolean = false
    private var wasExternalDisplayObserved: Boolean = false
    private var wasDebuggerObserved: Boolean = false
    private var wasRootOrHookObserved: Boolean = false

    init {
        checkAppUpdate()
    }

    fun checkAppUpdate() {
        viewModelScope.launch {
            val update = AppUpdateChecker.checkForUpdate()
            if (update != null && _uiState.value.stage is ExamStage.Entry) {
                _uiState.update {
                    it.copy(availableUpdate = update, showUpdateDialog = true)
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        if (_uiState.value.updateDownloadState !is UpdateDownloadState.Downloading) {
            _uiState.update { it.copy(showUpdateDialog = false) }
        }
    }

    fun startInAppUpdate(cacheDir: File, canRequestPackageInstalls: Boolean) {
        val update = _uiState.value.availableUpdate ?: return
        if (!update.isDirectApk) {
            _uiState.update { it.copy(showUpdateDialog = false) }
            _kioskCommands.tryEmit(KioskCommand.OpenBrowserUrl(update.downloadUrl))
            return
        }

        val currentDownload = _uiState.value.updateDownloadState
        if (currentDownload is UpdateDownloadState.Downloading) return
        if (currentDownload is UpdateDownloadState.ReadyToInstall && File(currentDownload.apkFilePath).exists()) {
            installDownloadedUpdate(canRequestPackageInstalls)
            return
        }

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateDownloadState = UpdateDownloadState.Downloading(
                        progress = if (update.expectedSizeBytes > 0L) 0f else null,
                        downloadedBytes = 0L,
                        totalBytes = update.expectedSizeBytes
                    )
                )
            }
            try {
                val updatesDir = File(cacheDir, "updates")
                val apkFile = AppUpdateChecker.downloadApk(
                    downloadUrl = update.downloadUrl,
                    targetDir = updatesDir,
                    versionName = update.versionName,
                    expectedSizeBytes = update.expectedSizeBytes,
                    onProgress = { downloaded, total, speedBps ->
                        val fraction = if (total > 0L) {
                            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                        _uiState.update {
                            it.copy(
                                updateDownloadState = UpdateDownloadState.Downloading(
                                    progress = fraction,
                                    downloadedBytes = downloaded,
                                    totalBytes = total,
                                    bytesPerSecond = speedBps
                                )
                            )
                        }
                    }
                )

                val needsPermission = !canRequestPackageInstalls
                _uiState.update {
                    it.copy(
                        updateDownloadState = UpdateDownloadState.ReadyToInstall(
                            apkFilePath = apkFile.absolutePath,
                            needsInstallPermission = needsPermission
                        )
                    )
                }
                if (!needsPermission) {
                    _kioskCommands.tryEmit(KioskCommand.InstallApk(apkFile.absolutePath))
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(updateDownloadState = UpdateDownloadState.Idle) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        updateDownloadState = UpdateDownloadState.Failed(
                            e.localizedMessage ?: "Gagal mengunduh file pembaruan."
                        )
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _uiState.update {
            it.copy(
                updateDownloadState = UpdateDownloadState.Idle,
                showUpdateDialog = false
            )
        }
    }

    fun installDownloadedUpdate(canRequestPackageInstalls: Boolean) {
        val ready = _uiState.value.updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return
        if (!File(ready.apkFilePath).exists()) {
            _uiState.update {
                it.copy(
                    updateDownloadState = UpdateDownloadState.Failed("Berkas APK sudah terhapus, silakan unduh ulang.")
                )
            }
            return
        }
        if (canRequestPackageInstalls) {
            _uiState.update {
                it.copy(updateDownloadState = ready.copy(needsInstallPermission = false))
            }
            _kioskCommands.tryEmit(KioskCommand.InstallApk(ready.apkFilePath))
        } else {
            _uiState.update {
                it.copy(updateDownloadState = ready.copy(needsInstallPermission = true))
            }
            _kioskCommands.tryEmit(KioskCommand.OpenUnknownSourcesSettings)
        }
    }

    fun syncInstallPermissionOnResume(canRequestPackageInstalls: Boolean) {
        val state = _uiState.value
        if (state.stage !is ExamStage.Entry) return
        val ready = state.updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return
        if (ready.needsInstallPermission && canRequestPackageInstalls && File(ready.apkFilePath).exists()) {
            _uiState.update {
                it.copy(updateDownloadState = ready.copy(needsInstallPermission = false))
            }
            _kioskCommands.tryEmit(KioskCommand.InstallApk(ready.apkFilePath))
        }
    }

    fun updateConnectivity(connected: Boolean) {
        val previouslyDisconnected = !_uiState.value.isConnected
        _uiState.update { it.copy(isConnected = connected) }
        if (connected && previouslyDisconnected) {
            flushPendingQueues()
        }
    }

    fun updateSecurityReport(report: DeviceSecurityReport) {
        _uiState.update { it.copy(securityReport = report) }
        val stage = _uiState.value.stage
        if (stage is ExamStage.InProgress && !stage.isSubmitting) {
            if (report.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                wasLockTaskObservedActive = true
            } else if (wasLockTaskObservedActive) {
                wasLockTaskObservedActive = false
                reportViolation(
                    violationType = "EXIT_LOCK_TASK",
                    detail = "Siswa melepas mode Screen Pinning / Lock Task saat ujian berlangsung"
                )
            }

            if (report.hasExternalDisplay) {
                if (!wasExternalDisplayObserved) {
                    wasExternalDisplayObserved = true
                    val names = report.externalDisplayNames.joinToString(", ").ifBlank { "Eksternal" }
                    reportViolation(
                        violationType = "EXTERNAL_DISPLAY",
                        detail = "Terdeteksi layar eksternal / screen mirroring ($names) saat ujian berlangsung"
                    )
                }
            } else {
                wasExternalDisplayObserved = false
            }

            if (enforceStrictHardwareChecks && report.isDebuggerOrAdbActive) {
                if (!wasDebuggerObserved) {
                    wasDebuggerObserved = true
                    reportViolation(
                        violationType = "ADB_DEBUGGING_ACTIVE",
                        detail = "USB Debugging / Wireless ADB aktif saat ujian berlangsung"
                    )
                }
            } else {
                wasDebuggerObserved = false
            }

            if (report.isRootedOrHooked) {
                if (!wasRootOrHookObserved) {
                    wasRootOrHookObserved = true
                    reportViolation(
                        violationType = "TAMPER_DETECTED",
                        detail = "Terdeteksi perangkat root atau hooking framework saat ujian berlangsung"
                    )
                }
            } else {
                wasRootOrHookObserved = false
            }
        } else {
            wasLockTaskObservedActive = false
            wasExternalDisplayObserved = false
            wasDebuggerObserved = false
            wasRootOrHookObserved = false
        }
    }

    // --- Entry Screen Actions ---

    fun dismissSessionNotice() {
        updateEntry { copy(sessionNotice = null) }
    }

    fun setEntryMode(mode: EntryMode) {
        updateEntry {
            val shouldPause = mode != EntryMode.QR_SCAN || resolvedPackage != null
            copy(
                entryMode = mode,
                resolveError = null,
                verifyError = null,
                sessionNotice = null,
                isScannerPaused = shouldPause
            )
        }
    }

    fun onTokenChanged(value: String) {
        val sanitized = value.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(16)
        updateEntry {
            copy(
                tokenInput = sanitized,
                resolveError = null,
                verifyError = null
            )
        }
    }

    fun onNisChanged(value: String) {
        val sanitized = value.filter { !it.isWhitespace() }.take(32)
        updateEntry { copy(nisInput = sanitized, verifyError = null) }
    }

    fun onPinChanged(value: String) {
        val sanitized = value.filter { it.isDigit() }.take(12)
        updateEntry { copy(pinInput = sanitized, verifyError = null) }
    }

    fun resumeQrScanner() {
        updateEntry { copy(isScannerPaused = false, resolveError = null) }
    }

    fun pauseQrScanner() {
        updateEntry { copy(isScannerPaused = true) }
    }

    fun onQrScanned(rawQr: String) {
        val entry = _uiState.value.stage as? ExamStage.Entry ?: return
        if (entry.isScannerPaused || entry.isResolvingPackage) return

        updateEntry { copy(isScannerPaused = true, resolveError = null, verifyError = null) }

        when (val parsed = repository.parseQrContent(rawQr)) {
            is QrParseResult.Token -> {
                updateEntry { copy(tokenInput = parsed.token) }
                resolveToken(parsed.token, keepScannerPausedOnError = true)
            }
            is QrParseResult.EncryptedPayload -> {
                decodeQrPayload(parsed.qrPayload)
            }
        }
    }

    fun resolveManualToken() {
        val entry = _uiState.value.stage as? ExamStage.Entry ?: return
        val token = entry.tokenInput.trim().uppercase()
        if (token.isEmpty()) {
            updateEntry { copy(resolveError = "Masukkan token ujian terlebih dahulu.") }
            return
        }
        resolveToken(token, keepScannerPausedOnError = false)
    }

    private fun resolveToken(token: String, keepScannerPausedOnError: Boolean) {
        viewModelScope.launch {
            updateEntry { copy(isResolvingPackage = true, resolveError = null, verifyError = null) }
            when (val res = repository.resolveToken(token)) {
                is ApiResult.Success -> {
                    val pkg = res.data.packageInfo
                    updateEntry {
                        copy(
                            isResolvingPackage = false,
                            resolvedPackage = pkg,
                            lastResolvedToken = token,
                            lastQrPayload = null,
                            resolveError = if (!pkg.isActive) "Paket ujian ini belum/tidak aktif." else null,
                            isScannerPaused = true
                        )
                    }
                }
                else -> {
                    val baseError = extractMessage(res)
                    val detailedError = if (keepScannerPausedOnError) {
                        "$baseError (Token terbaca: $token)"
                    } else {
                        baseError
                    }
                    updateEntry {
                        copy(
                            isResolvingPackage = false,
                            resolvedPackage = null,
                            resolveError = detailedError,
                            isScannerPaused = keepScannerPausedOnError
                        )
                    }
                }
            }
        }
    }

    private fun decodeQrPayload(qrPayload: String) {
        viewModelScope.launch {
            updateEntry { copy(isResolvingPackage = true, resolveError = null, verifyError = null) }
            when (val res = repository.decodeQr(qrPayload)) {
                is ApiResult.Success -> {
                    val pkg = res.data.packageInfo
                    updateEntry {
                        copy(
                            isResolvingPackage = false,
                            resolvedPackage = pkg,
                            lastQrPayload = qrPayload,
                            lastResolvedToken = null,
                            resolveError = if (!pkg.isActive) "Paket ujian ini belum/tidak aktif." else null,
                            isScannerPaused = true
                        )
                    }
                }
                else -> {
                    updateEntry {
                        copy(
                            isResolvingPackage = false,
                            resolvedPackage = null,
                            resolveError = extractMessage(res),
                            isScannerPaused = true
                        )
                    }
                }
            }
        }
    }

    fun clearResolvedPackage() {
        updateEntry {
            copy(
                resolvedPackage = null,
                lastQrPayload = null,
                lastResolvedToken = null,
                resolveError = null,
                verifyError = null,
                isScannerPaused = entryMode != EntryMode.QR_SCAN
            )
        }
    }

    fun verifyAndStartExam() {
        val entry = _uiState.value.stage as? ExamStage.Entry ?: return
        val report = _uiState.value.securityReport
        val securityBlocks = report?.securityBlockReasons(enforceStrictHardwareChecks).orEmpty()
        if (securityBlocks.isNotEmpty()) {
            updateEntry { copy(verifyError = securityBlocks.first()) }
            return
        }
        val pkg = entry.resolvedPackage
        if (pkg == null) {
            updateEntry { copy(verifyError = "Validasi Token Ujian atau Scan QR terlebih dahulu.") }
            return
        }
        if (!pkg.isActive) {
            updateEntry { copy(verifyError = "Paket ujian belum diaktifkan oleh guru.") }
            return
        }
        val nis = entry.nisInput.trim()
        val pin = entry.pinInput.trim()
        if (nis.isEmpty() || pin.isEmpty()) {
            updateEntry { copy(verifyError = "NIS dan PIN Semester wajib diisi.") }
            return
        }

        val request = VerifyRequest(
            qrPayload = entry.lastQrPayload,
            packageId = pkg.id,
            tokenUjian = entry.lastResolvedToken ?: entry.tokenInput.trim().takeIf { it.isNotEmpty() },
            nis = nis,
            pinSemester = pin,
            deviceId = report?.deviceId ?: "unknown-android",
            sessionInfo = report?.sessionInfo ?: "ExambroPro Android"
        )
        lastSubmittedVerifyRequest = request

        viewModelScope.launch {
            updateEntry { copy(isVerifying = true, verifyError = null) }
            when (val verifyResult = repository.verifyParticipant(request)) {
                is ApiResult.Success -> {
                    val data = verifyResult.data
                    when (data.status) {
                        "LOCKED_VIOLATION" -> {
                            _uiState.update {
                                it.copy(
                                    stage = ExamStage.Locked(
                                        student = data.student,
                                        packageInfo = data.packageInfo,
                                        violationCount = data.packageInfo.effectiveMaxViolations,
                                        maxViolationsAllowed = data.packageInfo.effectiveMaxViolations,
                                        lockReason = "Sesi Anda sedang terkunci akibat pelanggaran."
                                    )
                                )
                            }
                        }
                        "SUBMITTED" -> {
                            loadExamSession(fallbackStudent = data.student, fallbackPackage = data.packageInfo)
                        }
                        else -> {
                            loadExamSession(fallbackStudent = data.student, fallbackPackage = data.packageInfo)
                        }
                    }
                }
                is ApiResult.Locked -> {
                    _uiState.update {
                        it.copy(
                            stage = ExamStage.Locked(
                                student = StudentInfo(nis = nis, name = "Peserta ($nis)"),
                                packageInfo = pkg,
                                violationCount = verifyResult.violationCount ?: pkg.effectiveMaxViolations,
                                maxViolationsAllowed = verifyResult.maxViolationsAllowed ?: pkg.effectiveMaxViolations,
                                lockReason = verifyResult.detail ?: verifyResult.message
                            )
                        )
                    }
                }
                is ApiResult.AlreadySubmitted -> {
                    updateEntry {
                        copy(
                            isVerifying = false,
                            verifyError = verifyResult.message
                        )
                    }
                }
                else -> {
                    updateEntry {
                        copy(
                            isVerifying = false,
                            verifyError = extractMessage(verifyResult)
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadExamSession(
        fallbackStudent: StudentInfo? = null,
        fallbackPackage: PackagePreview? = null
    ) {
        when (val sessionRes = repository.getExamSession()) {
            is ApiResult.Success -> {
                val session = sessionRes.data
                val student = session.student ?: fallbackStudent ?: StudentInfo()
                val pkg = session.packageInfo ?: fallbackPackage ?: PackagePreview()

                when (session.status) {
                    "SUBMITTED" -> {
                        timerJob?.cancel()
                        sessionSyncJob?.cancel()
                        val totalQ = session.result?.totalQuestions?.takeIf { it > 0 }
                            ?: session.questions.size.takeIf { it > 0 }
                            ?: pkg.questionCount
                        val answeredQ = if (session.questions.isNotEmpty() || session.answers.isNotEmpty()) {
                            session.answers.size
                        } else {
                            null
                        }
                        _uiState.update {
                            it.copy(
                                stage = ExamStage.Submitted(
                                    student = student,
                                    packageInfo = pkg,
                                    result = session.result ?: ExamResult(totalQuestions = totalQ),
                                    answeredCount = answeredQ,
                                    totalQuestions = totalQ,
                                    submittedAtMillis = normalizeEpochMillis(session.result?.submittedAt)
                                        ?: System.currentTimeMillis()
                                )
                            )
                        }
                        _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
                    }
                    "LOCKED_VIOLATION" -> {
                        timerJob?.cancel()
                        sessionSyncJob?.cancel()
                        _uiState.update {
                            it.copy(
                                stage = ExamStage.Locked(
                                    student = student,
                                    packageInfo = pkg,
                                    violationCount = session.violationCount,
                                    maxViolationsAllowed = session.maxViolationsAllowed,
                                    lockReason = "Sesi ujian terkunci karena melewati batas pelanggaran."
                                )
                            )
                        }
                    }
                    else -> {
                        val mappedAnswers = session.answers.mapNotNull { (key, value) ->
                            key.toIntOrNull()?.let { qId -> qId to value }
                        }.toMap()
                        val sortedQuestions = session.questions.sortedBy { it.displayNumber }

                        _uiState.update {
                            it.copy(
                                stage = ExamStage.InProgress(
                                    student = student,
                                    packageInfo = pkg,
                                    questions = sortedQuestions,
                                    currentQuestionIndex = 0,
                                    selectedAnswers = mappedAnswers,
                                    remainingSeconds = session.remainingSeconds.coerceAtLeast(0),
                                    violationCount = session.violationCount,
                                    maxViolationsAllowed = session.maxViolationsAllowed
                                )
                            )
                        }
                        startServerSyncedTimer(session.remainingSeconds)
                        startSessionStatusPolling()
                        _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
                        emitStartLockTask()
                    }
                }
            }
            is ApiResult.Locked -> {
                timerJob?.cancel()
                sessionSyncJob?.cancel()
                _uiState.update {
                    it.copy(
                        stage = ExamStage.Locked(
                            student = fallbackStudent,
                            packageInfo = fallbackPackage,
                            violationCount = sessionRes.violationCount ?: (fallbackPackage?.effectiveMaxViolations ?: 3),
                            maxViolationsAllowed = sessionRes.maxViolationsAllowed ?: (fallbackPackage?.effectiveMaxViolations ?: 3),
                            lockReason = sessionRes.detail ?: sessionRes.message
                        )
                    )
                }
            }
            is ApiResult.Unauthorized -> {
                val activeStage = _uiState.value.stage
                if (activeStage is ExamStage.InProgress || activeStage is ExamStage.Locked) {
                    handleSessionTerminated(sessionRes.message)
                } else {
                    updateEntry {
                        copy(
                            isVerifying = false,
                            verifyError = extractMessage(sessionRes)
                        )
                    }
                }
            }
            else -> {
                updateEntry {
                    copy(
                        isVerifying = false,
                        verifyError = extractMessage(sessionRes)
                    )
                }
            }
        }
    }

    // --- Exam InProgress Actions ---

    private fun startServerSyncedTimer(initialRemainingSeconds: Int) {
        timerJob?.cancel()
        val targetElapsedRealtimeMs = SystemClock.elapsedRealtime() + initialRemainingSeconds.coerceAtLeast(0) * 1000L
        timerJob = viewModelScope.launch {
            while (true) {
                val stage = _uiState.value.stage
                if (stage !is ExamStage.InProgress) break

                val secsLeft = ((targetElapsedRealtimeMs - SystemClock.elapsedRealtime()) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)

                updateInProgress { copy(remainingSeconds = secsLeft) }

                if (secsLeft <= 0) {
                    submitExam(isAutoTimeout = true)
                    break
                }
                delay(1000L)
            }
        }
    }

    private fun startSessionStatusPolling() {
        sessionSyncJob?.cancel()
        if (sessionSyncIntervalMs <= 0L) return
        sessionSyncJob = viewModelScope.launch {
            while (true) {
                delay(sessionSyncIntervalMs)
                val current = _uiState.value.stage as? ExamStage.InProgress ?: break
                if (current.isSubmitting || !_uiState.value.isConnected) continue

                when (val res = repository.getExamSession()) {
                    is ApiResult.Unauthorized -> {
                        handleSessionTerminated(res.message)
                        break
                    }
                    is ApiResult.Locked -> {
                        transitionToLocked(
                            violationCount = res.violationCount,
                            maxAllowed = res.maxViolationsAllowed,
                            reason = res.detail ?: res.message
                        )
                        break
                    }
                    is ApiResult.AlreadySubmitted -> {
                        loadExamSession(current.student, current.packageInfo)
                        break
                    }
                    is ApiResult.Success -> {
                        val session = res.data
                        when (session.status) {
                            "SUBMITTED" -> {
                                loadExamSession(current.student, current.packageInfo)
                                break
                            }
                            "LOCKED_VIOLATION" -> {
                                transitionToLocked(
                                    violationCount = session.violationCount,
                                    maxAllowed = session.maxViolationsAllowed,
                                    reason = "Sesi ujian terkunci karena melewati batas pelanggaran."
                                )
                                break
                            }
                            "IN_PROGRESS" -> {
                                val latest = _uiState.value.stage as? ExamStage.InProgress ?: break
                                if (!latest.isSubmitting) {
                                    val serverRemaining = session.remainingSeconds.coerceAtLeast(0)
                                    val drift = kotlin.math.abs(latest.remainingSeconds - serverRemaining)
                                    updateInProgress {
                                        copy(
                                            violationCount = maxOf(violationCount, session.violationCount),
                                            maxViolationsAllowed = session.maxViolationsAllowed,
                                            remainingSeconds = if (drift > 3) serverRemaining else remainingSeconds
                                        )
                                    }
                                    if (drift > 3) {
                                        startServerSyncedTimer(serverRemaining)
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun selectAnswer(questionId: Int, originalKey: String) {
        val current = _uiState.value.stage as? ExamStage.InProgress ?: return
        if (current.isSubmitting) return

        // Optimistic UI update using originalKey for backend grading accuracy
        updateInProgress {
            copy(
                selectedAnswers = selectedAnswers + (questionId to originalKey),
                pendingSyncQuestionIds = pendingSyncQuestionIds + questionId,
                saveSyncStatus = SaveSyncStatus.SAVING,
                submitError = null
            )
        }

        viewModelScope.launch {
            answerFlushMutex.withLock {
                pendingAnswerQueue[questionId] = originalKey
            }
            flushPendingAnswers()
        }
    }

    fun toggleDoubtful(questionId: Int) {
        updateInProgress {
            val updated = if (doubtfulQuestions.contains(questionId)) {
                doubtfulQuestions - questionId
            } else {
                doubtfulQuestions + questionId
            }
            copy(doubtfulQuestions = updated)
        }
    }

    fun navigateToQuestion(index: Int) {
        updateInProgress {
            val clamped = index.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
            copy(currentQuestionIndex = clamped, showQuestionGridSheet = false)
        }
    }

    fun nextQuestion() {
        val current = _uiState.value.stage as? ExamStage.InProgress ?: return
        if (current.currentQuestionIndex < current.questions.lastIndex) {
            navigateToQuestion(current.currentQuestionIndex + 1)
        } else {
            openSubmitDialog()
        }
    }

    fun previousQuestion() {
        val current = _uiState.value.stage as? ExamStage.InProgress ?: return
        if (current.currentQuestionIndex > 0) {
            navigateToQuestion(current.currentQuestionIndex - 1)
        }
    }

    fun setQuestionGridVisible(visible: Boolean) {
        updateInProgress { copy(showQuestionGridSheet = visible) }
    }

    fun openSubmitDialog() {
        updateInProgress { copy(showSubmitDialog = true, submitError = null) }
    }

    fun dismissSubmitDialog() {
        updateInProgress { copy(showSubmitDialog = false) }
    }

    fun dismissViolationWarning() {
        updateInProgress { copy(lastViolationWarning = null) }
    }

    fun requestLockTaskPinning() {
        emitStartLockTask()
    }

    private fun emitStartLockTask() {
        _kioskCommands.tryEmit(KioskCommand.StartLockTask)
    }

    fun openSecuritySettingsForPinning() {
        val state = _uiState.value
        if (state.stage is ExamStage.InProgress && state.securityReport?.isLockTaskActive != true) {
            _kioskCommands.tryEmit(KioskCommand.OpenSecuritySettings)
        }
    }

    fun notifySecuritySettingsUnavailable() {
        _kioskCommands.tryEmit(
            KioskCommand.ShowNotice("Buka Pengaturan > Keamanan di HP Anda dan aktifkan Sematkan Aplikasi.")
        )
    }

    fun notifyBackBlocked() {
        _kioskCommands.tryEmit(KioskCommand.ShowNotice("Tombol Kembali dinonaktifkan selama ujian berlangsung."))
    }

    private fun flushPendingQueues() {
        viewModelScope.launch {
            flushPendingViolations()
            flushPendingAnswers()
        }
    }

    private suspend fun flushPendingAnswers() {
        answerFlushMutex.withLock {
            while (pendingAnswerQueue.isNotEmpty()) {
                if (_uiState.value.stage !is ExamStage.InProgress) {
                    pendingAnswerQueue.clear()
                    return
                }
                val entry = pendingAnswerQueue.entries.first()
                val qId = entry.key
                val selected = entry.value

                when (val res = repository.submitAnswer(qId, selected)) {
                    is ApiResult.Success -> {
                        // Only remove if user hasn't picked a newer option for this question while request was in flight
                        if (pendingAnswerQueue[qId] == selected) {
                            pendingAnswerQueue.remove(qId)
                        }
                        val remainingPending = pendingAnswerQueue.keys.toSet()
                        val serverRemaining = res.data.remainingSeconds
                        updateInProgress {
                            copy(
                                pendingSyncQuestionIds = remainingPending,
                                saveSyncStatus = if (remainingPending.isEmpty()) SaveSyncStatus.SAVED else SaveSyncStatus.SAVING,
                                remainingSeconds = serverRemaining ?: remainingSeconds
                            )
                        }
                        if (serverRemaining != null) {
                            startServerSyncedTimer(serverRemaining)
                        }
                    }
                    is ApiResult.Locked -> {
                        pendingAnswerQueue.clear()
                        transitionToLocked(
                            violationCount = res.violationCount,
                            maxAllowed = res.maxViolationsAllowed,
                            reason = res.detail ?: res.message
                        )
                        return
                    }
                    is ApiResult.AlreadySubmitted -> {
                        pendingAnswerQueue.clear()
                        loadExamSession()
                        return
                    }
                    is ApiResult.Unauthorized -> {
                        pendingAnswerQueue.clear()
                        handleSessionTerminated(res.message)
                        return
                    }
                    is ApiResult.NetworkError -> {
                        updateInProgress {
                            copy(
                                pendingSyncQuestionIds = pendingAnswerQueue.keys.toSet(),
                                saveSyncStatus = SaveSyncStatus.OFFLINE_QUEUED
                            )
                        }
                        return
                    }
                    else -> {
                        pendingAnswerQueue.remove(qId)
                        updateInProgress {
                            copy(
                                pendingSyncQuestionIds = pendingAnswerQueue.keys.toSet(),
                                saveSyncStatus = SaveSyncStatus.ERROR
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Anti-Cheat Violation Reporting ---

    fun reportViolation(violationType: String, detail: String) {
        val current = _uiState.value.stage as? ExamStage.InProgress ?: return
        if (current.isSubmitting) return

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastViolationReportElapsedMs < 1800L &&
            (violationType == "FOCUS_LOST" || violationType == "BACKGROUND_ATTEMPT")
        ) {
            // Avoid double-counting the exact same Home/Recent-apps transition across lifecycle callbacks
            return
        }
        lastViolationReportElapsedMs = nowElapsed

        viewModelScope.launch {
            sendViolation(violationType, detail)
        }
    }

    private suspend fun sendViolation(violationType: String, detail: String) {
        when (val res = repository.reportViolation(violationType, detail)) {
            is ApiResult.Success -> {
                val data = res.data
                if (data.locked || data.status == "LOCKED_VIOLATION") {
                    transitionToLocked(
                        violationCount = data.violationCount,
                        maxAllowed = data.maxViolationsAllowed,
                        reason = detail
                    )
                } else {
                    updateInProgress {
                        copy(
                            violationCount = data.violationCount,
                            maxViolationsAllowed = data.maxViolationsAllowed,
                            lastViolationWarning = "Peringatan pelanggaran (${data.violationCount}/${data.maxViolationsAllowed}): $detail"
                        )
                    }
                }
            }
            is ApiResult.Locked -> {
                transitionToLocked(
                    violationCount = res.violationCount,
                    maxAllowed = res.maxViolationsAllowed,
                    reason = res.detail ?: res.message
                )
            }
            is ApiResult.AlreadySubmitted -> {
                loadExamSession()
            }
            is ApiResult.Unauthorized -> {
                pendingViolationQueue.clear()
                handleSessionTerminated(res.message)
            }
            is ApiResult.NetworkError -> {
                pendingViolationQueue.add(violationType to detail)
            }
            else -> Unit
        }
    }

    private suspend fun flushPendingViolations() {
        if (pendingViolationQueue.isEmpty()) return
        val snapshot = pendingViolationQueue.toList()
        pendingViolationQueue.clear()
        for ((type, detail) in snapshot) {
            if (_uiState.value.stage !is ExamStage.InProgress) break
            sendViolation(type, detail)
        }
    }

    private fun transitionToLocked(violationCount: Int?, maxAllowed: Int?, reason: String) {
        timerJob?.cancel()
        sessionSyncJob?.cancel()
        val current = _uiState.value.stage as? ExamStage.InProgress
        _uiState.update {
            it.copy(
                stage = ExamStage.Locked(
                    student = current?.student,
                    packageInfo = current?.packageInfo,
                    violationCount = violationCount ?: ((current?.violationCount ?: 0) + 1),
                    maxViolationsAllowed = maxAllowed ?: (current?.maxViolationsAllowed ?: 3),
                    lockReason = reason
                )
            )
        }
    }

    // --- Submit Exam ---

    fun submitExam(isAutoTimeout: Boolean = false) {
        val current = _uiState.value.stage as? ExamStage.InProgress ?: return
        if (current.isSubmitting) return

        viewModelScope.launch {
            updateInProgress { copy(isSubmitting = true, showSubmitDialog = false, submitError = null) }

            // Flush any queued offline answers first
            flushPendingAnswers()
            if (_uiState.value.stage !is ExamStage.InProgress) return@launch

            when (val res = repository.submitExam()) {
                is ApiResult.Success -> {
                    timerJob?.cancel()
                    sessionSyncJob?.cancel()
                    val data = res.data
                    val totalQ = data.totalQuestions.takeIf { it > 0 } ?: current.questions.size
                    _uiState.update {
                        it.copy(
                            stage = ExamStage.Submitted(
                                student = current.student,
                                packageInfo = current.packageInfo,
                                result = ExamResult(
                                    score = data.score,
                                    correctCount = data.correctCount,
                                    totalQuestions = totalQ
                                ),
                                answeredCount = current.answeredCount,
                                totalQuestions = totalQ,
                                submittedAtMillis = System.currentTimeMillis()
                            )
                        )
                    }
                    _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
                }
                is ApiResult.Locked -> {
                    transitionToLocked(
                        violationCount = res.violationCount,
                        maxAllowed = res.maxViolationsAllowed,
                        reason = res.detail ?: res.message
                    )
                }
                is ApiResult.AlreadySubmitted -> {
                    loadExamSession(current.student, current.packageInfo)
                }
                is ApiResult.Unauthorized -> {
                    handleSessionTerminated(res.message)
                }
                else -> {
                    if (isAutoTimeout) {
                        // Try refreshing session in case server auto-submitted on expiration
                        loadExamSession(current.student, current.packageInfo)
                    } else {
                        updateInProgress {
                            copy(
                                isSubmitting = false,
                                submitError = extractMessage(res)
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Locked Screen Actions ---

    fun checkUnlockStatus() {
        val locked = _uiState.value.stage as? ExamStage.Locked ?: return
        if (locked.isCheckingUnlock) return

        viewModelScope.launch {
            updateLocked { copy(isCheckingUnlock = true, unlockMessage = null) }

            if (repository.getSessionToken() == null && lastSubmittedVerifyRequest != null) {
                when (val verifyRes = repository.verifyParticipant(lastSubmittedVerifyRequest!!)) {
                    is ApiResult.Success -> {
                        if (verifyRes.data.status == "LOCKED_VIOLATION") {
                            updateLocked {
                                copy(
                                    isCheckingUnlock = false,
                                    unlockMessage = "Sesi masih terkunci. Tunggu pengawas membuka kunci di Live Monitoring."
                                )
                            }
                        } else {
                            loadExamSession(verifyRes.data.student, verifyRes.data.packageInfo)
                        }
                    }
                    is ApiResult.Locked -> {
                        updateLocked {
                            copy(
                                isCheckingUnlock = false,
                                unlockMessage = "Sesi masih terkunci oleh sistem pengawasan."
                            )
                        }
                    }
                    else -> {
                        updateLocked {
                            copy(
                                isCheckingUnlock = false,
                                unlockMessage = extractMessage(verifyRes)
                            )
                        }
                    }
                }
                return@launch
            }

            when (val res = repository.getExamSession()) {
                is ApiResult.Success -> {
                    val session = res.data
                    when (session.status) {
                        "IN_PROGRESS" -> {
                            val mappedAnswers = session.answers.mapNotNull { (k, v) ->
                                k.toIntOrNull()?.let { it to v }
                            }.toMap()
                            val sortedQuestions = session.questions.sortedBy { it.displayNumber }
                            _uiState.update {
                                it.copy(
                                    stage = ExamStage.InProgress(
                                        student = session.student ?: locked.student ?: StudentInfo(),
                                        packageInfo = session.packageInfo ?: locked.packageInfo ?: PackagePreview(),
                                        questions = sortedQuestions,
                                        selectedAnswers = mappedAnswers,
                                        remainingSeconds = session.remainingSeconds.coerceAtLeast(0),
                                        violationCount = session.violationCount,
                                        maxViolationsAllowed = session.maxViolationsAllowed
                                    )
                                )
                            }
                            startServerSyncedTimer(session.remainingSeconds)
                            startSessionStatusPolling()
                            _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
                            emitStartLockTask()
                        }
                        "SUBMITTED" -> {
                            val resolvedPkg = session.packageInfo ?: locked.packageInfo
                            val totalQ = session.result?.totalQuestions?.takeIf { it > 0 }
                                ?: session.questions.size.takeIf { it > 0 }
                                ?: (resolvedPkg?.questionCount ?: 0)
                            val answeredQ = if (session.questions.isNotEmpty() || session.answers.isNotEmpty()) {
                                session.answers.size
                            } else {
                                null
                            }
                            _uiState.update {
                                it.copy(
                                    stage = ExamStage.Submitted(
                                        student = session.student ?: locked.student,
                                        packageInfo = resolvedPkg,
                                        result = session.result ?: ExamResult(totalQuestions = totalQ),
                                        answeredCount = answeredQ,
                                        totalQuestions = totalQ,
                                        submittedAtMillis = normalizeEpochMillis(session.result?.submittedAt)
                                            ?: System.currentTimeMillis()
                                    )
                                )
                            }
                            _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
                        }
                        else -> {
                            updateLocked {
                                copy(
                                    isCheckingUnlock = false,
                                    violationCount = session.violationCount,
                                    maxViolationsAllowed = session.maxViolationsAllowed,
                                    unlockMessage = "Sesi masih terkunci. Silakan minta pengawas membuka kunci terlebih dahulu."
                                )
                            }
                        }
                    }
                }
                is ApiResult.Locked -> {
                    updateLocked {
                        copy(
                            isCheckingUnlock = false,
                            unlockMessage = "Sesi masih terkunci oleh pengawas."
                        )
                    }
                }
                is ApiResult.Unauthorized -> {
                    handleSessionTerminated(res.message)
                }
                else -> {
                    updateLocked {
                        copy(
                            isCheckingUnlock = false,
                            unlockMessage = extractMessage(res)
                        )
                    }
                }
            }
        }
    }

    private fun handleSessionTerminated(reasonMessage: String) {
        val currentStage = _uiState.value.stage
        if (currentStage !is ExamStage.InProgress && currentStage !is ExamStage.Locked) return

        timerJob?.cancel()
        sessionSyncJob?.cancel()
        pendingAnswerQueue.clear()
        pendingViolationQueue.clear()
        wasLockTaskObservedActive = false
        wasExternalDisplayObserved = false
        wasDebuggerObserved = false
        wasRootOrHookObserved = false
        repository.setSessionToken(null)
        lastSubmittedVerifyRequest = null

        val notice = if (reasonMessage.isNotBlank() &&
            reasonMessage != "Sesi tidak valid atau telah kedaluwarsa." &&
            reasonMessage != "Akses ditolak oleh server ujian."
        ) {
            "Sesi ujian dihentikan: $reasonMessage Silakan login ulang."
        } else {
            "Sesi ujian diputus oleh pengawas (Ganti HP / sesi kedaluwarsa). Silakan login ulang."
        }

        _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
        _kioskCommands.tryEmit(KioskCommand.StopLockTask)
        _kioskCommands.tryEmit(KioskCommand.ShowNotice(notice))
        _uiState.update { it.copy(stage = ExamStage.Entry(sessionNotice = notice)) }
    }

    // --- Result Screen Actions ---

    fun exitExamMode() {
        timerJob?.cancel()
        sessionSyncJob?.cancel()
        pendingAnswerQueue.clear()
        pendingViolationQueue.clear()
        wasLockTaskObservedActive = false
        wasExternalDisplayObserved = false
        wasDebuggerObserved = false
        wasRootOrHookObserved = false
        repository.setSessionToken(null)
        lastSubmittedVerifyRequest = null
        _kioskCommands.tryEmit(KioskCommand.ClearClipboard)
        _kioskCommands.tryEmit(KioskCommand.StopLockTask)
        _uiState.update { it.copy(stage = ExamStage.Entry()) }
    }

    private inline fun updateEntry(transform: ExamStage.Entry.() -> ExamStage.Entry) {
        _uiState.update { state ->
            val current = state.stage as? ExamStage.Entry ?: return@update state
            state.copy(stage = current.transform())
        }
    }

    private inline fun updateInProgress(transform: ExamStage.InProgress.() -> ExamStage.InProgress) {
        _uiState.update { state ->
            val current = state.stage as? ExamStage.InProgress ?: return@update state
            state.copy(stage = current.transform())
        }
    }

    private inline fun updateLocked(transform: ExamStage.Locked.() -> ExamStage.Locked) {
        _uiState.update { state ->
            val current = state.stage as? ExamStage.Locked ?: return@update state
            state.copy(stage = current.transform())
        }
    }

    private fun extractMessage(result: ApiResult<*>): String = when (result) {
        is ApiResult.Locked -> result.message
        is ApiResult.AlreadySubmitted -> result.message
        is ApiResult.Unauthorized -> result.message
        is ApiResult.NetworkError -> result.message
        is ApiResult.HttpError -> result.message
        is ApiResult.Success -> ""
    }

    private fun normalizeEpochMillis(rawTimestamp: Long?): Long? {
        if (rawTimestamp == null || rawTimestamp <= 0L) return null
        return if (rawTimestamp < 10_000_000_000L) rawTimestamp * 1000L else rawTimestamp
    }

    override fun onCleared() {
        timerJob?.cancel()
        sessionSyncJob?.cancel()
        updateDownloadJob?.cancel()
        super.onCleared()
    }
}
