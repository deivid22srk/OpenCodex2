package app.opencodex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary

/** Logs somente-leitura de diagnóstico (nunca contém segredos). */
@Composable
fun LogsScreen(vm: AppViewModel) {
    var text by remember { mutableStateOf(vm.runtimeLog()) }

    LaunchedEffect(Unit) {
        vm.collectLog().collect { line ->
            text = text + "\n" + line
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextSecondary)
            }
            Column {
                Text("Logs de diagnóstico", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("stderr do proot/codex e eventos de runtime — somente leitura", fontSize = 11.sp, color = TextTertiary)
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text.ifBlank { "Nenhum log ainda. O ambiente grava logs quando o agente inicia." },
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = TextSecondary,
            )
        }
    }
}
