package app.opencodex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.opencodex.ui.theme.AccentOrange
import app.opencodex.ui.theme.Mono
import app.opencodex.ui.theme.TextPrimary
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary
import java.io.File

/** Árvore de arquivos + visualizador somente-leitura (sem terminal, sem editor). */
@Composable
fun FilesScreen(vm: AppViewModel, projectId: String, initialSub: String) {
    val project = vm.container.projects.byId(projectId)
    var sub by remember { mutableStateOf(initialSub) }
    var viewing by remember { mutableStateOf<String?>(null) }
    var content by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton(onClick = {
                when {
                    viewing != null -> { viewing = null }
                    sub.isNotBlank() -> { sub = sub.substringBeforeLast('/', missingDelimiterValue = "") }
                    else -> vm.back()
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextSecondary)
            }
            Column(Modifier.weight(1f)) {
                Text(viewing ?: (if (sub.isBlank()) "Arquivos" else sub), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(project?.name ?: "", fontSize = 11.sp, color = TextTertiary)
            }
        }

        if (project == null) {
            Text("Projeto não encontrado", color = TextSecondary, modifier = Modifier.padding(16.dp))
            return@Column
        }

        val dir = vm.workspaceFile(project, sub)
        if (viewing != null) {
            // viewer somente-leitura
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    content,
                    fontFamily = Mono,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = TextPrimary,
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
            ) {
                vm.listDir(project, sub).forEach { f ->
                    val rel = if (sub.isBlank()) f.name else "$sub/${f.name}"
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (f.isDirectory) {
                                    sub = rel
                                } else {
                                    viewing = f.name
                                    content = vm.readFile(project, rel)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (f.isDirectory) Icons.Filled.Folder else Icons.Filled.InsertDriveFile,
                            null,
                            Modifier.size(18.dp),
                            tint = if (f.isDirectory) AccentOrange else TextTertiary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(f.name, fontSize = 14.sp, color = TextPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                if (dir.listFiles()?.isEmpty() == true) {
                    Text("diretório vazio", fontSize = 12.sp, color = TextTertiary, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
