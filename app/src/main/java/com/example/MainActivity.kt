package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.GenerationActivity
import com.example.server.LocalApiService
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.ServerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PocketLmTheme
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.PocketLmViewModelFactory
import com.example.ui.viewmodel.ServerViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

enum class ConsoleTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CHAT("Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
    MODELS("Models", Icons.Rounded.Memory, Icons.Outlined.Memory, "nav_models"),
    SERVER("Server", Icons.Rounded.Dns, Icons.Outlined.Dns, "nav_server"),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as PocketLmApplication).container
        val factory = PocketLmViewModelFactory(container)

        setContent {
            PocketLmTheme {
                PocketLmApp(
                    factory = factory,
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PocketLmApp(
    factory: PocketLmViewModelFactory,
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val chatViewModel: ChatViewModel = viewModel(factory = factory)
    val modelsViewModel: ModelsViewModel = viewModel(factory = factory)
    val serverViewModel: ServerViewModel = viewModel(factory = factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)

    val serverStatus by LocalApiService.serverStatus.collectAsStateWithLifecycle()
    val activity by chatViewModel.generationActivity.collectAsStateWithLifecycle()
    val settingsConfig by settingsViewModel.config.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(ConsoleTab.CHAT) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { msg ->
            scope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Zero-permission Android Storage Access Framework document picker for .gguf files
    val ggufPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            currentTab = ConsoleTab.MODELS
            modelsViewModel.importLocalFile(uri)
        }
    }

    val shouldKeepAwake = settingsConfig.keepScreenOn &&
        (activity !is GenerationActivity.Idle || serverStatus.isRunning)

    DisposableEffect(shouldKeepAwake) {
        onKeepScreenOnChanged(shouldKeepAwake)
        onDispose { onKeepScreenOnChanged(false) }
    }

    // Back from secondary tabs returns to Chat
    BackHandler(enabled = currentTab != ConsoleTab.CHAT) {
        currentTab = ConsoleTab.CHAT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        ConsoleTab.CHAT -> ChatScreen(
                            viewModel = chatViewModel,
                            onNavigateToModels = { currentTab = ConsoleTab.MODELS },
                            onTriggerImport = { ggufPicker.launch(arrayOf("*/*")) },
                            onShowMessage = showMessage
                        )
                        ConsoleTab.MODELS -> ModelsScreen(
                            viewModel = modelsViewModel,
                            onTriggerImport = { ggufPicker.launch(arrayOf("*/*")) },
                            onModelLoadedNavigateChat = { currentTab = ConsoleTab.CHAT },
                            onShowMessage = showMessage
                        )
                        ConsoleTab.SERVER -> ServerScreen(
                            viewModel = serverViewModel,
                            onShowMessage = showMessage
                        )
                        ConsoleTab.SETTINGS -> SettingsScreen(
                            viewModel = settingsViewModel,
                            onShowMessage = showMessage
                        )
                    }
                }
            }
        }
    }
}
