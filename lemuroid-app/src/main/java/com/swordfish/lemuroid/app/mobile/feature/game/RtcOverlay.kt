package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RtcOverlay(viewModel: BaseGameScreenViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var ramSize by remember { mutableStateOf<Int?>(null) }
    var ramPreview by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("RTC pronto") }
    var bytesPerClick by remember { mutableStateOf(4f) }
    var maxVariation by remember { mutableStateOf(8f) }
    var busy by remember { mutableStateOf(false) }
    var changedBytes by remember { mutableStateOf(0) }
    var failedWrites by remember { mutableStateOf(0) }
    var undoAvailable by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val rtcEngine = remember { RtcEngine() }

    Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Fechar RTC" else "RTC")
        }

        if (expanded) {
            Card {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Real-Time Corruptor — escrita direta na RAM")
                    Button(
                        enabled = !busy,
                        onClick = {
                            val retroView = viewModel.retroGameView.retroGameView
                            if (retroView == null) {
                                status = "Core ainda não inicializado"
                                ramSize = null
                                ramPreview = null
                            } else {
                                busy = true
                                coroutineScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val size = retroView.getMemorySize(RtcEngine.MEMORY_ID)
                                            val preview = if (size > 0) {
                                                retroView.readMemory(RtcEngine.MEMORY_ID, 0, minOf(16, size))
                                            } else {
                                                null
                                            }
                                            size to preview
                                        }
                                    }
                                    busy = false
                                    result.onSuccess { (size, preview) ->
                                        ramSize = size
                                        ramPreview = preview?.joinToString(" ") {
                                            "%02X".format(it.toInt() and 0xFF)
                                        }
                                        status = if (size <= 0) {
                                            "RAM não exposta pelo core (id 2)"
                                        } else if (preview == null) {
                                            "Falha ao ler RAM"
                                        } else {
                                            "Leitura de RAM concluída"
                                        }
                                    }.onFailure {
                                        status = "Erro ao acessar RAM: ${it.javaClass.simpleName}"
                                        ramSize = null
                                        ramPreview = null
                                    }
                                }
                            }
                        },
                    ) {
                        Text("Testar RAM")
                    }

                    Text("Bytes por clique: ${bytesPerClick.toInt()}")
                    Slider(
                        value = bytesPerClick,
                        onValueChange = { bytesPerClick = it },
                        valueRange = 1f..50f,
                        steps = 48,
                        enabled = !busy,
                    )
                    Text("Variação máxima: ${maxVariation.toInt()}")
                    Slider(
                        value = maxVariation,
                        onValueChange = { maxVariation = it },
                        valueRange = 1f..64f,
                        steps = 62,
                        enabled = !busy,
                    )
                    Text("Modo: add (delta aleatório ±variação, byte limitado a 0–255)")
                    Text("Offsets aleatórios desde 0x${RtcEngine.SAFE_OFFSET_START.toString(16).uppercase()} até o fim da RAM")

                    Button(
                        enabled = !busy,
                        onClick = {
                            val retroView = viewModel.retroGameView.retroGameView
                            if (retroView == null) {
                                status = "Core ainda não inicializado"
                            } else {
                                busy = true
                                coroutineScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            rtcEngine.corruptNow(
                                                retroView,
                                                bytesPerClick.toInt().coerceIn(1, 50),
                                                maxVariation.toInt().coerceIn(1, 64),
                                            )
                                        }
                                    }
                                    busy = false
                                    result.onSuccess {
                                        changedBytes = it.changedBytes
                                        failedWrites = it.failedWrites
                                        status = "${it.message} (leituras falhas: ${it.failedReads})"
                                        undoAvailable = rtcEngine.hasUndo()
                                    }.onFailure {
                                        status = "Erro na corrupção: ${it.javaClass.simpleName}"
                                    }
                                }
                            }
                        },
                    ) {
                        Text("Corromper agora")
                    }

                    Button(
                        enabled = !busy && undoAvailable,
                        onClick = {
                            val retroView = viewModel.retroGameView.retroGameView
                            if (retroView == null) {
                                status = "Core ainda não inicializado"
                            } else {
                                busy = true
                                coroutineScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { rtcEngine.undoLast(retroView) }
                                    }
                                    busy = false
                                    result.onSuccess {
                                        changedBytes = it.restoredBytes
                                        failedWrites = it.failedWrites
                                        status = it.message
                                        undoAvailable = rtcEngine.hasUndo()
                                    }.onFailure {
                                        status = "Erro ao desfazer: ${it.javaClass.simpleName}"
                                    }
                                }
                            }
                        },
                    ) {
                        Text("Desfazer última corrupção")
                    }

                    Text(status)
                    Text("Bytes alterados/restaurados: $changedBytes")
                    Text("Falhas de escrita: $failedWrites")
                    ramSize?.let { Text("Tamanho: $it bytes") }
                    ramPreview?.let { Text("Offset 0x00000000: $it") }
                    Text("Sem savestate: leitura/escrita direta no SYSTEM_RAM (ID 2).")
                }
            }
        }
    }
}
