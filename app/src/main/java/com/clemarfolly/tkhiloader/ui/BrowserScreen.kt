package com.clemarfolly.tkhiloader.ui

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clemarfolly.tkhiloader.audio.ProgramFormats
import com.clemarfolly.tkhiloader.remote.RemoteEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(mainVm: MainViewModel, serverId: String, onBack: () -> Unit, onLoaded: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm: BrowserViewModel = viewModel(key = "browse-$serverId") { BrowserViewModel(app, serverId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<RemoteEntry?>(null) }

    BackHandler { if (!vm.up()) onBack() }

    val shown = remember(ui.entries, settings.showAllFiles) {
        if (settings.showAllFiles) ui.entries else ui.entries.filter { it.isDir || ProgramFormats.isSupported(it.name) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (!vm.up()) onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                    }
                },
                title = {
                    Column {
                        Text(vm.server?.name ?: "Servidor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            displayPath(ui.currentPath),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { mainVm.updateSettings { it.copy(showAllFiles = !it.showAllFiles) } }) {
                        Icon(
                            if (settings.showAllFiles) Icons.Filled.FilterListOff else Icons.Filled.FilterList,
                            if (settings.showAllFiles) "Mostrando todos os arquivos" else "Mostrando só programas",
                        )
                    }
                    IconButton(onClick = { vm.refresh() }) { Icon(Icons.Filled.Refresh, "Atualizar") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (ui.downloading != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    "Baixando ${ui.downloading}...",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            when {
                ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                ui.error != null -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Erro ao acessar o servidor", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(ui.error ?: "", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { vm.refresh() }) { Text("Tentar novamente") }
                }
                shown.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (ui.entries.isEmpty()) "Pasta vazia."
                        else "Nenhum programa (.p, .81, .p81) nesta pasta.\nUse o filtro para ver todos os arquivos.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.path }) { e ->
                        ListItem(
                            modifier = Modifier.clickable(enabled = ui.downloading == null) {
                                if (e.isDir) vm.enter(e) else selected = e
                            },
                            leadingContent = {
                                Icon(
                                    if (e.isDir) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                    null,
                                    tint = if (e.isDir || ProgramFormats.isSupported(e.name)) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            headlineContent = { Text(e.name) },
                            supportingContent = e.size?.let { { Text("$it bytes") } },
                            trailingContent = if (!e.isDir && ProgramFormats.isSupported(e.name)) {
                                {
                                    Row {
                                        IconButton(enabled = ui.downloading == null, onClick = {
                                            vm.download(e, onDone = { bytes ->
                                                if (mainVm.loadProgram(e.name, bytes, vm.server?.name ?: "Servidor")) onLoaded()
                                            }, onError = { mainVm.toast(it) })
                                        }) { Icon(Icons.Filled.PlayArrow, "Carregar no player") }
                                        IconButton(enabled = ui.downloading == null, onClick = {
                                            vm.download(e, onDone = { mainVm.saveToLibrary(e.name, it) }, onError = { mainVm.toast(it) })
                                        }) { Icon(Icons.Filled.Download, "Baixar para a biblioteca") }
                                    }
                                }
                            } else null,
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    selected?.let { e ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(e.name) },
            text = {
                Column {
                    if (!ProgramFormats.isSupported(e.name)) {
                        Text(
                            "Extensão não reconhecida. O arquivo será tratado como .p.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = null
                            vm.download(e, onDone = { bytes ->
                                if (mainVm.loadProgram(e.name, bytes, vm.server?.name ?: "Servidor")) onLoaded()
                            }, onError = { mainVm.toast(it) })
                        },
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text("Carregar no player")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = null
                            vm.download(e, onDone = { mainVm.saveToLibrary(e.name, it) }, onError = { mainVm.toast(it) })
                        },
                    ) {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text("Baixar para a biblioteca")
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancelar") } },
        )
    }
}

private fun displayPath(path: String): String =
    runCatching { java.net.URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path)
