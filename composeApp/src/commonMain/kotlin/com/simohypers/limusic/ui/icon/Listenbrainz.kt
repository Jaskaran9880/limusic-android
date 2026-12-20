package com.simohypers.limusic.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

val ListenbrainzOrange = Color(0xFFEB743B)

/** ListenBrainz mark. */
val LimusicIcons.Listenbrainz: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "Listenbrainz",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(LISTENBRAINZ_PATH),
            fill = SolidColor(Color.Black),
        ).build()
}

private const val LISTENBRAINZ_PATH =
    "M12,2A9,9 0 0,0 3,11C3,14.74 5.29,17.94 8.54,19.33V20A2,2 0 0,0 10.54,22H13.46A2,2 0 0,0 15.46,20V19.33C18.71,17.94 21,14.74 21,11A9,9 0 0,0 12,2M12,4A7,7 0 0,1 19,11C19,13.9 17.23,16.39 14.71,17.43C14.26,17.62 13.96,18.06 13.96,18.55V20H10.04V18.55C10.04,18.06 9.74,17.62 9.29,17.43C6.77,16.39 5,13.9 5,11A7,7 0 0,1 12,4Z"
