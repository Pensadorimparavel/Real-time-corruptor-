package com.swordfish.lemuroid.app.mobile.feature.game

import com.swordfish.libretrodroid.GLRetroView
import kotlin.random.Random

/**
 * RTC's first live RAM writer. No savestate is created or loaded here.
 * Memory ID 2 is Libretro SYSTEM_RAM.
 */
class RtcEngine {
    companion object {
        const val MEMORY_ID = 2
        // PS1 kernel/BIOS-sensitive area; change this lower bound if needed.
        const val SAFE_OFFSET_START = 0x10000
    }

    data class Change(val offset: Int, val oldValue: Byte, val newValue: Byte)

    data class CorruptionResult(
        val changedBytes: Int,
        val failedWrites: Int,
        val failedReads: Int,
        val message: String,
    )

    data class UndoResult(
        val restoredBytes: Int,
        val failedWrites: Int,
        val message: String,
    )

    private val journal = mutableListOf<List<Change>>()

    @Synchronized
    fun corruptNow(view: GLRetroView, bytesPerClick: Int, maxVariation: Int): CorruptionResult {
        val size = view.getMemorySize(MEMORY_ID)
        if (size <= SAFE_OFFSET_START) {
            return CorruptionResult(0, 0, 0, "RAM pequena demais para a faixa segura")
        }

        val clickChanges = mutableListOf<Change>()
        var failedWrites = 0
        var failedReads = 0
        var changed = 0

        // Select distinct random addresses so one click doesn't hit the same byte twice.
        val selectedOffsets = mutableSetOf<Int>()
        val attemptsLimit = bytesPerClick * 10
        var attempts = 0
        while (selectedOffsets.size < bytesPerClick && attempts < attemptsLimit) {
            selectedOffsets += Random.nextInt(SAFE_OFFSET_START, size)
            attempts++
        }

        for (offset in selectedOffsets) {
            val original = view.readMemory(MEMORY_ID, offset, 1)?.firstOrNull()
            if (original == null) {
                failedReads++
                continue
            }

            val delta = Random.nextInt(-maxVariation, maxVariation + 1)
            val oldUnsigned = original.toInt() and 0xFF
            val newUnsigned = (oldUnsigned + delta).coerceIn(0, 255)
            val newValue = newUnsigned.toByte()

            // No-op results aren't counted as altered and aren't journaled.
            if (newUnsigned == oldUnsigned) continue

            if (view.writeMemory(MEMORY_ID, offset, byteArrayOf(newValue))) {
                clickChanges += Change(offset, original, newValue)
                changed++
            } else {
                failedWrites++
            }
        }

        if (clickChanges.isNotEmpty()) journal += clickChanges
        val message = when {
            failedWrites > 0 -> "Corrupção concluída com falha(s) de escrita"
            failedReads > 0 -> "Concluída, mas houve falha(s) de leitura"
            changed == 0 -> "Nenhum byte mudou neste clique"
            else -> "Corrupção concluída"
        }
        return CorruptionResult(changed, failedWrites, failedReads, message)
    }

    @Synchronized
    fun undoLast(view: GLRetroView): UndoResult {
        val lastChanges = journal.lastOrNull()
            ?: return UndoResult(0, 0, "Journal vazio: nada para desfazer")

        var restored = 0
        var failedWrites = 0
        for (change in lastChanges.asReversed()) {
            if (view.writeMemory(MEMORY_ID, change.offset, byteArrayOf(change.oldValue))) {
                restored++
            } else {
                failedWrites++
            }
        }

        // Keep the entry if any restore failed, allowing another undo attempt.
        if (failedWrites == 0) journal.removeAt(journal.lastIndex)

        val message = if (failedWrites > 0) {
            "Desfazer parcial: algumas escritas falharam"
        } else {
            "Última corrupção desfeita"
        }
        return UndoResult(restored, failedWrites, message)
    }

    @Synchronized
    fun hasUndo(): Boolean = journal.isNotEmpty()
}
