package com.novaguard.child.enforcement

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novaguard.child.NovaChildApp
import com.novaguard.child.ui.GradientButton
import com.novaguard.child.ui.theme.NovaChildTheme
import com.novaguard.child.ui.theme.NovaColors
import com.novaguard.child.ui.theme.NovaGradients

/** The visible "time is up" screen. It always says why the app was closed. */
class BlockActivity : ComponentActivity() {

    private var appLabel by mutableStateOf("")
    private var message by mutableStateOf("")
    private var requestStatus by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readIntent(intent)
        onBackPressedDispatcher.addCallback(this) { goHome() }
        setContent {
            NovaChildTheme {
                BlockScreen(
                    appLabel = appLabel,
                    message = message,
                    requestStatus = requestStatus,
                    onHome = { goHome() },
                    onAskMore = { askForMoreTime() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
        requestStatus = null
    }

    private fun readIntent(intent: Intent?) {
        appLabel = intent?.getStringExtra(EXTRA_LABEL).orEmpty()
        message = intent?.getStringExtra(EXTRA_MESSAGE).orEmpty()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    private fun askForMoreTime() {
        val sent = (application as NovaChildApp).container.syncManager.requestExtension(appLabel)
        requestStatus = if (sent) {
            "Your parent has been asked. Please wait for their answer."
        } else {
            "You asked a moment ago. Please wait a few minutes before asking again."
        }
    }

    companion object {
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_MESSAGE = "message"

        fun intent(context: Context, label: String, message: String): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_MESSAGE, message)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

@Composable
private fun BlockScreen(
    appLabel: String,
    message: String,
    requestStatus: String?,
    onHome: () -> Unit,
    onAskMore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaGradients.background)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("NOVA GUARD", color = NovaColors.Cyan, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text("Time is up", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        if (appLabel.isNotBlank()) {
            Text(appLabel, color = NovaColors.TextSecondary, style = MaterialTheme.typography.titleMedium)
        }
        Text(message, textAlign = TextAlign.Center, color = NovaColors.TextPrimary)

        GradientButton("Go to home screen", onClick = onHome)
        OutlinedButton(onClick = onAskMore, modifier = Modifier.padding(top = 4.dp)) {
            Text("Ask my parent for more time")
        }
        requestStatus?.let {
            Text(it, textAlign = TextAlign.Center, color = NovaColors.TextSecondary)
        }
    }
}
