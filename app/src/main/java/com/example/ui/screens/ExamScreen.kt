package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.example.data.model.ExamOption
import com.example.security.DeviceSecurityReport
import com.example.ui.ExamStage
import com.example.ui.SaveSyncStatus
import com.example.ui.components.RichExamContent
import com.example.ui.components.ZoomableImageOverlay
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyHeaderTop
import com.example.ui.theme.TealVerified

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScreen(
    state: ExamStage.InProgress,
    isConnected: Boolean,
    securityReport: DeviceSecurityReport?,
    hasWindowFocus: Boolean = true,
    pinningPromptNonce: Int = 0,
    onSelectAnswer: (questionId: Int, originalKey: String) -> Unit,
    onToggleDoubtful: (questionId: Int) -> Unit,
    onNavigateQuestion: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenQuestionGrid: () -> Unit,
    onDismissQuestionGrid: () -> Unit,
    onOpenSubmitDialog: () -> Unit,
    onDismissSubmitDialog: () -> Unit,
    onConfirmSubmit: () -> Unit,
    onDismissViolationWarning: () -> Unit,
    onRequestPinning: () -> Unit,
    onOpenSecuritySettings: () -> Unit = {},
    onBackBlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Strictly block Android system Back button/gesture while exam is in progress
    BackHandler(enabled = true) {
        onBackBlocked()
    }

    var zoomedImageSource by remember(state.currentQuestion?.id) { mutableStateOf<String?>(null) }

    val isPinningRequired = securityReport != null && !securityReport.isLockTaskActive && !state.isSubmitting
    val latestHasWindowFocus by rememberUpdatedState(hasWindowFocus)
    var handledPromptNonce by remember { mutableIntStateOf(-1) }
    var isAwaitingPinDialog by remember { mutableStateOf(true) }

    LaunchedEffect(isPinningRequired, pinningPromptNonce) {
        if (!isPinningRequired) {
            isAwaitingPinDialog = false
            return@LaunchedEffect
        }

        if (pinningPromptNonce != handledPromptNonce) {
            handledPromptNonce = pinningPromptNonce
            isAwaitingPinDialog = true

            val dialogOpened = if (!latestHasWindowFocus) {
                true
            } else {
                withTimeoutOrNull(1200L) {
                    snapshotFlow { latestHasWindowFocus }.first { !it }
                } != null
            }

            if (dialogOpened) {
                // Keep clean loading screen until student dismisses/accepts the OS dialog
                snapshotFlow { latestHasWindowFocus }.first { it }
                delay(200L)
            }
            isAwaitingPinDialog = false
        } else {
            isAwaitingPinDialog = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isPinningRequired) {
            ScreenPinningRequiredOverlay(
                remainingSeconds = state.remainingSeconds,
                isAwaitingPinDialog = isAwaitingPinDialog,
                onActivatePinning = onRequestPinning,
                onOpenSecuritySettings = onOpenSecuritySettings
            )
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ExamTopBar(
                state = state,
                onOpenSubmitDialog = onOpenSubmitDialog
            )
        },
        bottomBar = {
            ExamBottomBar(
                currentIndex = state.currentQuestionIndex,
                totalQuestions = state.questions.size,
                isSubmitting = state.isSubmitting,
                onPrevious = onPrevious,
                onOpenGrid = onOpenQuestionGrid,
                onNext = onNext
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Offline Banner
                AnimatedVisibility(visible = !isConnected) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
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
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Koneksi terputus — jawaban Anda diantrekan otomatis dan akan dikirim saat online kembali.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // Non-locking violation warning notice
                AnimatedVisibility(visible = state.lastViolationWarning != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = state.lastViolationWarning.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            TextButton(onClick = onDismissViolationWarning) {
                                Text("Tutup")
                            }
                        }
                    }
                }

                // Submit error notice
                AnimatedVisibility(visible = state.submitError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.submitError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                val question = state.currentQuestion
                if (question == null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "Soal tidak tersedia pada sesi ini.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    val selectedOriginalKey = state.selectedAnswers[question.id]
                    val isDoubtful = state.doubtfulQuestions.contains(question.id)

                    // Question Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "Soal ${question.displayNumber}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    if (question.points > 0) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "${question.points} Poin",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                FilterChip(
                                    selected = isDoubtful,
                                    onClick = { onToggleDoubtful(question.id) },
                                    label = { Text("Ragu-ragu") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isDoubtful) Icons.Filled.Flag else Icons.Outlined.Flag,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    ),
                                    modifier = Modifier.testTag("toggle_doubtful_chip")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            RichExamContent(
                                rawText = question.questionText,
                                explicitImageUrl = question.effectiveImageUrl,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 17.sp,
                                    lineHeight = 27.sp
                                ),
                                textColor = MaterialTheme.colorScheme.onSurface,
                                onImageClick = { zoomedImageSource = it },
                                modifier = Modifier.testTag("question_text")
                            )
                        }
                    }

                    // Options List (Display displayLabel, store & transmit originalKey)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        question.options.forEach { option ->
                            val isSelected = selectedOriginalKey == option.originalKey
                            OptionCard(
                                option = option,
                                isSelected = isSelected,
                                enabled = !state.isSubmitting,
                                onClick = { onSelectAnswer(question.id, option.originalKey) },
                                onImageClick = { zoomedImageSource = it }
                            )
                        }
                    }
                }
            }
        }
    }

    // Quick Question Navigation Grid Bottom Sheet
    if (state.showQuestionGridSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissQuestionGrid,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Navigasi Nomor Soal",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Terjawab ${state.answeredCount} dari ${state.questions.size} soal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            onDismissQuestionGrid()
                            onOpenSubmitDialog()
                        },
                        modifier = Modifier.testTag("sheet_submit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kumpulkan")
                    }
                }

                // Legend
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GridLegendItem(color = MaterialTheme.colorScheme.primary, label = "Terjawab")
                    GridLegendItem(color = AmberCaution, label = "Ragu-ragu")
                    GridLegendItem(color = MaterialTheme.colorScheme.surfaceVariant, label = "Belum")
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 54.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    itemsIndexed(state.questions) { index, q ->
                        val isCurrent = index == state.currentQuestionIndex
                        val isAnswered = state.selectedAnswers.containsKey(q.id)
                        val isDoubtful = state.doubtfulQuestions.contains(q.id)

                        val bgColor = when {
                            isDoubtful -> MaterialTheme.colorScheme.tertiaryContainer
                            isAnswered -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val txtColor = when {
                            isDoubtful -> MaterialTheme.colorScheme.onTertiaryContainer
                            isAnswered -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(12.dp),
                            border = if (isCurrent) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onNavigateQuestion(index) }
                                .testTag("grid_question_${q.displayNumber}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = q.displayNumber.toString(),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = txtColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Submit Confirmation Dialog
    if (state.showSubmitDialog) {
        val total = state.questions.size
        val answered = state.answeredCount
        val unanswered = (total - answered).coerceAtLeast(0)
        val doubtfulCount = state.doubtfulQuestions.size

        AlertDialog(
            onDismissRequest = { if (!state.isSubmitting) onDismissSubmitDialog() },
            title = {
                Text(
                    text = "Kumpulkan Ujian?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pastikan semua jawaban sudah diperiksa. Setelah dikumpulkan, ujian tidak dapat diubah lagi.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryRow("Total Soal", "$total soal")
                            SummaryRow("Sudah Dijawab", "$answered soal")
                            SummaryRow("Ditandai Ragu-ragu", "$doubtfulCount soal")
                            SummaryRow(
                                "Belum Dijawab",
                                "$unanswered soal",
                                valueColor = if (unanswered > 0) CrimsonAlert else TealVerified
                            )
                        }
                    }
                    if (unanswered > 0) {
                        Text(
                            text = "Perhatian: Masih ada $unanswered soal yang belum dijawab.",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonAlert
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmSubmit,
                    enabled = !state.isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("confirm_submit_dialog_button")
                ) {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mengirim...")
                    } else {
                        Text("Ya, Kumpulkan")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSubmitDialog,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.testTag("cancel_submit_dialog_button")
                ) {
                    Text("Periksa Lagi")
                }
            }
        )
    }

            zoomedImageSource?.let { source ->
                ZoomableImageOverlay(
                    imageSource = source,
                    onDismiss = { zoomedImageSource = null }
                )
            }
        }
    }
}

