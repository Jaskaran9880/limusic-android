package com.simohypers.limusic.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

val ListenbrainzOrange = Color(0xFFEB743B)

/** ListenBrainz's hexagon, from metabrainz/metabrainz-logos, its two halves in one colour. */
val LimusicIcons.Listenbrainz: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "Listenbrainz",
            defaultWidth = 21.6.dp,
            defaultHeight = 24.dp,
            viewportWidth = 27f,
            viewportHeight = 30f,
        ).addPath(
            pathData = addPathNodes(LISTENBRAINZ_PATH),
            fill = SolidColor(Color.Black),
        ).build()
}

private const val LISTENBRAINZ_PATH =
    "M13,1L1,8V22L13,29Z M14,1L26,8V22L14,29Z"
