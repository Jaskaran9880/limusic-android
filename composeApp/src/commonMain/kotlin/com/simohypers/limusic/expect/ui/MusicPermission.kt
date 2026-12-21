@file:Suppress("ktlint:standard:filename")

package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable

interface MusicPermission {
    /** Whether the app may read the phone's music files now. */
    val granted: Boolean

    /** Asks. Once Android has stopped asking, opens the app's settings, the one way left to allow it. */
    fun request()
}

/** The page asking reads [MusicPermission.granted] again when it resumes, which the answer makes it do. */
@Composable
expect fun rememberMusicPermission(): MusicPermission
