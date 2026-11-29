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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.components.DiffText
import app.opencodex.ui.theme.AccentOrange
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary

/** Revisão de mudanças: diff unificado real via git, navegação por arquivo. */
@Composable
fun ReviewScreen(vm: AppViewModel, projectId: String) {
    val project = vm.container.projects.byId(projectId)
    var diffs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(projectId) {
        if (project != null) {
            diffs = vm.gitDiff(project)
            selected = diffs.keys.firstOrNull()
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextSecondary)
            }
            Column {
                Text("Mudanças", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(project?.name ?: "", fontSize = 11.sp, color = TextTertiary)
            }
        }

        if (loading) {
            Text("Calculando diff…", color = TextSecondary, modifier = Modifier.padding(16.dp))
        } else if (diffs.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Nenhuma mudança pendente", fontWeight = FontWeight.SemiBold, color = TextSecondary)
                Text(
                    "O `git diff HEAD` do projeto está vazio (ou o projeto não é um repositório Git).",
                    fontSize = 13.sp,
                    color = TextTertiary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                // lista de arquivos
                Column(
                    Modifier
                        .width(140.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                ) {
                    diffs.forEach { (path, _) ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (selected == path) MaterialTheme.colorScheme.surfaceVariant else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { selected = path }
                                .padding(8.dp, 6.dp),
                        ) {
                            Text(
                                path.substringAfterLast('/'),
                                fontSize = 11.sp,
                                color = AccentOrange,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                // diff
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    selected?.let { path ->
                        Text(path, fontSize = 12.sp, fontFamily = app.opencodex.ui.theme.Mono, color = TextSecondary, modifier = Modifier.padding(bottom = 6.dp))
                        DiffText(diffs[path] ?: "")
                        Spacer(Modifier.height(40.dp))
                    }
                }
            }
        }
    }
}
