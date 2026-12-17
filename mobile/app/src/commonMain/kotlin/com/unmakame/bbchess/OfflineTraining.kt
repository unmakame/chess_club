package com.unmakame.bbchess

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Puzzle(val title: String, val fen: String, val line: List<String>, val hint: String)

private val puzzles = listOf(
    Puzzle("Мат по последней горизонтали", "6k1/5ppp/8/8/8/8/8/K3R3", listOf("e1e8"),
        "Три пешки закрывают чёрному королю выход. Используйте ладью."),
    Puzzle("Вилка конём", "3r3k/8/8/4N3/8/8/8/4K3", listOf("e5f7", "h8g8", "f7d8"),
        "Найдите шах, после которого конь сможет взять ладью."),
    Puzzle("Связка слоном", "4k3/8/2n5/8/8/8/4B3/4K3", listOf("e2b5"),
        "Поместите слона на диагональ короля так, чтобы между ними оказался конь."),
)
private const val files = "abcdefgh"
private const val pieces = "KQRBNPkqrbnp"
private const val symbols = "♔♕♖♗♘♙♚♛♜♝♞♟"
private val pieceNames = listOf("король", "ферзь", "ладья", "слон", "конь", "пешка")

private fun position(fen: String): String = buildString {
    for (char in fen) {
        when {
            char == '/' -> Unit
            char.isDigit() -> repeat(char.digitToInt()) { append('.') }
            else -> append(char)
        }
    }
}

private fun indexOfSquare(move: String, offset: Int) = (8 - move[offset + 1].digitToInt()) * 8 +
    files.indexOf(move[offset])

private fun move(position: String, notation: String): String {
    val from = indexOfSquare(notation, 0)
    val to = indexOfSquare(notation, 2)
    return position.toCharArray().apply {
        this[to] = this[from]
        this[from] = '.'
    }.concatToString()
}

@Composable
internal fun OfflineTraining(modifier: Modifier = Modifier) {
    var number by remember { mutableStateOf(0) }
    val puzzle = puzzles[number]
    var board by remember(number) { mutableStateOf(position(puzzle.fen)) }
    var selected by remember(number) { mutableStateOf<Int?>(null) }
    var ply by remember(number) { mutableStateOf(0) }
    var feedback by remember(number) { mutableStateOf("Ход белых") }
    var showHint by remember(number) { mutableStateOf(false) }
    val solved = ply == puzzle.line.size

    fun pick(square: Int) {
        if (solved) return
        if (board[square] in "KQRBNP") {
            selected = if (selected == square) null else square
            return
        }
        val from = selected ?: return
        val answer = puzzle.line[ply]
        if (from != indexOfSquare(answer, 0) || square != indexOfSquare(answer, 2)) {
            feedback = "Попробуйте другой ход."
            return
        }
        board = move(board, answer)
        ply++
        if (ply < puzzle.line.size) {
            board = move(board, puzzle.line[ply])
            ply++
        }
        selected = null
        feedback = if (ply == puzzle.line.size) "Задача решена!" else "Верно. Найдите следующий ход."
    }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Офлайн-задачи", style = MaterialTheme.typography.headlineSmall)
        Text("${number + 1} из ${puzzles.size} · ${puzzle.title}")
        Column(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
            for (row in 0..7) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0..7) {
                        val square = row * 8 + col
                        val piece = pieces.indexOf(board[square])
                        val coordinate = "${files[col]}${8 - row}"
                        val color = if (piece < 6) "белые" else "чёрные"
                        val label = if (piece < 0) coordinate else "$coordinate, ${pieceNames[piece % 6]}, $color"
                        val light = (row + col) % 2 == 0
                        val edge = if (selected == square) Color(0xFFDD8F2F) else Color.Transparent
                        Box(
                            Modifier.weight(1f).aspectRatio(1f)
                                .background(if (light) Color(0xFFF0E9CE) else Color(0xFF779258))
                                .border(2.dp, edge)
                                .semantics { contentDescription = label }
                                .clickable(enabled = !solved, role = Role.Button) { pick(square) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (piece >= 0) Text(symbols[piece].toString(), color = Color(0xFF211B19), fontSize = 24.sp)
                        }
                    }
                }
            }
        }
        Text(feedback)
        if (showHint) Text(puzzle.hint)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!solved && !showHint) TextButton(onClick = { showHint = true }) { Text("Подсказка") }
            Button(onClick = { number = (number + 1) % puzzles.size }) { Text("Следующая задача") }
        }
    }
}
