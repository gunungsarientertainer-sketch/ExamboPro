package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.ExamStage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LockdownBgBottom
import com.example.ui.theme.LockdownBgTop
import com.example.ui.theme.LockdownCardBg

@Composable
fun LockedScreen(
    state: ExamStage.Locked,
    onCheckUnlockStatus: () -> Unit,
    onBackBlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Locked screen cannot be bypassed with system Back button
    BackHandler(enabled = true) {
        onBackBlocked()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(LockdownBgTop, LockdownBgBottom)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626).copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.GppBad,
                    contentDescription = "Ujian Terkunci",
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(48.dp)
                )
            }

            Text(
                text = "SESI UJIAN TERKUNCI",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Sistem keamanan mendeteksi pelanggaran integritas ujian. Akses soal dan pengumpulan ujian dikunci sementara.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFECACA),
                textAlign = TextAlign.Center
            )

            Surface(
                color = LockdownCardBg.copy(alpha = 0.65f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.student?.let { student ->
                        if (student.name.isNotBlank() || student.nis.isNotBlank()) {
                            LockDetailRow(
                                label = "Peserta",
                                value = "${student.name.ifBlank { "-" }} (${student.nis})"
                            )
                        }
                    }
                    state.packageInfo?.let { pkg ->
                        if (pkg.title.isNotBlank()) {
                            LockDetailRow(label = "Paket Ujian", value = pkg.title)
                        }
                    }
                    LockDetailRow(
                        label = "Jumlah Pelanggaran",
                        value = "${state.violationCount} / ${state.maxViolationsAllowed} batas maksimal",
                        isMono = true
                    )
                    LockDetailRow(
                        label = "Keterangan Terakhir",
                        value = state.lockReason
                    )
                }
            }

            Surface(
                color = Color(0xFF1F0909),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF991B1B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Langkah Membuka Kunci",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFFCA5A5)
                    )
                    Text(
                        text = "1. Tetap berada di layar ini dan jangan menutup aplikasi.\n2. Lapor kepada pengawas ujian di ruangan.\n3. Setelah pengawas membuka kunci di dasbor Live Monitoring, tekan tombol di bawah ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE5E7EB)
                    )
                }
            }

            AnimatedVisibility(visible = state.unlockMessage != null) {
                Surface(
                    color = Color(0xFF7F1D1D),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.unlockMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFEE2E2),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onCheckUnlockStatus,
                enabled = !state.isCheckingUnlock,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF7F1D1D)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("check_unlock_status_button")
            ) {
                if (state.isCheckingUnlock) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = Color(0xFF7F1D1D)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Memeriksa Status Sesi...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Periksa Status Buka Kunci",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            RowPlaceholderLockNote()
        }
    }
}

@Composable
private fun RowPlaceholderLockNote() {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = Color(0xFFFCA5A5).copy(alpha = 0.7f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "ExambroPro Anti-Cheat Lockdown Active",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFCA5A5).copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun LockDetailRow(
    label: String,
    value: String,
    isMono: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFCA5A5)
        )
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = Color.White
        )
    }
}
