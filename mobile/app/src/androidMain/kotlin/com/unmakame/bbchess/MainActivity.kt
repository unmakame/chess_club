package com.unmakame.bbchess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("bbchess", MODE_PRIVATE)
        setContent {
            var server by remember { mutableStateOf(prefs.getString("server", "").orEmpty()) }
            MaterialTheme {
                key(server) {
                    ClubScreen(server) { server = it; prefs.edit().putString("server", it).apply() }
                }
            }
        }
    }
}
