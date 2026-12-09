package com.clemarfolly.tkhiloader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clemarfolly.tkhiloader.audio.TapeEncoder
import com.clemarfolly.tkhiloader.audio.TapePlayer
import com.clemarfolly.tkhiloader.data.LoaderMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(vm: MainViewModel, onOpenLibrary: () -> Unit, onOpenServers: () -> Unit) {
    val program by vm.program.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pb by vm.playback.collectAsStateWithLifecycle()
    val samples by vm.samples.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val playing = pb.status == TapePlayer.Status.PLAYING
    val stopped = pb.status == TapePlayer.Status.STOPPED

    // Mantém a tela ligada enquanto toca.
    val view = LocalView.current
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        if (uri != null) vm.exportWav(uri)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("TK HiLoader") },
                actions = {
                    IconButton(
                        enabled = program != null && stopped,
                        onClick = {
                            val base = program?.name?.substringBeforeLast('.') ?: "programa"
                            exportLauncher.launch("$base.wav")
                        },
                    ) { Icon(Icons.Filled.SaveAlt, "Exportar WAV") }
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
            // ------------------------------------------------ Programa
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    val p = program
                    if (p == null) {
                        Text("Nenhum programa carregado", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Escolha um programa (.p) na biblioteca local ou em um servidor.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenLibrary) {
                                Icon(Icons.Filled.Folder, null); Spacer(Modifier.width(6.dp)); Text("Biblioteca")
                            }
                            OutlinedButton(onClick = onOpenServers) {
                                Icon(Icons.Filled.Dns, null); Spacer(Modifier.width(6.dp)); Text("Servidores")
                            }
                        }
                    } else {
                        Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${p.data.size} bytes · ${p.source}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ------------------------------------------------ Modo de carga
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "Rotina de carregamento",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    ModeOption(
                        selected = settings.mode == LoaderMode.TK85_NATIVE,
                        enabled = stopped,
                        title = "TK85 – rotina nativa",
                        subtitle = "No TK85 digite RAND USR 8630",
                    ) { vm.updateSettings { it.copy(mode = LoaderMode.TK85_NATIVE) } }
                    ModeOption(
                        selected = settings.mode == LoaderMode.HILOAD_48K,
                        enabled = stopped,
                        title = "Loader alternativo (HILOAD)",
                        subtitle = "TK82C/TK83/CP200/ZX81 com 48K: digite LOAD \"\"",
                    ) { vm.updateSettings { it.copy(mode = LoaderMode.HILOAD_48K) } }
                }
            }

            Instructions(settings.mode)

            // ------------------------------------------------ Player
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Waveform(samples, pb.position, playing)
                    Spacer(Modifier.height(8.dp))
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

                    var dragging by remember { mutableStateOf<Float?>(null) }
                    val fraction = if (pb.total > 0) pb.position.toFloat() / pb.total else 0f
                    Slider(
                        value = dragging ?: fraction,
                        onValueChange = { dragging = it },
                        onValueChangeFinished = { dragging?.let { vm.seekTo(it) }; dragging = null },
                        enabled = pb.total > 0,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val shown = dragging?.let { (it * pb.total).toInt() } ?: pb.position
                        Text(formatTime(shown), fontFamily = FontFamily.Monospace)
                        Text(statusText(pb.status), color = MaterialTheme.colorScheme.primary)
                        Text(formatTime(pb.total), fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val canPlay = program != null && !busy
                        FilledTonalIconButton(onClick = { vm.seekBy(-1000) }, enabled = canPlay) {
                            Icon(Icons.Filled.FastRewind, "Voltar 1 s")
                        }
                        FilledTonalIconButton(onClick = { vm.stop() }, enabled = !stopped) {
                            Icon(Icons.Filled.Stop, "Parar")
                        }
                        FilledIconButton(
                            onClick = { vm.togglePlay() },
                            enabled = canPlay,
                            modifier = Modifier.size(72.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(),
                        ) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (playing) "Pausar" else "Tocar",
                                Modifier.size(40.dp),
                            )
                        }
                        FilledTonalIconButton(onClick = { vm.seekBy(1000) }, enabled = canPlay) {
                            Icon(Icons.Filled.FastForward, "Avançar 1 s")
                        }
                    }
                }
            }

            // ------------------------------------------------ Opções
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Opções", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Inverter polaridade do sinal", Modifier.weight(1f))
                        Switch(
                            checked = settings.invertPolarity,
                            enabled = stopped,
                            onCheckedChange = { v -> vm.updateSettings { it.copy(invertPolarity = v) } },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    var silence by remember(settings.silenceMs) { mutableStateOf(settings.silenceMs.toFloat()) }
                    Text("Silêncio antes dos dados: ${silence.toInt()} ms")
                    Slider(
                        value = silence,
                        onValueChange = { silence = (it / 250f).toInt() * 250f },
                        onValueChangeFinished = { vm.updateSettings { s -> s.copy(silenceMs = silence.toInt()) } },
                        valueRange = 0f..5000f,
                        steps = 19,
                        enabled = stopped,
                    )
                    Text(
                        "Dica: use o volume de mídia no máximo e desative equalizadores/efeitos de áudio. " +
                            "Se o carregamento falhar, experimente inverter a polaridade.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeOption(selected: Boolean, enabled: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Instructions(mode: LoaderMode) {
    val (cmd, text) = when (mode) {
        LoaderMode.TK85_NATIVE -> "RAND USR 8630" to
            "No TK85, digite o comando abaixo, pressione NEW LINE e em seguida toque em Play."
        LoaderMode.HILOAD_48K -> "LOAD \"\"" to
            "No ZX81/clone (48K de RAM), digite o comando abaixo, pressione NEW LINE e toque em Play. " +
            "Primeiro é carregado o HILOAD (velocidade normal) e depois o programa em alta velocidade."
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(cmd, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            if (mode == LoaderMode.HILOAD_48K) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "HILOAD para TK82C/TK83/CP200/ZX81 por Kelly Abrantes Murta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** Desenha a forma de onda em torno da posição atual. */
@Composable
private fun Waveform(samples: ShortArray?, position: Int, playing: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
    ) {
        val mid = size.height / 2
        drawLine(axis, Offset(0f, mid), Offset(size.width, mid), 1f)
        val s = samples ?: return@Canvas
        if (s.isEmpty() || (!playing && position == 0)) return@Canvas
        val window = 600
        val start = (position - window / 2).coerceIn(0, maxOf(0, s.size - window))
        val end = minOf(s.size, start + window)
        if (end - start < 2) return@Canvas
        val path = Path()
        val dx = size.width / (end - start - 1)
        for (i in start until end) {
            val x = (i - start) * dx
            val y = mid - s[i] / 32768f * (mid - 4)
            if (i == start) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2f))
    }
}

private fun statusText(s: TapePlayer.Status) = when (s) {
    TapePlayer.Status.STOPPED -> "Parado"
    TapePlayer.Status.PLAYING -> "Tocando"
    TapePlayer.Status.PAUSED -> "Pausado"
}

private fun formatTime(samples: Int): String {
    val secs = samples.toDouble() / TapeEncoder.SAMPLE_RATE
    return String.format(Locale.ROOT, "%d:%05.2f", (secs / 60).toInt(), secs % 60)
}
