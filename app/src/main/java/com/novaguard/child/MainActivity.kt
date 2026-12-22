package com.novaguard.child

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.novaguard.child.sync.SyncForegroundService
import com.novaguard.child.ui.ChildViewModel
import com.novaguard.child.ui.screens.ChildApp
import com.novaguard.child.ui.theme.NovaChildTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ChildViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NovaChildTheme {
                ChildApp(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        if ((application as NovaChildApp).container.prefs.link.value != null) {
            SyncForegroundService.start(this)
        }
    }
}
