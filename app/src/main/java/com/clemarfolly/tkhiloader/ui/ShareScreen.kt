package com.clemarfolly.tkhiloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreen(vm: MainViewModel) {
    val state by vm.uploadServer.collectAsStateWithLifecycle()
    val files by vm.library.files.collectAsStateWithLifecycle()
    var port by remember { mutableStateOf(state.port.toString()) }
    val portNum = port.toIntOrNull()

    // Enquanto o servidor estiver ativo e esta tela aberta, mantém a tela ligada.
    val view = LocalView.current
    DisposableEffect(state.running) {
        view.keepScreenOn = state.running
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Upload pelo navegador") },
                actions = {
                    IconButton(onClick = { vm.refreshAddresses() }) { Icon(Icons.Filled.Refresh, "Atualizar endereços") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Ative o servidor e abra o endereço abaixo no navegador de um computador conectado " +
                    "à mesma rede Wi-Fi. Pela página você pode enviar, baixar e apagar programas da biblioteca local.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    port, { port = it.filter(Char::isDigit).take(5) },
                    label = { Text("Porta") },
                    singleLine = true,
                    enabled = !state.running,
                    isError = portNum == null || portNum !in 1024..65535,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(120.dp),
                )
                Spacer(Modifier.width(16.dp))
                if (state.running) {
                    OutlinedButton(onClick = { vm.stopUploadServer() }) {
                        Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(6.dp)); Text("Parar servidor")
                    }
                } else {
                    Button(
                        enabled = portNum != null && portNum in 1024..65535,
                        onClick = { vm.startUploadServer(portNum!!) },
                    ) {
                        Icon(Icons.Filled.Wifi, null); Spacer(Modifier.width(6.dp)); Text("Iniciar servidor")
                    }
                }
            }

            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (state.running) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Servidor ativo. Acesse:", color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(8.dp))
                        SelectionContainer {
                            Column {
                                if (state.addresses.isEmpty()) {
                                    Text(
                                        "Nenhum endereço de rede encontrado. Conecte-se ao Wi-Fi.",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                state.addresses.forEach { ip ->
                                    Text(
                                        "http://$ip:${state.port}/",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    "Mantenha o app aberto durante a transferência.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                "${files.size} programa(s) na biblioteca local.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
