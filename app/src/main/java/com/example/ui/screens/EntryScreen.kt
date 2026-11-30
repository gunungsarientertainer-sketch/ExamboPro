package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PackagePreview
import com.example.data.remote.AvailableUpdate
import com.example.security.DeviceSecurityReport
import com.example.ui.EntryMode
import com.example.ui.ExamStage
import com.example.ui.UpdateDownloadState
import com.example.ui.components.QrScannerView
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyHeaderBottom
import com.example.ui.theme.NavyHeaderTop

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryScreen(
    state: ExamStage.Entry,
    isConnected: Boolean,
    securityReport: DeviceSecurityReport?,
    availableUpdate: AvailableUpdate?,
    showUpdateDialog: Boolean,
    updateDownloadState: UpdateDownloadState,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onStartUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onEntryModeSelected: (EntryMode) -> Unit,
    onTokenChanged: (String) -> Unit,
    onResolveToken: () -> Unit,
    onQrScanned: (String) -> Unit,
    onResumeScanner: () -> Unit,
    onPauseScanner: () -> Unit,
    onClearPackage: () -> Unit,
    onNisChanged: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    onVerifyAndStart: () -> Unit,
    onDismissSessionNotice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var pinVisible by remember { mutableStateOf(false) }
    var showExamRulesDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(scrollState)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Branded Dark Navy Kiosk Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(NavyHeaderTop, NavyHeaderBottom)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2563EB).copy(alpha = 0.22f))
                            .border(1.dp, Color(0xFF60A5FA).copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Logo ExambroPro",
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ExambroPro",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "ExamFlow Pro · Klien Ujian Mode Kiosk",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                // Device Readiness Badges
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReadinessChip(
                        icon = if (isConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        label = if (isConnected) "Server Terhubung" else "Offline",
                        containerColor = if (isConnected) Color(0xFF065F46) else Color(0xFF991B1B),
                        contentColor = Color.White
                    )
                    ReadinessChip(
                        icon = Icons.Filled.Lock,
                        label = securityReport?.lockTaskLabel ?: "Kiosk Siap",
                        containerColor = Color(0xFF1E3A8A),
                        contentColor = Color(0xFFDBEAFE)
                    )
                    if (securityReport?.hasHardwareRisk == true) {
                        val flags = buildList {
                            if (securityReport.isRootedOrHooked) add("Root/Hook")
                            if (securityReport.hasExternalDisplay) add("Layar Eksternal")
                            if (securityReport.isDebuggerOrAdbActive) add("USB Debug")
                            if (securityReport.isEmulator) add("Emulator")
                        }
                        ReadinessChip(
                            icon = Icons.Filled.WarningAmber,
                            label = flags.joinToString(" · "),
                            containerColor = if (securityReport.isRootedOrHooked || securityReport.hasExternalDisplay) {
                                Color(0xFF991B1B)
                            } else {
                                Color(0xFF92400E)
                            },
                            contentColor = Color(0xFFFEF3C7)
                        )
                    } else {
                        ReadinessChip(
                            icon = Icons.Filled.VerifiedUser,
                            label = "Perangkat Aman",
                            containerColor = Color(0xFF1E293B),
                            contentColor = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        // Main Centered Content Container (Tablet & Handheld responsive)
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (availableUpdate != null) {
                val bannerSubtitle = when (updateDownloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val pct = updateDownloadState.progress?.let { "${(it * 100).toInt()}%" } ?: "..."
                        "Mengunduh pembaruan langsung ($pct)..."
                    }
                    is UpdateDownloadState.ReadyToInstall -> "Unduhan selesai. Ketuk untuk memasang pembaruan."
                    else -> "Ketuk untuk memperbarui langsung di dalam aplikasi."
                }
                val bannerAction = when (updateDownloadState) {
                    is UpdateDownloadState.Downloading -> "Proses"
                    is UpdateDownloadState.ReadyToInstall -> "Pasang"
                    else -> "Update"
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenUpdateDialog)
                        .testTag("update_available_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = "Pembaruan tersedia",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pembaruan Tersedia (v${availableUpdate.versionName})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = bannerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = bannerAction,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (!isConnected) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Tidak ada koneksi internet. Pastikan Wi-Fi atau data seluler aktif untuk verifikasi ujian.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            val securityBlockReasons = securityReport?.securityBlockReasons().orEmpty()
            if (securityBlockReasons.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hardware_security_block_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Pemeriksaan Keamanan Perangkat",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        securityBlockReasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            if (!state.sessionNotice.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_terminated_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = state.sessionNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onDismissSessionNotice,
                            modifier = Modifier.testTag("dismiss_session_notice_button")
                        ) {
                            Text("Tutup")
                        }
                    }
                }
            }

            // Step 1: QR Code or Manual Token
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "1. Pilih Metode Masuk Ujian",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = state.entryMode == EntryMode.QR_SCAN,
                            onClick = { onEntryModeSelected(EntryMode.QR_SCAN) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            icon = {},
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tab_scan_qr")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Scan QR",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        SegmentedButton(
                            selected = state.entryMode == EntryMode.MANUAL_TOKEN,
                            onClick = { onEntryModeSelected(EntryMode.MANUAL_TOKEN) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            icon = {},
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tab_manual_token")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Token Manual",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (state.entryMode == EntryMode.QR_SCAN) {
                        QrScannerView(
                            isCameraOn = !state.isScannerPaused,
                            hasResolvedPackage = state.resolvedPackage != null,
                            onQrDetected = onQrScanned,
                            onTurnOnCamera = onResumeScanner,
                            onTurnOffCamera = onPauseScanner
                        )
                        Text(
                            text = "Mendukung QR tautan (?token=...) maupun QR terenkripsi ExamFlow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = state.tokenInput,
                                onValueChange = onTokenChanged,
                                label = { Text("Token Ujian (cth. MTK8A1)") },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    letterSpacing = 2.sp
                                ),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        onResolveToken()
                                    }
                                ),
                                trailingIcon = {
                                    if (state.tokenInput.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onTokenChanged("") },
                                            modifier = Modifier.testTag("clear_token_button")
                                        ) {
                                            Icon(Icons.Filled.Clear, contentDescription = "Hapus token")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("token_input")
                            )

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onResolveToken()
                                },
                                enabled = !state.isResolvingPackage && state.tokenInput.isNotBlank(),
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .heightIn(min = 52.dp)
                                    .testTag("resolve_token_button")
                            ) {
                                if (state.isResolvingPackage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Cek")
                                }
                            }
                        }
                    }

                    if (state.isResolvingPackage && state.entryMode == EntryMode.QR_SCAN) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Memvalidasi paket ujian dari QR...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    AnimatedVisibility(visible = state.resolveError != null) {
                        ErrorBanner(message = state.resolveError.orEmpty())
                    }
                }
            }

            // Package Preview Card
            AnimatedVisibility(
                visible = state.resolvedPackage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                state.resolvedPackage?.let { pkg ->
                    PackagePreviewCard(
                        pkg = pkg,
                        onClear = onClearPackage
                    )
                }
            }

            // Step 2: Student Identity Verification
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "2. Verifikasi Identitas Peserta",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = state.nisInput,
                        onValueChange = onNisChanged,
                        label = { Text("Nomor Induk Siswa (NIS)") },
                        leadingIcon = {
                            Icon(Icons.Filled.Badge, contentDescription = null)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nis_input")
                    )

                    OutlinedTextField(
                        value = state.pinInput,
                        onValueChange = onPinChanged,
                        label = { Text("PIN Semester") },
                        leadingIcon = {
                            Icon(Icons.Filled.Password, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { pinVisible = !pinVisible },
                                modifier = Modifier.testTag("toggle_pin_visibility")
                            ) {
                                Icon(
                                    imageVector = if (pinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (pinVisible) "Sembunyikan PIN" else "Tampilkan PIN"
                                )
                            }
                        },
                        visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            letterSpacing = 2.sp
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                onVerifyAndStart()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_input")
                    )

                    AnimatedVisibility(visible = state.verifyError != null) {
                        ErrorBanner(message = state.verifyError.orEmpty())
                    }

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            onVerifyAndStart()
                        },
                        enabled = !state.isVerifying &&
                            securityBlockReasons.isEmpty() &&
                            state.resolvedPackage?.isActive == true &&
                            state.nisInput.isNotBlank() &&
                            state.pinInput.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("start_exam_button")
                    ) {
                        if (state.isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Memverifikasi & Memuat Soal...")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mulai / Lanjutkan Ujian",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }

                    Text(
                        text = "Dengan menekan Mulai, layar akan masuk ke Mode Kiosk (Screen Pinning) dan pengawasan pelanggaran aktif selama ujian.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = { showExamRulesDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("view_exam_rules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Lihat Tata Tertib Ujian",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }

    if (showExamRulesDialog) {
        ExamRulesDialog(onDismiss = { showExamRulesDialog = false })
    }

    if (showUpdateDialog && availableUpdate != null) {
        val isDownloading = updateDownloadState is UpdateDownloadState.Downloading
        AlertDialog(
            onDismissRequest = { if (!isDownloading) onDismissUpdateDialog() },
            icon = {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Pembaruan ExambroPro Tersedia",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Versi baru v${availableUpdate.versionName} sudah dirilis (versi terpasang: v${com.example.BuildConfig.VERSION_NAME}).",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    if (availableUpdate.releaseNotes.isNotBlank() && updateDownloadState is UpdateDownloadState.Idle) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = availableUpdate.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    when (updateDownloadState) {
                        is UpdateDownloadState.Idle -> Unit
                        is UpdateDownloadState.Downloading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (updateDownloadState.progress != null) {
                                    LinearProgressIndicator(
                                        progress = { updateDownloadState.progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .testTag("update_download_progress")
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .testTag("update_download_progress")
                                    )
                                }
                                val downloadedMb = updateDownloadState.downloadedBytes / (1024f * 1024f)
                                val downloadedText = "%.1f".format(downloadedMb)
                                val speedText = formatDownloadSpeed(updateDownloadState.bytesPerSecond)
                                val speedSuffix = if (speedText.isNotEmpty()) " · $speedText" else ""
                                val progressText = if (updateDownloadState.totalBytes > 0L && updateDownloadState.progress != null) {
                                    val totalMb = updateDownloadState.totalBytes / (1024f * 1024f)
                                    val totalText = "%.1f".format(totalMb)
                                    val pct = (updateDownloadState.progress * 100).toInt().coerceIn(0, 100)
                                    "Mengunduh pembaruan... $pct% ($downloadedText / $totalText MB$speedSuffix)"
                                } else {
                                    "Mengunduh pembaruan... $downloadedText MB$speedSuffix"
                                }
                                Text(
                                    text = progressText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (updateDownloadState.needsInstallPermission) {
                                        "Unduhan selesai! Ketuk 'Izinkan & Pasang' lalu aktifkan saklar 'Izinkan dari sumber ini' agar pemasangan berjalan otomatis."
                                    } else {
                                        "Berkas pembaruan siap dipasang. Ketuk 'Pasang Sekarang' bila jendela pemasangan belum muncul."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        is UpdateDownloadState.Failed -> {
                            ErrorBanner(message = updateDownloadState.message)
                        }
                    }
                }
            },
            confirmButton = {
                when (updateDownloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = onStartUpdate,
                            modifier = Modifier.testTag("download_update_button")
                        ) {
                            Text(if (availableUpdate.isDirectApk) "Perbarui Sekarang" else "Unduh Pembaruan")
                        }
                    }
                    is UpdateDownloadState.Downloading -> {
                        TextButton(
                            onClick = onCancelUpdateDownload,
                            modifier = Modifier.testTag("cancel_update_download_button")
                        ) {
                            Text("Batal")
                        }
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        Button(
                            onClick = onInstallUpdate,
                            modifier = Modifier.testTag("install_update_button")
                        ) {
                            Text(
                                if (updateDownloadState.needsInstallPermission) {
                                    "Izinkan & Pasang"
                                } else {
                                    "Pasang Sekarang"
                                }
                            )
                        }
                    }
                    is UpdateDownloadState.Failed -> {
                        Button(
                            onClick = onStartUpdate,
                            modifier = Modifier.testTag("retry_update_button")
                        ) {
                            Text("Coba Lagi")
                        }
                    }
                }
            },
            dismissButton = {
                if (!isDownloading) {
                    TextButton(
                        onClick = onDismissUpdateDialog,
                        modifier = Modifier.testTag("dismiss_update_button")
                    ) {
                        Text("Nanti")
                    }
                }
            }
        )
    }
}

@Composable
private fun ReadinessChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackagePreviewCard(
    pkg: PackagePreview,
    onClear: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                if (pkg.isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                RoundedCornerShape(18.dp)
            )
            .testTag("package_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (pkg.isActive) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = if (pkg.isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = if (pkg.isActive) "Paket Ujian Tervalidasi" else "Paket Tidak Aktif",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (pkg.isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("change_package_button")
                ) {
                    Text("Ganti")
                }
            }

            Text(
                text = pkg.title.ifBlank { "Paket Ujian #${pkg.id}" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PackageMetaBadge("Mapel", pkg.subjectName.ifBlank { "-" })
                PackageMetaBadge("Kelas", pkg.className.ifBlank { "-" })
                PackageMetaBadge("Durasi", "${pkg.durationMinutes} Menit")
                PackageMetaBadge("Jumlah Soal", "${pkg.questionCount} Soal")
                PackageMetaBadge("Batas Pelanggaran", "Maks ${pkg.effectiveMaxViolations}x")
            }
        }
    }
}

