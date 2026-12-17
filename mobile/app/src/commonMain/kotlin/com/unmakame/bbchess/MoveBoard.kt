package com.unmakame.bbchess

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp

@Composable
internal fun MoveBoard(fen: String, legal: List<String>, enabled: Boolean, play: (String) -> Unit) {
    var from by remember(fen) { mutableStateOf("") }
    var promotion by remember(fen) { mutableStateOf(emptyList<String>()) }
    val pieces = fen.flatMap { c -> when {
        c == '/' -> emptyList()
        c.isDigit() -> List(c.digitToInt()) { ' ' }
        else -> listOf(c)
    } }
    val symbols = "KQRBNPkqrbnp".zip("♔♕♖♗♘♙♚♛♜♝♞♟").toMap()
    Column {
        repeat(8) { r -> Row { repeat(8) { f ->
            val square = "abcdefgh"[f].toString() + (8-r)
            val destinations = legal.filter { it.startsWith(from + square) && from.isNotEmpty() }
            val color = when {
                square == from -> Color(0xffc7ae58)
                destinations.isNotEmpty() -> Color(0xffa4bd76)
                (r + f) % 2 == 0 -> Color(0xffeeeed2)
                else -> Color(0xff769656)
            }
            Box(Modifier.weight(1f).aspectRatio(1f).background(color).semantics { contentDescription = square }
                .clickable(enabled = enabled) {
                    when {
                        destinations.size == 1 -> { from = ""; play(destinations.first()) }
                        destinations.size > 1 -> promotion = destinations
                        else -> from = if (legal.any { it.startsWith(square) }) square else ""
                    }
                }, contentAlignment = Alignment.Center) {
                Text(symbols[pieces.getOrNull(r*8+f)]?.toString().orEmpty(), fontSize = 25.sp, color = Color.Black)
            }
        } } }
        if (promotion.isNotEmpty()) Row {
            promotion.forEach { move -> TextButton(onClick = { promotion = emptyList(); from = ""; play(move) }) {
                Text(symbols[move.last().uppercaseChar()].toString())
            } }
        }
    }
}
