package com.clemarfolly.tkhiloader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clemarfolly.tkhiloader.data.ServerConfig
import com.clemarfolly.tkhiloader.data.ServerType

fun ServerType.icon(): ImageVector = when (this) {
    ServerType.HTTP -> Icons.Filled.Language
    ServerType.FTP -> Icons.Filled.Storage
    ServerType.TNFS -> Icons.Filled.Router
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(vm: MainViewModel, onBrowse: (ServerConfig) -> Unit) {
    val servers by vm.servers.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ServerConfig?>(null) }
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ServerConfig?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { TopAppBar(title = { Text("Servidores") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, "Adicionar servidor") }
        },
    ) { pad ->
        if (servers.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Nenhum servidor cadastrado.\nToque em + para adicionar um servidor HTTP, FTP ou FujiNet (TNFS).",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(pad).fillMaxSize()) {
                items(servers, key = { it.id }) { s ->
                    var menu by remember { mutableStateOf(false) }
                    ListItem(
                        modifier = Modifier.clickable { onBrowse(s) },
                        leadingContent = { Icon(s.type.icon(), null) },
                        headlineContent = { Text(s.name) },
                        supportingContent = { Text("${s.type.label} · ${s.displayAddress}") },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Opções") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Abrir") }, onClick = { menu = false; onBrowse(s) })
                                    DropdownMenuItem(text = { Text("Editar") }, onClick = { menu = false; editing = s })
                                    DropdownMenuItem(text = { Text("Remover") }, onClick = { menu = false; toDelete = s })
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (creating || editing != null) {
        ServerEditDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveServer(it); creating = false; editing = null },
        )
    }

    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remover servidor") },
            text = { Text("Remover \"${s.name}\"?") },
            confirmButton = { TextButton(onClick = { vm.deleteServer(s.id); toDelete = null }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditDialog(initial: ServerConfig?, onDismiss: () -> Unit, onSave: (ServerConfig) -> Unit) {
    var type by remember { mutableStateOf(initial?.type ?: ServerType.HTTP) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: type.defaultPort).toString()) }
    var path by remember { mutableStateOf(initial?.path ?: "/") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var showPass by remember { mutableStateOf(false) }

    val portNum = port.toIntOrNull()
    val valid = address.isNotBlank() && (type == ServerType.HTTP || (portNum != null && portNum in 1..65535))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Novo servidor" else "Editar servidor") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ServerType.entries.forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = {
                                if (port.toIntOrNull() == type.defaultPort || port.isBlank()) port = t.defaultPort.toString()
                                type = t
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, ServerType.entries.size),
                            label = { Text(if (t == ServerType.TNFS) "FujiNet" else t.label) },
                        )
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (type == ServerType.HTTP) {
                    OutlinedTextField(
                        address, { address = it },
                        label = { Text("URL") },
                        placeholder = { Text("http://192.168.0.10/zx81/") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "A URL deve apontar para uma pasta com listagem de diretório habilitada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            address, { address = it },
                            label = { Text("Host") },
                            placeholder = { Text(if (type == ServerType.TNFS) "tnfs.fujinet.online" else "192.168.0.10") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(2f),
                        )
                        OutlinedTextField(
                            port, { port = it.filter(Char::isDigit).take(5) },
                            label = { Text("Porta") },
                            singleLine = true,
                            isError = portNum == null || portNum !in 1..65535,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(path, { path = it }, label = { Text("Pasta inicial") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    user, { user = it },
                    label = { Text(if (type == ServerType.FTP) "Usuário (vazio = anônimo)" else "Usuário (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Senha") },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Mostrar senha")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val base = initial ?: ServerConfig(name = "", type = type, address = "")
                onSave(
                    base.copy(
                        name = name.ifBlank { address.trim() },
                        type = type,
                        address = address.trim(),
                        port = portNum ?: type.defaultPort,
                        path = path.trim().ifBlank { "/" },
                        user = user.trim(),
                        password = password,
                    )
                )
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
