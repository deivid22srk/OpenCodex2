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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import app.opencodex.data.Project
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.AccentPurple
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Início: projetos recentes, novo projeto, clonar repositório. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val projects by vm.projectsList.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showNew by remember { mutableStateOf(false) }
    var showClone by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var cloneMessage by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNew = true },
                containerColor = AccentPurple,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Filled.Add, "Novo projeto") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("OpenCodex", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (vm.isAuthenticated()) "Codex pronto para programar" else "Faça login para começar",
                        fontSize = 13.sp,
                        color = TextSecondary,
                    )
                }
                IconButton(onClick = { vm.navigate(app.opencodex.ui.Screen.Settings) }) {
                    Icon(Icons.Filled.Settings, "Configurações", tint = TextSecondary)
                }
            }
            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Novo projeto", Icons.Filled.Add) { showNew = true }
                PillButton("Clonar repositório", Icons.Filled.ContentCopy) { showClone = true }
            }

            if (cloneMessage.isNotBlank()) {
                Text(cloneMessage, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(top = 8.dp))
            }

            Spacer(Modifier.height(20.dp))
            Text("Projetos", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))

            val shown = projects.filter { it.name.contains(filter, ignoreCase = true) }
            if (shown.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.id }, contentType = { "project" }) { p ->
                        ProjectCard(p) { vm.openProject(p) }
                    }
                }
            }
        }
    }

    if (showNew) {
        NameDialog(
            title = "Novo projeto",
            placeholder = "nome-do-projeto",
            onDismiss = { showNew = false },
        ) { name ->
            vm.newProject(name)?.let { vm.openProject(it) }
            showNew = false
        }
    }

    if (showClone) {
        CloneDialog(
            onDismiss = { showClone = false },
        ) { url, name, token ->
            showClone = false
            cloneMessage = "Clonando $url…"
            scope.launch {
                val ok = vm.cloneRepo(url, name, token)
                cloneMessage = if (ok) "Repositório clonado com sucesso." else "Falha ao clonar (verifique URL/token)."
                vm.refreshProjects()
            }
        }
    }
}

@Composable
private fun PillButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = AccentPurple)
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProjectCard(p: Project, onClick: () -> Unit) {
    Card(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(AccentPurple),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "aberto em " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(p.lastOpenedAt)),
                    fontSize = 11.sp,
                    color = TextTertiary,
                )
            }
            Text("abrir ›", color = AccentPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Nenhum projeto ainda", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextSecondary)
        Text(
            "Crie um projeto ou clone um repositório Git para conversar com o agente.",
            fontSize = 13.sp,
            color = TextTertiary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun NameDialog(title: String, placeholder: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, placeholder = { Text(placeholder) }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) { Text("Criar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun CloneDialog(onDismiss: () -> Unit, onConfirm: (String, String, String?) -> Unit) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clonar repositório Git") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = url, onValueChange = { url = it }, placeholder = { Text("https://github.com/…") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, placeholder = { Text("nome local (opcional)") }, singleLine = true)
                OutlinedTextField(value = token, onValueChange = { token = it }, placeholder = { Text("token (opcional, fica cifrado)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (url.isNotBlank()) onConfirm(url, name, token.ifBlank { null }) }) { Text("Clonar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
