package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel

@Composable
fun RtcOverlay(viewModel: BaseGameScreenViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var ramSize by remember { mutableStateOf<Int?>(null) }
    var ramPreview by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("RTC pronto") }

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
                    Text("Real-Time Corruptor — teste inicial")
                    Button(
                        onClick = {
                            val retroView = viewModel.retroGameView.retroGameView
                            if (retroView == null) {
                                status = "Core ainda não inicializado"
                                ramSize = null
                                ramPreview = null
                            } else {
                                runCatching {
                                    val size = retroView.getMemorySize(2)
                                    ramSize = size
                                    if (size <= 0) {
                                        ramPreview = null
                                        status = "RAM não exposta pelo core (id 2)"
                                    } else {
                                        val bytes = retroView.readMemory(2, 0, minOf(16, size))
                                        ramPreview = bytes?.joinToString(" ") {
                                            "%02X".format(it.toInt() and 0xFF)
                                        }
                                        status = if (bytes == null) {
                                            "Falha ao ler RAM"
                                        } else {
                                            "Leitura de RAM concluída"
                                        }
                                    }
                                }.onFailure {
                                    status = "Erro ao acessar RAM: ${it.javaClass.simpleName}"
                                    ramSize = null
                                    ramPreview = null
                                }
                            }
                        },
                    ) {
                        Text("Testar RAM")
                    }
                    Text(status)
                    ramSize?.let { Text("Tamanho: $it bytes") }
                    ramPreview?.let { Text("Offset 0x00000000: $it") }
                    Text("Somente leitura nesta etapa.")
                }
            }
        }
    }
}
