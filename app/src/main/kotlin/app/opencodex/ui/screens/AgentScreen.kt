package app.opencodex.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opencodex.codex.ApprovalRequest
import app.opencodex.codex.ChatItem
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.components.CommandCard
import app.opencodex.ui.components.FileChangeCard
import app.opencodex.ui.components.MarkdownText
import app.opencodex.ui.components.McpCard
import app.opencodex.ui.components.PlanCard
import app.opencodex.ui.components.ReasoningCard
import app.opencodex.ui.components.WebSearchCard
import app.opencodex.ui.theme.AccentGreen
import app.opencodex.ui.theme.AccentPurple
import app.opencodex.ui.theme.AccentRed
import app.opencodex.ui.theme.Mono
import app.opencodex.ui.theme.Surface
import app.opencodex.ui.theme.SurfaceHigh
import app.opencodex.ui.theme.TextPrimary
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary

/** Tela principal: conversa em streaming com cartões de comandos/diffs e aprovações. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(vm: AppViewModel, projectId: String) {
    val items by vm.items.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val status by vm.statusText.collectAsStateWithLifecycle()
    val approval by vm.approval.collectAsStateWithLifecycle()
    val project by vm.currentProject.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var pendingImagePath by remember { mutableStateOf<String?>(null) }

    // Auto-scroll para o fim quando chegam itens
    LaunchedEffect(items.size, status) {
        if (items.isNotEmpty()) listState.animateScrollToItem(items.size - 1)
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = project ?: return@rememberLauncherForActivityResult
            runCatching {
                val bytes = vm.container.appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    pendingImagePath = vm.saveImageToWorkspace(p, bytes, "png")
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(WindowInsets.systemBars.asPaddingValues()),
    ) {
        // ---- topo ----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.disconnectAgent(); vm.navigate(app.opencodex.ui.Screen.Home) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextSecondary)
            }
            Column(Modifier.weight(1f)) {
                Text(project?.name ?: projectId, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (status.isNotBlank()) {
                    Text(status, fontSize = 11.sp, color = AccentPurple)
                } else {
                    Text(
                        if (vm.container.codex.connected.value) "Codex conectado" else "conectando…",
                        fontSize = 11.sp,
                        color = TextTertiary,
                    )
                }
            }
            IconButton(onClick = { vm.navigate(app.opencodex.ui.Screen.Review(projectId)) }) {
                Icon(Icons.Filled.Compare, "Mudanças", tint = TextSecondary)
            }
            IconButton(onClick = { vm.navigate(app.opencodex.ui.Screen.Files(projectId)) }) {
                Icon(Icons.Filled.FolderOpen, "Arquivos", tint = TextSecondary)
            }
            IconButton(onClick = { vm.navigate(app.opencodex.ui.Screen.Settings) }) {
                Icon(Icons.Filled.Settings, "Configurações", tint = TextSecondary)
            }
        }

        // ---- chat ----
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(items, key = { it.id }, contentType = { it::class.simpleName }) { item ->
                ItemCard(item)
            }
            if (busy) {
                items(listOf("typing-indicator"), key = { it }) { _ ->
                    Text("●  Respondendo…", fontSize = 12.sp, color = AccentPurple, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
                }
            }
        }

        // ---- entrada ----
        Column(Modifier.fillMaxWidth().imePadding().padding(12.dp)) {
            if (pendingImagePath != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📎 imagem anexada", fontSize = 12.sp, color = AccentGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("remover", fontSize = 12.sp, color = AccentRed, modifier = Modifier.clickable { pendingImagePath = null })
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = SurfaceHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Descreva a tarefa…", color = TextTertiary) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = SurfaceHigh,
                            unfocusedContainerColor = SurfaceHigh,
                        ),
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    )
                }
                IconButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.clip(CircleShape).background(SurfaceHigh).padding(4.dp)) {
                    Icon(Icons.Filled.AddPhotoAlternate, "Anexar imagem", tint = TextSecondary)
                }
                val canSend = (input.isNotBlank() || pendingImagePath != null)
                if (busy) {
                    IconButton(
                        onClick = { vm.interruptTurn() },
                        modifier = Modifier.clip(CircleShape).background(AccentRed).padding(4.dp),
                    ) { Icon(Icons.Filled.Stop, "Interromper", tint = Color.White) }
                } else {
                    IconButton(
                        onClick = {
                            vm.sendMessage(input.trim(), pendingImagePath)
                            input = ""
                            pendingImagePath = null
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (canSend) AccentPurple else SurfaceHigh)
                            .padding(4.dp),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "Enviar", tint = if (canSend) Color.White else TextTertiary) }
                }
            }
            Row(Modifier.padding(top = 6.dp, start = 12.dp)) {
                Text(
                    "modelo: ${vm.container.codex.currentModel ?: "padrão"} · aprovação: ${vm.container.prefs.approvalPolicy}",
                    fontSize = 10.sp,
                    color = TextTertiary,
                )
            }
        }
    }

    // ---- aprovação (bottom sheet) ----
    approval?.let { req ->
        ApprovalSheet(req) { decision -> vm.respondApproval(decision) }
    }
}

@Composable
private fun ItemCard(item: ChatItem) {
    when (item) {
        is ChatItem.AgentMessage -> if (item.id.startsWith("local-")) UserBubble(item.text) else AgentBubble(item)
        is ChatItem.Reasoning -> ReasoningCard(item)
        is ChatItem.CommandExecution -> CommandCard(item)
        is ChatItem.FileChange -> FileChangeCard(item)
        is ChatItem.Plan -> PlanCard(item)
        is ChatItem.McpToolCall -> McpCard(item)
        is ChatItem.WebSearch -> WebSearchCard(item)
        is ChatItem.Generic -> Text(
            "· ${item.type}",
            fontSize = 11.sp,
            color = TextTertiary,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.End) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            color = AccentPink,
        ) {
            Text(
                text,
                color = Color.Black,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AgentBubble(item: ChatItem.AgentMessage) {
    Surface(
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        color = Surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .animateContentSize(),
    ) {
        MarkdownText(
            item.text,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalSheet(req: ApprovalRequest, onDecision: (String) -> Unit) {
    // Cartão claro sobre fundo escuro, como na imagem de referência
    // ("Campaign Analyst asks for approval" com botões pill).
    ModalBottomSheet(
        onDismissRequest = { onDecision("decline") },
        containerColor = Color(0xFFFFFFFF),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "OpenCodex asks for approval",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Color(0xFF111111),
            )
            when (req.kind) {
                "command" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GppGood, null, Modifier.size(18.dp), tint = Color(0xFF111111))
                        Spacer(Modifier.width(8.dp))
                        Text("Run a command", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF111111))
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEFEFF1)) {
                        Text(
                            req.command ?: "?",
                            fontFamily = Mono,
                            fontSize = 13.sp,
                            color = Color(0xFF222222),
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        )
                    }
                    req.cwd?.let { Text("em $it", fontSize = 11.sp, color = Color(0xFF888888)) }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GppGood, null, Modifier.size(18.dp), tint = Color(0xFF111111))
                        Spacer(Modifier.width(8.dp))
                        Text("Editar arquivos", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF111111))
                    }
                    req.changes.forEach { ch ->
                        Text(ch.path, fontFamily = Mono, fontSize = 12.sp, color = Color(0xFF444444))
                    }
                }
            }
            req.reason?.let { Text(req.reason, fontSize = 13.sp, color = Color(0xFF666666)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    onClick = { onDecision("decline") },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFFE9E9EC),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Negar", color = Color(0xFF111111), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp)style = androidx.compose.ui.text.TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
                Surface(
                    onClick = { onDecision("acceptForSession") },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFFE9E9EC),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Sempre (sessão)", color = Color(0xFF111111), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp), style = androidx.compose.ui.text.TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
                Surface(
                    onClick = { onDecision("accept") },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF111111),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Aprovar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp), style = androidx.compose.ui.text.TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
            }
            Text("Aguardando sua aprovação", fontSize = 11.sp, color = AccentPink, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
