package com.simohypers.limusic.ui.theme

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

// android.content.res.Configuration's UI_MODE_TYPE_MASK and UI_MODE_TYPE_TELEVISION; compose's own
// Configuration has no companion to read them from.
private const val UI_MODE_TYPE_MASK = 0x0f
private const val UI_MODE_TYPE_TELEVISION = 0x04

/**
 * A TV is read from across the room and driven by a remote: the type scale grows and every focused
 * item draws its own ring, because the remote has no cursor to point with.
 *
 * The launcher reports UI_MODE_TYPE_TELEVISION; phones, desktops and Android Auto never do.
 */
@Composable
fun isTv(): Boolean =
    LocalConfiguration.current.uiMode and UI_MODE_TYPE_MASK == UI_MODE_TYPE_TELEVISION

/** How much [typo] grows every font size on a TV. */
const val TV_TEXT_SCALE = 1.35f

/** Provided by [AppTheme], read by [typo]. 1f everywhere but a TV. */
val LocalTvTextScale = staticCompositionLocalOf { 1f }

/** A ring around the focused item, so a remote's focus is visible. Nothing off a TV. */
@Composable
fun Modifier.tvFocusRing(): Modifier {
    if (!isTv()) return this
    val color = MaterialTheme.colorScheme.primary
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, color) else Modifier
    return ring.onFocusChanged { focused = it.isFocused }
}