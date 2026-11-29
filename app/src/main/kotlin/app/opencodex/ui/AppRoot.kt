package app.opencodex.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opencodex.ui.screens.AgentScreen
import app.opencodex.ui.screens.FilesScreen
import app.opencodex.ui.screens.HomeScreen
import app.opencodex.ui.screens.LoginScreen
import app.opencodex.ui.screens.LogsScreen
import app.opencodex.ui.screens.ReviewScreen
import app.opencodex.ui.screens.SettingsScreen
import app.opencodex.ui.screens.SetupScreen

/** Raiz do app: troca de telas com transição sutil (barata: só fade). */
@Composable
fun AppRoot(vm: AppViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.startFlow() }

    Surface(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background,
    ) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn(androidx.compose.animation.core.tween(150)) togetherWith fadeOut(androidx.compose.animation.core.tween(150)) },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Setup -> SetupScreen(vm)
                Screen.Login -> LoginScreen(vm)
                Screen.Home -> HomeScreen(vm)
                is Screen.Agent -> AgentScreen(vm, s.projectId)
                is Screen.Review -> ReviewScreen(vm, s.projectId)
                is Screen.Files -> FilesScreen(vm, s.projectId, s.subPath)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Logs -> LogsScreen(vm)
            }
        }
    }
}
