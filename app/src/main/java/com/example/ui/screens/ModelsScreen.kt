package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.LocalModelEntity
import com.example.data.model.DeviceCapabilities
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadStatus
import com.example.data.model.HfModelSummary
import com.example.data.model.ModelSource
import com.example.data.model.estimateRuntimeRamBytes
import com.example.data.model.evaluateFit
import com.example.data.model.formatBytes
import com.example.data.model.formatCompactCount
import com.example.data.model.formatEta
import com.example.engine.RuntimeState
import com.example.ui.components.ConsoleCard
import com.example.ui.components.FitBadge
import com.example.ui.components.TagBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.HfSearchState
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.RepoFilesState

@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    onTriggerImport: () -> Unit,
    onModelLoadedNavigateChat: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val allModels by viewModel.allModels.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val device by viewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val hfQuery by viewModel.hfQuery.collectAsStateWithLifecycle()
    val hfState by viewModel.hfSearchState.collectAsStateWithLifecycle()
    val repoFilesState by viewModel.repoFilesState.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(1) } // Start on Curated so first-timers immediately see starter models
    val tabs = listOf("My Models", "Curated", "Hugging Face")

    val readyModels = remember(allModels) { allModels.filter { it.downloadStatus == DownloadStatus.READY } }
    val curatedModels = remember(allModels) { allModels.filter { it.source == ModelSource.CURATED } }

    LaunchedEffect(toast) {
        if (toast != null) {
            onShowMessage(toast!!)
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(selectedTab) {
        viewModel.refreshDeviceStats()
        if (selectedTab == 2 && hfState is HfSearchState.Idle) {
            viewModel.triggerHfSearch()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Model Manager", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "RAM free: ${formatBytes(device.availableRamBytes)} • Disk free: ${formatBytes(device.freeStorageBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onTriggerImport,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("import_gguf_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Rounded.FileUpload,
                        contentDescription = "Import local GGUF file",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Import", color = MaterialTheme.colorScheme.primary)
                }
            }

            // Local SAF Import progress banner
            AnimatedVisibility(visible = importProgress != null) {
                ConsoleCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Text("Validating & importing .gguf file…", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { importProgress ?: 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            // Hardware RAM Meter
            DeviceRamBar(
                device = device,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(12.dp))

            // Shelf Selector
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                        modifier = Modifier.testTag("models_tab_$index")
                    ) {
                        val badge = if (index == 0 && readyModels.isNotEmpty()) " (${readyModels.size})" else ""
                        Text("$title$badge", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (readyModels.isEmpty()) {
                            item {
                                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("No local models yet", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Pick a starter GGUF model from the Curated tab, search Hugging Face, or import an existing .gguf file from your phone.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { selectedTab = 1 }) {
                                        Text("Explore Curated Models")
                                    }
                                }
                            }
                        } else {
                            items(readyModels, key = { it.id }) { model ->
                                LocalModelCard(
                                    model = model,
                                    device = device,
                                    runtimeState = runtimeState,
                                    downloadProgress = downloads[model.id],
                                    onDownload = { viewModel.downloadCurated(model) },
                                    onCancel = { viewModel.cancelDownload(model.id) },
                                    onLoad = { viewModel.loadModel(model, onModelLoadedNavigateChat) },
                                    onUnload = { viewModel.unloadModel() },
                                    onDelete = { viewModel.deleteModel(model) }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(curatedModels, key = { it.id }) { model ->
                            LocalModelCard(
                                model = model,
                                device = device,
                                runtimeState = runtimeState,
                                downloadProgress = downloads[model.id],
                                onDownload = { viewModel.downloadCurated(model) },
                                onCancel = { viewModel.cancelDownload(model.id) },
                                onLoad = { viewModel.loadModel(model, onModelLoadedNavigateChat) },
                                onUnload = { viewModel.unloadModel() },
                                onDelete = { viewModel.deleteModel(model) }
                            )
                        }
                    }
                }

                2 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = hfQuery,
                            onValueChange = { viewModel.updateHfQuery(it) },
                            placeholder = { Text("Search Hugging Face GGUF (e.g. llama, qwen, gemma)…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (hfQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.updateHfQuery("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { viewModel.triggerHfSearch() }),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("hf_search_input")
                        )
                        Spacer(Modifier.height(10.dp))

                        when (val s = hfState) {
                            HfSearchState.Idle, HfSearchState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            "Querying Hugging Face Hub…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            is HfSearchState.Error -> {
                                ConsoleCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                ) {
                                    Text("Search unavailable", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.height(4.dp))
                                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(onClick = { viewModel.triggerHfSearch() }) {
                                        Text("Retry")
                                    }
                                }
                            }

                            is HfSearchState.Success -> {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(s.items, key = { it.repoId }) { repo ->
                                        HfRepoCard(
                                            repo = repo,
                                            repoFilesState = repoFilesState,
                                            device = device,
                                            onExpandToggle = { viewModel.loadRepoFiles(repo.repoId) },
                                            onDownloadFile = { file ->
                                                viewModel.downloadHfFile(repo.repoId, file)
                                                selectedTab = 1
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRamBar(device: DeviceCapabilities, modifier: Modifier = Modifier) {
    val usedRatio = ((device.totalRamBytes - device.availableRamBytes).toFloat() / device.totalRamBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    ConsoleCard(modifier = modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Device Memory", style = MaterialTheme.typography.labelMedium)
            }
            Text(
                "${formatBytes(device.totalRamBytes - device.availableRamBytes)} / ${formatBytes(device.totalRamBytes)} used",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { usedRatio },
            color = if (usedRatio > 0.8f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun LocalModelCard(
    model: LocalModelEntity,
    device: DeviceCapabilities,
    runtimeState: RuntimeState,
    downloadProgress: DownloadProgress?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    val fit = remember(model.estimatedRamBytes, device.totalRamBytes) {
        evaluateFit(model.estimatedRamBytes, device)
    }
    val isLoaded = (runtimeState as? RuntimeState.Loaded)?.model?.id == model.id
    val isLoadingThis = (runtimeState as? RuntimeState.Loading)?.model?.id == model.id
    val isDownloading = downloadProgress?.status == DownloadStatus.DOWNLOADING || model.downloadStatus == DownloadStatus.DOWNLOADING

    ConsoleCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = when {
            isLoaded -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
            isDownloading -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(model.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    model.repoId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            FitBadge(fit)
        }

        Spacer(Modifier.height(6.dp))
        Text(
            model.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TagBadge(model.parameterLabel)
            TagBadge(model.quantization)
            TagBadge(formatBytes(model.fileSizeBytes))
            TagBadge("~${formatBytes(model.estimatedRamBytes)} RAM")
        }

        if (isDownloading) {
            Spacer(Modifier.height(12.dp))
            val frac = downloadProgress?.fraction ?: 0f
            LinearProgressIndicator(
                progress = { frac },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${(frac * 100).toInt()}% • ${formatBytes(downloadProgress?.downloadedBytes ?: model.downloadedBytes)} / ${formatBytes(downloadProgress?.totalBytes ?: model.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "${formatBytes(downloadProgress?.bytesPerSecond ?: 0L)}/s • ETA ${formatEta(downloadProgress?.etaSeconds)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (downloadProgress?.status == DownloadStatus.FAILED && !downloadProgress.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                downloadProgress.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                isLoadingThis -> {
                    Button(onClick = {}, enabled = false, modifier = Modifier.weight(1f).height(48.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Loading…")
                    }
                }
                isLoaded -> {
                    OutlinedButton(
                        onClick = onUnload,
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unload", color = MaterialTheme.colorScheme.secondary)
                    }
                }
                model.downloadStatus == DownloadStatus.READY -> {
                    Button(
                        onClick = onLoad,
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load Model", fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete model",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                isDownloading -> {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pause / Cancel", color = MaterialTheme.colorScheme.error)
                    }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (model.downloadStatus == DownloadStatus.PAUSED || model.downloadStatus == DownloadStatus.FAILED) {
                                "Resume Download"
                            } else {
                                "Download (${formatBytes(model.fileSizeBytes)})"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HfRepoCard(
    repo: HfModelSummary,
    repoFilesState: RepoFilesState,
    device: DeviceCapabilities,
    onExpandToggle: () -> Unit,
    onDownloadFile: (com.example.data.model.HfRepoFile) -> Unit
) {
    val isExpanded = (repoFilesState as? RepoFilesState.Success)?.repoId == repo.repoId
    val isLoading = (repoFilesState as? RepoFilesState.Loading)?.repoId == repo.repoId
    val errorMsg = (repoFilesState as? RepoFilesState.Error)?.takeIf { it.repoId == repo.repoId }?.message

    ConsoleCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onExpandToggle() },
        borderColor = if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(repo.modelName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${repo.author} • ${formatCompactCount(repo.downloads)} downloads • ${formatCompactCount(repo.likes)} likes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = "Inspect GGUF files",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isLoading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (errorMsg != null) {
            Spacer(Modifier.height(8.dp))
            Text(errorMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }

        AnimatedVisibility(visible = isExpanded) {
            val files = (repoFilesState as? RepoFilesState.Success)?.files.orEmpty()
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (files.isEmpty()) {
                    Text(
                        "No standalone .gguf files found in main branch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    files.take(10).forEach { file ->
                        val fit = evaluateFit(estimateRuntimeRamBytes(file.sizeBytes, 2048), device)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        file.filename,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TagBadge(file.quantization)
                                        TagBadge(formatBytes(file.sizeBytes))
                                        FitBadge(fit)
                                    }
                                }
                                TextButton(onClick = { onDownloadFile(file) }) {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Get")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
