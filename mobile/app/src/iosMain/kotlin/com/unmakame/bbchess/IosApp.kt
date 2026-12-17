package com.unmakame.bbchess

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults

fun MainViewController() = ComposeUIViewController {
    val settings = NSUserDefaults.standardUserDefaults
    var server by remember {
        mutableStateOf(
            settings.stringForKey("bbchess.server")?.let(::serverOrigin)
                ?: (NSBundle.mainBundle.objectForInfoDictionaryKey("BBChessServerURL") as? String)?.let(::serverOrigin)
                ?: ""
        )
    }
    MaterialTheme {
        key(server) {
            ClubScreen(server) {
                settings.setObject(it, forKey = "bbchess.server")
                server = it
            }
        }
    }
}
