package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.db.ServerLogEntity
import com.example.data.model.ServerHostMode
import com.example.engine.RuntimeState
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.ConsoleCard
import com.example.ui.components.PulseDot
import com.example.ui.components.TagBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.ServerViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ServerScreen(
    viewModel: ServerViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val config by viewModel.serverConfig.collectAsStateWithLifecycle()
    val status by viewModel.serverStatus.collectAsStateWithLifecycle()
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val lanIp by viewModel.lanIp.collectAsStateWithLifecycle()
    val pingResult by viewModel.pingResult.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()

    var portDraft by remember(config.port) { mutableStateOf(config.port.toString()) }
    var revealKey by remember { mutableStateOf(false) }
    var selectedSnippet by remember { mutableIntStateOf(0) }
    var uptimeSeconds by remember { mutableLongStateOf(0L) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Proceed starting server gracefully even if notification permission is denied
        viewModel.toggleServer(context)
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            onShowMessage(toast!!)
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(status.isRunning, status.startedAtMs) {
        while (status.isRunning && status.startedAtMs != null) {
            uptimeSeconds = ((System.currentTimeMillis() - status.startedAtMs!!) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
        if (!status.isRunning) uptimeSeconds = 0L
    }

    LaunchedEffect(Unit) {
        viewModel.refreshLanIp()
    }

    val activeModelId = (runtimeState as? RuntimeState.Loaded)?.model?.id ?: "pocketlm-local"
    val activeModelName = (runtimeState as? RuntimeState.Loaded)?.model?.name ?: "No model loaded"
    val liveUrl = if (status.isRunning) status.displayUrl else config.displayBaseUrl(lanIp)
    val accent by animateColorAsState(
        targetValue = if (status.isRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
        label = "server_accent"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Server Control Deck
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_console_hero_1797993720880),
                            contentDescription = "Local API Server deck background",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                        )
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PulseDot(
                                        color = if (status.isRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        isPulsing = status.isRunning,
                                        size = 10.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (status.isRunning) "SERVER ONLINE" else "SERVER OFFLINE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (status.isRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (status.isRunning) {
                                    TagBadge(
                                        text = formatUptime(uptimeSeconds),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("OpenAI-Compatible API", style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = liveUrl,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    copyToClipboard(context, "Base URL", liveUrl)
                                    onShowMessage("Base URL copied")
                                }) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy base URL",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Active model: $activeModelName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (!status.errorMessage.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = status.errorMessage!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        if (!status.isRunning &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.toggleServer(context)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (status.isRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                        contentColor = if (status.isRunning) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("server_toggle_button")
                                ) {
                                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (status.isRunning) "Stop Server" else "Start Server", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.sendHealthPing() },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("server_ping_button"),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ping")
                                }
                            }

                            if (!pingResult.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pingResult!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            // Network & Auth Configuration
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Network & Security", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(12.dp))

                    Text("Bind Interface", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = config.hostMode == ServerHostMode.LOCALHOST,
                            onClick = { viewModel.setHostMode(ServerHostMode.LOCALHOST) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) {
                            Text("Localhost (127.0.0.1)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SegmentedButton(
                            selected = config.hostMode == ServerHostMode.LAN,
                            onClick = { viewModel.setHostMode(ServerHostMode.LAN) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) {
                            Text("LAN (0.0.0.0)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = portDraft,
                            onValueChange = { if (it.length <= 5) portDraft = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.setPort(portDraft) },
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("Apply")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require Bearer API Key", style = MaterialTheme.typography.titleSmall)
                            Text("Protects /v1/* endpoints on shared Wi-Fi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = config.requireApiKey,
                            onCheckedChange = { viewModel.setRequireApiKey(it) }
                        )
                    }

                    if (config.requireApiKey) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (revealKey) config.apiKey else "plm-••••••••••••••••••••••••",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { revealKey = !revealKey }) {
                                    Icon(
                                        if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle key visibility",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    copyToClipboard(context, "API Key", config.apiKey)
                                    onShowMessage("API key copied")
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy API key", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { viewModel.regenerateApiKey() }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate API key", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable CORS Headers", style = MaterialTheme.typography.titleSmall)
                            Text("Allows web apps & local browser tools to connect", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = config.enableCors,
                            onCheckedChange = { viewModel.setEnableCors(it) }
                        )
                    }
                }
            }

            // SDK Connection Snippets
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Client Snippets", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val snippetTabs = listOf("cURL", "Python", "JS")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        snippetTabs.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = selectedSnippet == idx,
                                onClick = { selectedSnippet = idx },
                                shape = SegmentedButtonDefaults.itemShape(idx, snippetTabs.size)
                            ) {
                                Text(label)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val code = when (selectedSnippet) {
                        0 -> viewModel.buildCurlSnippet(config, activeModelId)
                        1 -> viewModel.buildPythonSnippet(config, activeModelId)
                        else -> viewModel.buildJsSnippet(config, activeModelId)
                    }
                    val lang = when (selectedSnippet) {
                        0 -> "bash"
                        1 -> "python"
                        else -> "javascript"
                    }
                    CodeBlockCard(
                        code = code,
                        language = lang,
                        onCopied = { onShowMessage("Snippet copied") }
                    )
                }
            }

            // Request Inspector Logs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Request Inspector (${logs.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { viewModel.clearLogs() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No API requests captured yet. Start the server and tap Ping or connect with curl / OpenAI SDK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(logs, key = { it.id }) { entry ->
                    ServerLogRow(entry)
                }
            }
        }
    }
}

@Composable
private fun ServerLogRow(entry: ServerLogEntity) {
    val timeText = remember(entry.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestamp))
    }
    val statusColor = when {
        entry.statusCode in 200..299 -> MaterialTheme.colorScheme.secondary
        entry.statusCode in 400..499 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TagBadge(entry.method, contentColor = MaterialTheme.colorScheme.primary)
                TagBadge(entry.statusCode.toString(), contentColor = statusColor)
                if (entry.isStreaming) {
                    TagBadge("SSE", contentColor = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    text = entry.path,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(entry.clientIp)
                    append(" • ")
                    append("${entry.latencyMs}ms")
                    if (entry.completionTokens > 0) {
                        append(" • ${entry.completionTokens} tok")
                    }
                    if (!entry.errorSummary.isNullOrBlank()) {
                        append(" • ${entry.errorSummary}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatUptime(seconds: Long): String {
    val h = seconds / 3600L
    val m = (seconds % 3600L) / 60L
    val s = seconds % 60L
    return if (h > 0) String.format(Locale.US, "%dh %02dm %02ds", h, m, s)
    else String.format(Locale.US, "%02dm %02ds", m, s)
}