@Composable
private fun ExamTopBar(
    state: ExamStage.InProgress,
    onOpenSubmitDialog: () -> Unit
) {
    val isUrgent = state.remainingSeconds <= 60
    val isWarning = state.remainingSeconds in 61..300
    val timerColor = when {
        isUrgent -> Color(0xFFFCA5A5)
        isWarning -> Color(0xFFFCD34D)
        else -> Color(0xFF93C5FD)
    }

    val violationDanger = state.violationCount > 0
    val progress = if (state.questions.isNotEmpty()) {
        state.answeredCount.toFloat() / state.questions.size.toFloat()
    } else {
        0f
    }

    Surface(
        color = NavyHeaderTop,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.packageInfo.title.ifBlank { "Ujian Aktif" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.student.name.ifBlank { state.student.nis }} · ${state.student.displayClassName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Timer Pill
                Surface(
                    color = if (isUrgent) Color(0xFF7F1D1D) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, timerColor.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = "Sisa waktu",
                            tint = timerColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = formatDuration(state.remainingSeconds),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = timerColor,
                            modifier = Modifier.testTag("exam_timer_text")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Violation Counter
                Surface(
                    color = if (violationDanger) Color(0xFF7F1D1D) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Pelanggaran",
                            tint = if (violationDanger) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Pelanggaran: ${state.violationCount}/${state.maxViolationsAllowed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (violationDanger) Color(0xFFFECACA) else Color(0xFFCBD5E1),
                            modifier = Modifier.testTag("violation_counter_text")
                        )
                    }
                }

                // Auto-save Sync Pill
                SyncStatusPill(status = state.saveSyncStatus)

                // Quick Submit Action
                TextButton(
                    onClick = onOpenSubmitDialog,
                    enabled = !state.isSubmitting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("top_submit_button")
                ) {
                    Text(
                        text = "Kumpulkan",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF60A5FA)
                    )
                }
            }

            // Progress Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = Color(0xFF3B82F6),
                    trackColor = Color(0xFF334155),
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Text(
                    text = "${state.answeredCount}/${state.questions.size} terjawab",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }
        }
    }
}

