package app.opencodex.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opencodex.runtime.EnvInstaller
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.AccentGreen
import app.opencodex.ui.theme.AccentOrange
import app.opencodex.ui.theme.AccentRed
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary

/** Tela de setup: instala o ambiente (rootfs Debian + Codex) com progresso e retomada. */
@Composable
fun SetupScreen(vm: AppViewModel) {
    val state by vm.setupState.collectAsStateWithLifecycle()
    var showLog by remember { mutableStateOf(false) }

    val steps: List<Pair<String, StepStatus>> = buildSteps(state)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("OpenCodex", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Vamos preparar seu ambiente de código. Isto acontece uma única vez.",
            fontSize = 14.sp,
            color = TextSecondary,
        )
        Spacer(Modifier.height(8.dp))

        steps.forEach { (label, status) -> StepRow(label, status) }

        when (val s = state) {
            is EnvInstaller.Step.RootfsDownload -> DownloadProgress(s.progress, s.bytes, s.total)
            is EnvInstaller.Step.CodexDownload -> DownloadProgress(s.progress, s.bytes, s.total)
            is EnvInstaller.Step.Extract -> {
                LinearProgressIndicator(
                    progress = { s.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = AccentOrange,
                )
            }
            is EnvInstaller.Step.Failed -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.label, color = AccentRed, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(s.message, color = TextSecondary, fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.retrySetup() }) { Text("Tentar novamente") }
                    OutlinedButton(onClick = { vm.cancelSetup() }) { Text("Cancelar") }
                }
            }
            is EnvInstaller.Step.Done -> {
                Button(
                    onClick = { vm.afterSetup() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Continuar") }
            }
            else -> {
                OutlinedButton(onClick = { vm.cancelSetup() }) { Text("Cancelar") }
            }
        }

        Text(
            if (showLog) "ocultar log" else "ver log técnico",
            color = TextTertiary,
            fontSize = 12.sp,
            modifier = Modifier.clickable { showLog = !showLog },
        )
        AnimatedVisibility(showLog) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(10.dp),
            ) {
                Text(
                    vm.runtimeLog().takeLast(4000),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = TextSecondary,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private enum class StepStatus { PENDING, ACTIVE, OK, FAILED }

private fun buildSteps(s: EnvInstaller.Step): List<Pair<String, StepStatus>> {
    // progresso lógico das etapas conforme o estado do instalador
    val rootfs = when (s) {
        is EnvInstaller.Step.RootfsDownload -> StepStatus.ACTIVE
        is EnvInstaller.Step.Verify, is EnvInstaller.Step.Extract, is EnvInstaller.Step.Configs -> StepStatus.ACTIVE
        is EnvInstaller.Step.CodexDownload, is EnvInstaller.Step.CodexInstall, is EnvInstaller.Step.SmokeTest, is EnvInstaller.Step.Done -> StepStatus.OK
        is EnvInstaller.Step.Failed -> if (s.message.contains("rootfs") || s.message.contains("sha")) StepStatus.FAILED else StepStatus.OK
        else -> StepStatus.PENDING
    }
    val codex = when (s) {
        is EnvInstaller.Step.CodexDownload -> StepStatus.ACTIVE
        is EnvInstaller.Step.CodexInstall, is EnvInstaller.Step.SmokeTest -> StepStatus.ACTIVE
        is EnvInstaller.Step.Done -> StepStatus.OK
        is EnvInstaller.Step.Failed -> StepStatus.FAILED
        else -> if (rootfs == StepStatus.OK) StepStatus.PENDING else StepStatus.PENDING
    }
    val smoke = when (s) {
        is EnvInstaller.Step.SmokeTest -> StepStatus.ACTIVE
        is EnvInstaller.Step.Done -> StepStatus.OK
        is EnvInstaller.Step.Failed -> StepStatus.FAILED
        else -> StepStatus.PENDING
    }
    return listOf(
        "Ambiente Linux (Debian arm64)" to rootfs,
        "Agente Codex" to codex,
        "Teste de execução" to smoke,
    )
}

@Composable
private fun StepRow(label: String, status: StepStatus) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        val color = when (status) {
            StepStatus.PENDING -> TextTertiary
            StepStatus.ACTIVE -> AccentOrange
            StepStatus.OK -> AccentGreen
            StepStatus.FAILED -> AccentRed
        }
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Text(
            when (status) {
                StepStatus.PENDING -> "pendente"
                StepStatus.ACTIVE -> "em andamento"
                StepStatus.OK -> "ok"
                StepStatus.FAILED -> "falhou"
            },
            fontSize = 12.sp,
            color = color,
        )
    }
}

@Composable
private fun DownloadProgress(progress: Float, bytes: Long, total: Long) {
    Column {
        LinearProgressIndicator(
            progress = { if (progress >= 0) progress else 0f },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (progress >= 0) "%.0f%% · %s / %s".format(progress * 100, fmtBytes(bytes), fmtBytes(total))
            else "${fmtBytes(bytes)} baixados",
            fontSize = 12.sp,
            color = TextSecondary,
        )
    }
}

private fun fmtBytes(b: Long): String = when {
    b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.1f MB".format(b / 1e6)
    b >= 1_000 -> "%.0f KB".format(b / 1e3)
    else -> "$b B"
}

