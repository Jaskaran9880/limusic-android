package com.simohypers.limusic.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.manager.DataStoreManager.Values.TRUE
import com.simohypers.limusic.viewModel.ARTWORK_COLOR
import kotlinx.coroutines.flow.first

/** The theme settings, for windows shown outside App such as LinkActivity's dialog. */
class StoredTheme(
    val mode: String,
    val appearance: Appearance,
    val artworkColor: Color?,
)

suspend fun DataStoreManager.storedTheme(): StoredTheme =
    StoredTheme(
        mode = themeMode.first(),
        appearance = Appearance.parse(getString(Appearance.KEY).first(), themeColorSource.first(), customThemeColor.first()),
        artworkColor =
            getString(ARTWORK_COLOR)
                .first()
                ?.takeIf { artworkColors.first() == TRUE }
                ?.let(::parseThemeColorHex),
    )

@Composable
fun StoredAppTheme(
    theme: StoredTheme,
    content: @Composable () -> Unit,
) {
    AppTheme(themeMode = theme.mode, appearance = theme.appearance, artworkColor = theme.artworkColor, content = content)
}
