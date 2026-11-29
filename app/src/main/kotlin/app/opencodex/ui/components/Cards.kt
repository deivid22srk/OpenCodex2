package app.opencodex.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opencodex.codex.ChatItem
import app.opencodex.codex.FileUpdate
import app.opencodex.ui.theme.AccentGreen
import app.opencodex.ui.theme.AccentOrange
import app.opencodex.ui.theme.AccentPurple
import app.opencodex.ui.theme.AccentRed
import app.opencodex.ui.theme.Mono
import app.opencodex.ui.theme.SurfaceHigh
import app.opencodex.ui.theme.TextPrimary
import app.opencodex.ui.theme.TextSecondary
import app.opencodex.ui.theme.TextTertiary

/** Cartão de comando executado pelo agente (visual das imagens: card escuro, status, duração). */
@Composable
fun CommandCard(item: ChatItem.CommandExecution) {
    var expanded by remember { mutableStateOf(false) }
    val (icon, color) = when {
        item.status == "inProgress" -> Pair(Icons.Filled.Refresh, AccentOrange)
        item.exitCode == 0 || (item.exitCode == null && item.status == "completed") -> Pair(Icons.Filled.Check, AccentGreen)
        else -> Pair(Icons.Filled.Close, AccentRed)
    }
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = SurfaceHigh),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.status == "inProgress") {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentOrange)
                } else {
                    Icon(icon, null, Modifier.size(16.dp), tint = color)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    item.command.ifBlank { "comando" },
                    fontFamily = Mono,
                    fontSize = 12.sp,
                    color = TextPrimary,
                    maxLines = if (expanded) 20 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                item.durationMs?.let {
                    Text(
                        "${(it / 1000f).toString().take(5)}s",
                        fontSize = 11.sp,
                        color = TextTertiary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Text(
                    if (expanded) "−" else "+",
                    color = TextSecondary,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .clip(CircleShape)
                        .clickable { expanded = !expanded }
                        .padding(4.dp),
                )
            }
            if (item.cwd != null) {
                Text(item.cwd, fontSize = 10.sp, color = TextTertiary, modifier = Modifier.padding(top = 4.dp, start = 24.dp))
            }
            AnimatedVisibility(expanded && item.output.isNotBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(10.dp),
                ) {
                    Text(
                        item.output.take(4000),
                        fontFamily = Mono,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

/** Cartão de edição de arquivos com diff embutido (recolhido por padrão). */
@Composable
fun FileChangeCard(item: ChatItem.FileChange) {
    var expanded by remember { mutableStateOf(false) }
    val done = item.status == "completed"
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = SurfaceHigh),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { expanded = !expanded },
            ) {
                Icon(
                    Icons.Filled.Visibility,
                    null,
                    Modifier.size(16.dp),
                    tint = if (done) AccentGreen else AccentPurple,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Alterações em ${item.changes.size} arquivo(s)",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(item.status, fontSize = 11.sp, color = TextTertiary)
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, Modifier.size(18.dp), tint = TextSecondary)
            }
            item.changes.take(3).forEach { ch ->
                Text(
                    "${ch.path} · ${ch.kind}",
                    fontSize = 11.sp,
                    fontFamily = Mono,
                    color = AccentOrange,
                    modifier = Modifier.padding(start = 24.dp, top = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.changes.take(4).forEach { ch -> DiffCard(ch) }
                }
            }
        }
    }
}

@Composable
private fun DiffCard(change: FileUpdate) {
    Column {
        Text(
            change.path,
            fontFamily = Mono,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(6.dp),
        ) {
            DiffText(change.diff.ifBlank { "(sem diff)" })
        }
    }
}

/** Raciocínio recolhível (resumo do modelo). */
@Composable
fun ReasoningCard(item: ChatItem.Reasoning) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(AccentPurple, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text("Raciocínio", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, Modifier.size(14.dp), tint = TextTertiary)
        }
        AnimatedVisibility(expanded) {
            Text(
                item.summary.ifBlank { "…" },
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp, start = 14.dp),
            )
        }
    }
}

/** Cartão de plano/tarefas. */
@Composable
fun PlanCard(item: ChatItem.Plan) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Terminal, null, Modifier.size(16.dp), tint = AccentPurple)
            Spacer(Modifier.width(8.dp))
            Text("Plano", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
        }
        Text(
            item.text,
            fontSize = 13.sp,
            color = TextPrimary,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        )
    }
}

@Composable
fun McpCard(item: ChatItem.McpToolCall) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceHigh),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(AccentOrange, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text("MCP · ${item.server} · ${item.tool}", fontSize = 12.sp, color = TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(item.status, fontSize = 11.sp, color = TextTertiary)
        }
    }
}

@Composable
fun WebSearchCard(item: ChatItem.WebSearch) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Visibility, null, Modifier.size(14.dp), tint = TextTertiary)
        Spacer(Modifier.width(8.dp))
        Text("Busca: ${item.query}", fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
