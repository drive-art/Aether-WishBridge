package com.aether.app.ui.common

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
fun HintText(text: String, autoHideSeconds: Int, key: Any) {
    if (autoHideSeconds == 0) return
    var visible by remember(key, autoHideSeconds) { mutableStateOf(true) }
    LaunchedEffect(key, autoHideSeconds) {
        visible = true
        delay(autoHideSeconds * 1000L)
        visible = false
    }
    if (visible) {
        Text(text)
    }
}
