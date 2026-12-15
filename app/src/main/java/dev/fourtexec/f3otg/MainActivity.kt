package dev.fourtexec.f3otg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.fourtexec.f3otg.ui.AppRoot
import dev.fourtexec.f3otg.ui.MainViewModel
import dev.fourtexec.f3otg.ui.theme.F3OtgTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            F3OtgTheme {
                val viewModel: MainViewModel = viewModel()
                AppRoot(viewModel)
            }
        }
    }
}
