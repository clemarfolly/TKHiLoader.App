package com.clemarfolly.tkhiloader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clemarfolly.tkhiloader.data.LocalFile
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: MainViewModel, onLoaded: () -> Unit) {
    val files by vm.library.files.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<LocalFile?>(null) }
    var toRename by remember { mutableStateOf<LocalFile?>(null) }

    LaunchedEffect(Unit) { vm.library.refresh() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Biblioteca local") },
                actions = {
                    IconButton(onClick = { vm.library.refresh() }) { Icon(Icons.Filled.Refresh, "Atualizar") }
                    IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Filled.FileOpen, "Importar do aparelho")
                    }
                },
            )
        },
    ) { pad ->
        if (files.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Nenhum programa na biblioteca.\n\nBaixe de um servidor, importe do aparelho " +
                        "ou envie pelo navegador do computador (aba Upload Wi-Fi).",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(pad).fillMaxSize()) {
                items(files, key = { it.name }) { f ->
                    var menu by remember { mutableStateOf(false) }
                    ListItem(
                        modifier = Modifier.clickable { if (vm.loadLocal(f.name)) onLoaded() },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null) },
                        headlineContent = { Text(f.name) },
                        supportingContent = {
                            Text("${f.size} bytes · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(f.modified))}")
                        },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Opções") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Carregar no player") }, onClick = {
                                        menu = false
                                        if (vm.loadLocal(f.name)) onLoaded()
                                    })
                                    DropdownMenuItem(text = { Text("Renomear") }, onClick = { menu = false; toRename = f })
                                    DropdownMenuItem(text = { Text("Apagar") }, onClick = { menu = false; toDelete = f })
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar arquivo") },
            text = { Text("Apagar \"${f.name}\" da biblioteca local?") },
            confirmButton = { TextButton(onClick = { vm.deleteLocal(f.name); toDelete = null }) { Text("Apagar") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }

    toRename?.let { f ->
        var name by remember(f) { mutableStateOf(f.name) }
        AlertDialog(
            onDismissRequest = { toRename = null },
            title = { Text("Renomear") },
            text = {
                Column { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && name != f.name,
                    onClick = { vm.renameLocal(f.name, name); toRename = null },
                ) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { toRename = null }) { Text("Cancelar") } },
        )
    }
}