@Composable
private fun PackageMetaBadge(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun ExamRulesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Tata Tertib Ujian",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExamRuleItem(
                    number = "1",
                    title = "Wajib Screen Pinning (Mode Kiosk)",
                    body = "Setujui permintaan Sematkan Layar (Screen Pinning) saat ujian dimulai dan jangan melepas penyematan sebelum ujian selesai."
                )
                ExamRuleItem(
                    number = "2",
                    title = "Larangan Selama Ujian",
                    body = "Dilarang menekan tombol Home, Recent Apps, menarik panel notifikasi, membuka Split-Screen, melakukan screenshot/rekam layar, memakai fitur mengambang/Bola Pintasan, atau menyambungkan layar eksternal."
                )

                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("violation_rules_box")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Konsekuensi Pelanggaran",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = "• Berpindah layar, menekan Home/Recent Apps, kehilangan fokus > 1,5 detik, atau melepas Screen Pinning otomatis mengurangi kuota pelanggaran dan tercatat di Live Monitoring pengawas.\n• Jika mencapai batas maksimal (sesuai paket ujian, umumnya 3 kali), sesi ujian otomatis terkunci.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                ExamRuleItem(
                    number = "3",
                    title = "Penanganan Saat Layar Terkunci",
                    body = "Jika muncul layar merah terkunci, jangan menutup paksa aplikasi atau me-restart HP. Segera lapor ke pengawas ruang untuk membuka kunci, lalu ketuk Periksa Status Buka Kunci."
                )
                ExamRuleItem(
                    number = "4",
                    title = "Gangguan Sinyal & Selesai Ujian",
                    body = "Jika koneksi terputus sementara, tetap di halaman ujian (jawaban diantrekan otomatis). Saat selesai, tunggu hingga muncul Bukti Pengumpulan berstatus Tercatat sebelum keluar dari Mode Ujian."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_exam_rules_button")
            ) {
                Text("Saya Mengerti")
            }
        }
    )
}

@Composable
private fun ExamRuleItem(
    number: String,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatDownloadSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return ""
    return when {
        bytesPerSecond >= 1024L * 1024L -> {
            val mbPerSec = bytesPerSecond / (1024f * 1024f)
            "${"%.1f".format(mbPerSec)} MB/s"
        }
        bytesPerSecond >= 1024L -> "${bytesPerSecond / 1024L} KB/s"
        else -> "$bytesPerSecond B/s"
    }
}
