package app.opencodex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import app.opencodex.ui.AppRoot
import app.opencodex.ui.AppViewModel
import app.opencodex.ui.theme.OpenCodexTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge()
        val vm = AppViewModel((application as OpenCodexApp).container)
        setContent {
            OpenCodexTheme {
                AppRoot(vm)
            }
        }
    }
}
