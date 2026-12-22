package com.simohypers.limusic.ui.screen.player.content

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simohypers.limusic.expect.ui.isLyricsBlurSupported
import com.simohypers.limusic.ui.component.AiBadge
import com.simohypers.limusic.extension.elapsedLabel
import com.simohypers.limusic.extension.lengthLabel
import com.simohypers.limusic.ui.icon.Close
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.QueueMusic
import com.simohypers.limusic.ui.icon.shuffleIcon
import com.simohypers.limusic.ui.screen.player.content.expressive.WavySeekBar
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.UIEvent
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.close
import limusic.composeapp.generated.resources.now_playing
import limusic.composeapp.generated.resources.playing_from

/**
 * The Theater style, after desktop Limusic's theater mode: a wide stage with the cover and what is
 * playing on the left and the synced lyrics on the right, the transport along the bottom. A narrow
 * screen (a phone held upright) stacks the stage instead — cover and title above, lyrics below —
 * so the layout never breaks.
 *
 * Everything on the stage is reused from the Classic style: its frosted backdrop, its transport
 * pills and seek bar, and the lyrics body of its Lyrics page (source picker, romanization and text
 * size included). What is new here is only the arrangement and the header.
 */
@Composable
fun NowPlayingContentTheater(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
) {
    ClassicTheme(state) { TheaterLayout(state, actions) }
}

/**
 * Below this width the stage stacks; at or above it, the two columns. Desktop opens its lyrics
 * column at 64rem, but a phone on its side is only ~800dp wide, so the Android cut is lower.
 */
private const val THEATER_WIDE_DP = 600

@Composable
private fun TheaterLayout(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
) {
    val sharedViewModel = koinInject<SharedViewModel>()
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(background)) {
        // Classic's own backdrop: the cover's colours, blurred. A cover-coloured gradient stands
        // in below Android 12, where the blur draws nothing.
        if (isLyricsBlurSupported()) {
            PagerFrostedCover(state, wash = background)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to state.startColor.value.copy(alpha = 0.55f), 0.75f to background)))
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            TheaterHeader(state, actions)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth >= THEATER_WIDE_DP.dp) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            TheaterArtworkColumn(state, actions, coverSide(maxWidth, maxHeight))
                        }
                        ClassicLyricsBody(
                            sharedViewModel = sharedViewModel,
                            onOpenLyricsSettings = actions.onOpenLyricsSettings,
                            modifier = Modifier.weight(1.2f).fillMaxHeight(),
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().fillMaxHeight(0.55f),
                            contentAlignment = Alignment.Center,
                        ) {
                            TheaterArtworkColumn(state, actions, coverSide(maxWidth, maxHeight))
                        }
                        ClassicLyricsBody(
                            sharedViewModel = sharedViewModel,
                            onOpenLyricsSettings = actions.onOpenLyricsSettings,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
            TheaterDock(state, actions)
        }
    }
}

/** The largest square the stage leaves for the cover: the box's smaller side, minus the title's place and a margin. */
private fun coverSide(maxWidth: Dp, maxHeight: Dp): Dp =
    (minOf(maxWidth, maxHeight) - 120.dp).coerceAtLeast(0.dp)

/** The cover and, under it, the title and artist — desktop's "what's playing" group. */
@Composable
private fun TheaterArtworkColumn(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
    side: Dp,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CoverThumb(state, actions, size = side, shape = rounded(16.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            text = state.screenData.nowPlayingTitle,
            style = typo().titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.basicMarquee().clickable(onClick = actions.onNavigateToAlbum),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.isAi) AiBadge(Modifier.padding(end = 4.dp), color = typo().bodyLarge.color)
            Text(
                text = state.screenData.artistName,
                style = typo().bodyLarge,
                maxLines = 1,
                modifier = Modifier.basicMarquee().clickable(onClick = actions.onNavigateToArtist),
            )
        }
    }
}

/** "PLAYING FROM <queue>" top-left and the way out top-right, as on desktop's stage. */
@Composable
private fun TheaterHeader(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
) {
    val playlistName = state.screenData.playlistName
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = (if (playlistName.isNotBlank()) stringResource(Res.string.playing_from) else stringResource(Res.string.now_playing)).uppercase(),
                style = typo().labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (playlistName.isNotBlank()) {
                Text(
                    text = playlistName,
                    style = typo().bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = actions.onDismiss) {
            Icon(LimusicIcons.Close, contentDescription = stringResource(Res.string.close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The dock along the bottom: the seek bar, the times, then shuffle, the transport and the queue.
 * Desktop's dock carries a volume slider too; Android's volume is the hardware keys', so nothing
 * stands in for it here.
 */
@Composable
private fun TheaterDock(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
) {
    val control = state.controllerState
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        WavySeekBar(
            progressFraction = state.sliderValue / 100f,
            isPlaying = control.isPlaying,
            activeColor = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.secondaryContainer,
            thumbColor = MaterialTheme.colorScheme.primary,
            onSliderChange = actions.onSliderChange,
            onSliderChangeFinished = actions.onSliderChangeFinished,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(state.timelineState.elapsedLabel(state.sliderValue / 100f), style = typo().bodySmall, modifier = Modifier.weight(1f))
            Text(state.timelineState.lengthLabel(), style = typo().bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { actions.onUIEvent(UIEvent.Shuffle) }) {
                Icon(
                    control.shuffleIcon,
                    contentDescription = null,
                    tint = if (control.isShuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            Box(Modifier.weight(1f)) { ClassicTransportRow(state, actions) }
            IconButton(onClick = actions.onShowQueue) {
                Icon(LimusicIcons.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}