@Composable
private fun SyncStatusPill(status: SaveSyncStatus) {
    val (icon, text, color) = when (status) {
        SaveSyncStatus.IDLE -> Triple(Icons.Filled.CloudDone, "Siap", Color(0xFF94A3B8))
        SaveSyncStatus.SAVING -> Triple(Icons.Filled.CloudSync, "Menyimpan...", Color(0xFF93C5FD))
        SaveSyncStatus.SAVED -> Triple(Icons.Filled.CloudDone, "Tersimpan", Color(0xFF6EE7B7))
        SaveSyncStatus.OFFLINE_QUEUED -> Triple(Icons.Filled.CloudQueue, "Antre Offline", Color(0xFFFCD34D))
        SaveSyncStatus.ERROR -> Triple(Icons.Filled.WarningAmber, "Gagal Sync", Color(0xFFFCA5A5))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun OptionCard(
    option: ExamOption,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onImageClick: (String) -> Unit
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("option_${option.displayLabel}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option.displayLabel,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            RichExamContent(
                rawText = option.text,
                explicitImageUrl = option.effectiveImageUrl,
                textStyle = MaterialTheme.typography.bodyLarge,
                textColor = MaterialTheme.colorScheme.onSurface,
                onImageClick = onImageClick,
                maxImageHeightDp = 160,
                modifier = Modifier.weight(1f)
            )

            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Terpilih",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ExamBottomBar(
    currentIndex: Int,
    totalQuestions: Int,
    isSubmitting: Boolean,
    onPrevious: () -> Unit,
    onOpenGrid: () -> Unit,
    onNext: () -> Unit
) {
    val isLast = totalQuestions > 0 && currentIndex >= totalQuestions - 1
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = currentIndex > 0 && !isSubmitting,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("prev_question_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Soal sebelumnya",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Prev")
            }

            FilledTonalButton(
                onClick = onOpenGrid,
                enabled = !isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("question_grid_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.GridView,
                    contentDescription = "Daftar soal",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (totalQuestions > 0) "${currentIndex + 1} / $totalQuestions" else "Soal",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
            }

            Button(
                onClick = onNext,
                enabled = !isSubmitting && totalQuestions > 0,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLast) TealVerified else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("next_question_button")
            ) {
                Text(if (isLast) "Selesai" else "Next")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (isLast) Icons.Filled.DoneAll else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = if (isLast) "Selesai ujian" else "Soal berikutnya",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun GridLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor
        )
    }
}

@Composable
private fun ScreenPinningRequiredOverlay(
    remainingSeconds: Int,
    isAwaitingPinDialog: Boolean,
    onActivatePinning: () -> Unit,
    onOpenSecuritySettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .testTag("pinning_required_overlay"),
        contentAlignment = Alignment.Center
    ) {
        if (isAwaitingPinDialog) {
            Column(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("pinning_loading_view"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(38.dp),
                    strokeWidth = 3.5.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Menyiapkan Mode Kiosk...",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Setujui dialog Sematkan Layar untuk membuka soal ujian.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        RoundedCornerShape(22.dp)
                    )
                    .testTag("pinning_required_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Mode Sematkan Layar diperlukan",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    // Live timer reminder so student knows exam time continues running
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Waktu Ujian Berjalan: ${formatDuration(remainingSeconds)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "Sematkan Layar Diperlukan",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Untuk menjaga keamanan ujian, soal ditahan hingga Mode Sematkan Layar (Screen Pinning) aktif. Silakan aktifkan sekarang untuk melanjutkan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onActivatePinning,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("activate_pinning_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aktifkan Sematkan Layar",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenSecuritySettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_security_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Buka Pengaturan Keamanan",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = "Jika popup tidak muncul, buka Pengaturan Keamanan lalu aktifkan fitur Sematkan Aplikasi (App Pinning), kemudian kembali ke halaman ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
