package com.simohypers.limusic.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.connectArtists
import com.simohypers.limusic.domain.utils.toListName
import com.simohypers.limusic.ui.icon.CheckCircle
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PlayArrow
import com.simohypers.limusic.ui.icon.PlayCircle
import com.simohypers.limusic.ui.icon.QueueMusic
import com.simohypers.limusic.ui.theme.AppThemeContent
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.viewModel.PendingSharedLink
import com.simohypers.limusic.viewModel.SharedLinkHandler
import com.simohypers.limusic.viewModel.SongLookup
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.add_to_queue
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.could_not_load_song_info
import limusic.composeapp.generated.resources.play_next
import limusic.composeapp.generated.resources.play_now
import limusic.composeapp.generated.resources.remember_my_choice
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Asks what to do with the pending song link, for both Limusic and links opened over other apps.
 * [id] limits it to one link; [onPlayNow] runs as Play now is picked, [onGone] once that link is
 * answered or replaced.
 */
@Composable
fun SharedLinkPrompt(
    id: Long? = null,
    onPlayNow: () -> Unit = {},
    onGone: () -> Unit = {},
) {
    val sharedLinks = koinInject<SharedLinkHandler>()
    val pending by sharedLinks.pending.collectAsStateWithLifecycle()
    val link = pending?.takeIf { id == null || it.id == id }
    if (link == null) {
        LaunchedEffect(Unit) { onGone() }
        return
    }
    SharedLinkActionDialog(
        pending = link,
        onAction = { action ->
            sharedLinks.answer(action)
            if (action == DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW) onPlayNow()
        },
        onRememberChange = sharedLinks::setRemember,
        onDismiss = { sharedLinks.cancel(link.id) },
    )
}

/** Shown while the song loads; a choice made before then is applied once it does. */
@Composable
private fun SharedLinkActionDialog(
    pending: PendingSharedLink,
    onAction: (action: String) -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AppThemeContent {
            Card(
                modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 360.dp),
                shape = rounded(28.dp),
                colors = CardDefaults.cardColors().copy(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
                    val track = (pending.song as? SongLookup.Found)?.track
                    val failed = pending.song == SongLookup.Failed
                    SongMenuHeader(
                        thumbnail = track?.thumbnails?.lastOrNull()?.url,
                        title = if (failed) stringResource(Res.string.could_not_load_song_info) else track?.title.orEmpty(),
                        subtitle = songMenuSubtitle(track?.artists.toListName().connectArtists(), track?.album?.name),
                        liked = null,
                        loading = pending.song == SongLookup.Loading,
                        failed = failed,
                    )
                    val enabled = !failed
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickTile(
                            QuickAction(LimusicIcons.PlayArrow, stringResource(Res.string.play_now), filled = true, enabled = enabled) {
                                onAction(DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW)
                            },
                            Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickTile(
                                QuickAction(LimusicIcons.PlayCircle, stringResource(Res.string.play_next), enabled = enabled) {
                                    onAction(DataStoreManager.SHARED_LINK_ACTION_PLAY_NEXT)
                                },
                                Modifier.weight(1f),
                                maxLines = 2,
                            )
                            QuickTile(
                                QuickAction(LimusicIcons.QueueMusic, stringResource(Res.string.add_to_queue), enabled = enabled) {
                                    onAction(DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE)
                                },
                                Modifier.weight(1f),
                                maxLines = 2,
                            )
                        }
                    }
                    if (!failed) {
                        ActionButton(
                            icon = LimusicIcons.CheckCircle,
                            text = null,
                            textString = stringResource(Res.string.remember_my_choice),
                            trailing = { Checkbox(checked = pending.remember, onCheckedChange = null) },
                        ) {
                            onRememberChange(!pending.remember)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.cancel))
                        }
                    }
                }
            }
        }
    }
}
