package app.opencodex.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opencodex.ui.theme.AccentOrange
import app.opencodex.ui.theme.AccentPurple
import app.opencodex.ui.theme.Mono
import app.opencodex.ui.theme.TextPrimary
import app.opencodex.ui.theme.TextSecondary

/**
 * Renderizador markdown minimalista (sem WebView, sem dependências):
 * negrito **x**, código `x`, blocos de código ```…``` e listas "- ".
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val segments = splitFences(text)
        segments.forEach { seg ->
            if (seg is CodeBlock) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp),
                ) {
                    Text(
                        seg.code,
                        fontFamily = Mono,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = TextPrimary,
                    )
                }
            } else if (seg is TextSeg) {
                seg.lines.split('\n').forEach { line ->
                    if (line.isBlank()) return@forEach
                    val isList = line.trimStart().startsWith("- ")
                    Text(
                        annotated(line),
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.45f).sp,
                        color = TextPrimary,
                        modifier = if (isList) Modifier.padding(start = 8.dp) else Modifier,
                    )
                }
            }
        }
    }
}

private sealed class Seg
private class TextSeg(val lines: String) : Seg()
private class CodeBlock(val code: String) : Seg()

private fun splitFences(text: String): List<Seg> {
    val out = mutableListOf<Seg>()
    val normal = StringBuilder()
    var inFence = false
    val fence = StringBuilder()
    text.lines().forEach { line ->
        if (line.trimStart().startsWith("```")) {
            if (inFence) {
                out.add(TextSeg(normal.toString()))
                normal.clear()
                out.add(CodeBlock(fence.toString()))
                fence.clear()
                inFence = false
            } else {
                inFence = true
            }
            return@forEach
        }
        if (inFence) fence.appendLine(line) else normal.appendLine(line)
    }
    if (fence.isNotEmpty()) out.add(CodeBlock(fence.toString()))
    if (normal.isNotEmpty()) out.add(TextSeg(normal.toString()))
    return out
}

private fun annotated(line: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val boldRegex = Regex("""\*\*(.+?)\*\*""")
    val codeRegex = Regex("""`(.+?)`""")
    var remaining = line
    while (remaining.isNotEmpty()) {
        val b = boldRegex.find(remaining)
        val c = codeRegex.find(remaining)
        val match = listOfNotNull(b, c).minByOrNull { it.range.first }
        if (match == null) {
            append(remaining)
            break
        }
        append(remaining.substring(0, match.range.first))
        when (match) {
            b -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(match.groupValues[1])
                pop()
            }
            else -> {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = AccentOrange, fontSize = 13.sp))
                append(match.groupValues[1])
                pop()
            }
        }
        remaining = remaining.substring(match.range.last + 1)
        i++
    }
}

/** Diffs coloridos (unificado): linhas + verdes, - vermelhas, @@ cinza. */
@Composable
fun DiffText(diff: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        diff.lines().take(400).forEach { line ->
            val (bg, fg) = when {
                line.startsWith("+++") || line.startsWith("---") -> Pair(null, TextSecondary)
                line.startsWith("+") -> Pair(app.opencodex.ui.theme.DiffAdd, app.opencodex.ui.theme.DiffAddText)
                line.startsWith("-") -> Pair(app.opencodex.ui.theme.DiffDel, app.opencodex.ui.theme.DiffDelText)
                line.startsWith("@@") -> Pair(null, AccentPurple)
                else -> Pair(null, TextSecondary)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (bg != null) Modifier.background(bg) else Modifier),
            ) {
                Text(
                    line.take(220),
                    fontFamily = Mono,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = fg,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        if (diff.lines().size > 400) {
            Text("… (diff truncado)", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(6.dp))
        }
    }
}
