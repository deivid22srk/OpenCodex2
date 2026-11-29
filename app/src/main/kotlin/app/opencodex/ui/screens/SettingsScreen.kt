package app.opencodex.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.AccentGreen
import app.opencodex.ui.theme.AccentRed
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary
import kotlinx.coroutines.launch

/** Configurações: conta, modelo, aprovações, ambiente, MCP/AGENTS.md, avançado. */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val prefs = vm.container.prefs
    var model by remember { mutableStateOf(prefs.model) }
    var effort by remember { mutableStateOf(prefs.reasoningEffort) }
    var approval by remember { mutableStateOf(prefs.approvalPolicy) }
    var mcpToml by remember { mutableStateOf(prefs.mcpToml) }
    var updateInfo by remember { mutableStateOf("") }
    var updating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        scope.launch {
            val newer = vm.container.installer.checkCodexUpdate()
            updateInfo = newer?.let { "Nova versão do Codex disponível: $it" } ?: "Codex ${prefs.codexVersion} em dia."
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextSecondary)
            }
            Text("Configurações", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }

        Section("Conta") {
            Text(
                if (vm.isAuthenticated()) "Autenticado no Codex" else "Não autenticado",
                fontSize = 13.sp,
                color = if (vm.isAuthenticated()) AccentGreen else AccentRed,
            )
            TextButton(onClick = {
                scope.launch {
                    vm.container.codex.logout()
                    vm.container.auth.logout()
                    vm.checkAuth()
                }
            }) { Text("Sair da conta", color = AccentRed) }
        }

        Section("Modelo e raciocínio") {
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Modelo (vazio = padrão do servidor)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = effort,
                onValueChange = { effort = it },
                label = { Text("Esforço: low | medium | high | xhigh | max | ultra") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            TextButton(onClick = {
                prefs.model = model.trim()
                prefs.reasoningEffort = effort.trim().lowercase()
            }) { Text("Salvar modelo") }
        }

        Section("Aprovações") {
            listOf(
                "untrusted" to "Sempre perguntar",
                "on-request" to "O modelo decide quando perguntar",
                "never" to "Nunca perguntar (cuidado)",
            ).forEach { (value, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { approval = value },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = approval == value, onClick = { approval = value })
                    Text(label, fontSize = 13.sp)
                }
            }
            TextButton(onClick = {
                prefs.approvalPolicy = approval
                scope.launch { vm.reapplyConfigs() }
            }) { Text("Salvar política") }
        }

        Section("Ambiente") {
            Text("Rootfs: ${prefs.rootfsVersion.ifBlank { "não instalado" }}", fontSize = 13.sp)
            Text("Codex: ${prefs.codexVersion.ifBlank { "não instalado" }}", fontSize = 13.sp)
            Text(updateInfo, fontSize = 12.sp, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (updating) CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                TextButton(onClick = {
                    updating = true
                    scope.launch {
                        vm.retrySetup(reinstallRootfs = false, reinstallCodex = true)
                        updating = false
                    }
                }) { Text("Atualizar/reinstalar Codex") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { vm.retrySetup(reinstallRootfs = true, reinstallCodex = true) }) {
                    Text("Reparar ambiente", color = AccentRed)
                }
            }
        }

        Section("Instruções do projeto (AGENTS.md)") {
            Text(
                "O Codex lê o AGENTS.md na raiz do projeto. Edite-o na tela Arquivos ou defina instruções globais no config.toml.",
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }

        Section("MCP servers (TOML adicional)") {
            OutlinedTextField(
                value = mcpToml,
                onValueChange = { mcpToml = it },
                placeholder = { Text("[mcp_servers.nome]\nurl = \"https://…\"") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )
            TextButton(onClick = { prefs.mcpToml = mcpToml; scope.launch { vm.reapplyConfigs() } }) {
                Text("Salvar MCP (aplica no ambiente)")
            }
        }

        Section("Avançado") {
            TextButton(onClick = { vm.navigate(app.opencodex.ui.Screen.Logs) }) {
                Text("Logs de diagnóstico")
            }
            Text(
                "No Android 12+ o sistema pode encerrar processos em background ('phantom process killer'). " +
                    "Durante um turno o app mantém um serviço em primeiro plano; se o ambiente for encerrado, " +
                    "reabra o projeto para reiniciá-lo automaticamente.",
                fontSize = 11.sp,
                color = TextTertiary,
            )
            Text("Aparelho: ${app.opencodex.runtime.RuntimeManager.deviceSummary()}", fontSize = 11.sp, color = TextTertiary)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            content()
        }
    }
}
