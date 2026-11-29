package app.opencodex.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.AccentGreen
import app.opencodex.ui.theme.AccentRed
import app.opencodex.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Login real: chave de API OpenAI ou conta ChatGPT (OAuth oficial do Codex). */
@Composable
fun LoginScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authenticated by vm.authenticated.collectAsStateWithLifecycle()

    var apiKey by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var waitingChatGpt by remember { mutableStateOf(false) }

    LaunchedEffect(authenticated) {
        if (authenticated) vm.navigate(app.opencodex.ui.Screen.Home)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text("Entre no Codex", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Use sua conta ChatGPT (Plus/Pro/Business) ou uma chave de API da OpenAI.",
            fontSize = 14.sp,
            color = TextSecondary,
        )

        // ---- ChatGPT ----
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Conta ChatGPT", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Abre o login oficial do Codex no navegador. O retorno acontece no próprio aparelho.",
                    fontSize = 13.sp,
                    color = TextSecondary,
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = ""
                            try {
                                val url = vm.container.codex.startChatGptLogin()
                                if (url != null) {
                                    waitingChatGpt = true
                                    val ctIntent = CustomTabsIntent.Builder().build()
                                    ctIntent.intent.data = Uri.parse(url)
                                    context.startActivity(ctIntent.intent)
                                } else {
                                    message = "Não foi possível iniciar o login."
                                }
                            } catch (e: Exception) {
                                message = "Falha: ${e.message}"
                            }
                            busy = false
                        }
                    },
                    enabled = !busy,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp)
                    else Text("Entrar com ChatGPT")
                }
                if (waitingChatGpt) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.height(14.dp).width(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Aguardando confirmação do login…", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
        }

        // ---- API key ----
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Chave de API OpenAI", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Registrada pelo próprio CLI do Codex (codex login --with-api-key) e cifrada no aparelho.",
                    fontSize = 13.sp,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("sk-…") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = ""
                            when (val r = vm.container.auth.loginWithApiKey(apiKey.trim())) {
                                is app.opencodex.codex.AuthManager.ApiKeyResult.Ok -> {
                                    vm.checkAuth()
                                    message = "Chave registrada com sucesso."
                                }
                                is app.opencodex.codex.AuthManager.ApiKeyResult.Failed -> message = r.message
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && apiKey.isNotBlank(),
                ) { Text("Salvar chave") }
            }
        }

        if (message.isNotBlank()) {
            Text(message, fontSize = 13.sp, color = if (message.startsWith("Falha") || message.contains("inválida")) AccentRed else AccentGreen)
        }

        Spacer(Modifier.weight(1f))
        TextButton(onClick = { vm.checkAuth() }) { Text("Verificar novamente", color = TextSecondary) }
    }
}
