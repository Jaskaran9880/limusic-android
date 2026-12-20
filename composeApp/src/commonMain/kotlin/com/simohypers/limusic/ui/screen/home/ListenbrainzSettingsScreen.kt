package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.domain.utils.MusicVideoType
import com.simohypers.limusic.lastfm.ScrobbleConfig
import com.simohypers.limusic.lastfm.ScrobbleRule
import com.simohypers.limusic.lastfm.ScrobbleTrack
import com.simohypers.limusic.listenbrainz.ListenbrainzAuth
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.icon.ListenbrainzOrange
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SettingsViewModel
import com.simohypers.limusic.viewModel.SharedViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.listenbrainz_connect
import limusic.composeapp.generated.resources.listenbrainz_connect_hint
import limusic.composeapp.generated.resources.listenbrainz_disconnect
import limusic.composeapp.generated.resources.listenbrainz_now_playing
import limusic.composeapp.generated.resources.listenbrainz_now_playing_hint
import limusic.composeapp.generated.resources.listenbrainz_scrobble
import limusic.composeapp.generated.resources.listenbrainz_scrobble_hint
import limusic.composeapp.generated.resources.listenbrainz_scrobbling_as
import limusic.composeapp.generated.resources.listenbrainz_gets
import limusic.composeapp.generated.resources.listenbrainz_status_disconnected
import limusic.composeapp.generated.resources.listenbrainz_status_paused
import limusic.composeapp.generated.resources.listenbrainz_stat_listens
import limusic.composeapp.generated.resources.listenbrainz_when
import limusic.composeapp.generated.resources.listenbrainz_timing_hint
import limusic.composeapp.generated.resources.listenbrainz_timing_reset
import limusic.composeapp.generated.resources.listenbrainz_what
import limusic.composeapp.generated.resources.listenbrainz_percent
import limusic.composeapp.generated.resources.listenbrainz_minutes
import limusic.composeapp.generated.resources.listenbrainz_no_limit
import limusic.composeapp.generated.resources.listenbrainz_minutes_value
import limusic.composeapp.generated.resources.listenbrainz_split
import limusic.composeapp.generated.resources.listenbrainz_split_hint
import limusic.composeapp.generated.resources.listenbrainz_primary
import limusic.composeapp.generated.resources.listenbrainz_primary_hint
import limusic.composeapp.generated.resources.listenbrainz_strict
import limusic.composeapp.generated.resources.listenbrainz_strict_hint
import limusic.composeapp.generated.resources.listenbrainz_timing_hint
import limusic.composeapp.generated.resources.listenbrainz_what
import limusic.composeapp.generated.resources.listenbrainz_user_token
import limusic.composeapp.generated.resources.listenbrainz_user_token_hint
import limusic.composeapp.generated.resources.log_out_from_listenbrainz
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val SAMPLE = ScrobbleTrack("", "Nova Sky - Higher Ground (Official Video)", listOf("NovaSkyVEVO"), null, isVideo = true)

/**
 * ListenBrainz settings screen for configuring account connection, scrobbling preferences, timing, and rules.
 */
@Composable
fun ListenbrainzSettingsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: SettingsViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val user by viewModel.listenbrainzUser.collectAsStateWithLifecycle()
    val profile by viewModel.listenbrainzProfile.collectAsStateWithLifecycle()
    val cfg by viewModel.listenbrainzConfig.collectAsStateWithLifecycle()
    val nowPlaying by sharedViewModel.nowPlayingState.collectAsStateWithLifecycle()
    val timeline by sharedViewModel.timeline.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val signedIn = user.isNotEmpty()
    fun set(c: ScrobbleConfig) = viewModel.setListenbrainzConfig(c)

    val song = nowPlaying?.songEntity
    val track =
        song?.let {
            ScrobbleTrack(it.videoId, it.title, it.artistName.orEmpty(), it.albumName, MusicVideoType.isVideoSong(it.videoType))
        } ?: SAMPLE

    var showTokenDialog by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    var tokenError by remember { mutableStateOf<String?>(null) }
    var isConnecting by remember { mutableStateOf(false) }

    var presetSheet by remember { mutableStateOf(false) }
    var ruleSheet by remember { mutableStateOf<Int?>(null) }
    val disconnectLabel = stringResource(Res.string.log_out_from_listenbrainz)

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
            .verticalScroll(rememberScrollState()),
    ) {
        SettingTopBar(title = "ListenBrainz", onBack = { navController.navigateUp() }, windowInsets = WindowInsets(0))
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (!signedIn) {
                SettingGroup(title = null) {
                    SettingItem(
                        title = stringResource(Res.string.listenbrainz_connect),
                        subtitle = stringResource(Res.string.listenbrainz_connect_hint),
                        smallSubtitle = true,
                        onClick = { showTokenDialog = true },
                    )
                }
            } else {
                SettingGroup(title = null) {
                    SettingItem(
                        title = stringResource(Res.string.listenbrainz_scrobbling_as, user),
                        subtitle = profile?.let { "${it.listenCount} ${stringResource(Res.string.listenbrainz_stat_listens)}" } ?: "Connected",
                        smallSubtitle = true,
                    )
                    SettingItem(
                        title = stringResource(Res.string.log_out_from_listenbrainz),
                        subtitle = stringResource(Res.string.listenbrainz_disconnect),
                        smallSubtitle = true,
                        onClick = { viewModel.confirmLogOut(confirmLabel = disconnectLabel) { viewModel.logOutListenbrainz() } },
                    )
                }
            }

            NowScrobbling(
                track = track,
                thumbnail = song?.thumbnails,
                live = song != null,
                cfg = cfg,
                signedIn = signedIn,
                positionMs = if (song != null) timeline.current else 0,
                durationMs = if (song != null) timeline.total else 0,
                getsStringRes = Res.string.listenbrainz_gets,
                disconnectedStringRes = Res.string.listenbrainz_status_disconnected,
                pausedStringRes = Res.string.listenbrainz_status_paused,
                accentColor = ListenbrainzOrange,
            )

            if (signedIn) {
                SettingGroup(title = null) {
                    SettingItem(
                        title = stringResource(Res.string.listenbrainz_scrobble),
                        subtitle = stringResource(Res.string.listenbrainz_scrobble_hint),
                        smallSubtitle = true,
                        switch = cfg.enabled to { on: Boolean -> set(cfg.copy(enabled = on)) },
                    )
                    SettingItem(
                        title = stringResource(Res.string.listenbrainz_now_playing),
                        subtitle = stringResource(Res.string.listenbrainz_now_playing_hint),
                        smallSubtitle = true,
                        switch = cfg.nowPlaying to { on: Boolean -> set(cfg.copy(nowPlaying = on)) },
                    )
                }
            }

            val default = ScrobbleConfig()
            SettingGroup(
                title = stringResource(Res.string.listenbrainz_when),
                footer = {
                    Column {
                        Text(stringResource(Res.string.listenbrainz_timing_hint), style = typo().bodySmall)
                        if (cfg.percent != default.percent || cfg.minutes != default.minutes) {
                            TextButton(onClick = { set(cfg.copy(percent = default.percent, minutes = default.minutes)) }) {
                                Text(stringResource(Res.string.listenbrainz_timing_reset))
                            }
                        }
                    }
                },
            ) {
                SliderRow(
                    title = stringResource(Res.string.listenbrainz_percent),
                    value = cfg.percent,
                    range = 1..100,
                    label = { "$it%" },
                ) { set(cfg.copy(percent = it)) }
                SliderRow(
                    title = stringResource(Res.string.listenbrainz_minutes),
                    value = cfg.minutes,
                    range = 0..10,
                    label = { if (it == 0) stringResource(Res.string.listenbrainz_no_limit) else stringResource(Res.string.listenbrainz_minutes_value, it) },
                ) { set(cfg.copy(minutes = it)) }
            }

            SettingGroup(title = stringResource(Res.string.listenbrainz_what)) {
                SettingItem(
                    title = stringResource(Res.string.listenbrainz_split),
                    subtitle = stringResource(Res.string.listenbrainz_split_hint),
                    smallSubtitle = true,
                    switch = cfg.splitVideoTitles to { on: Boolean -> set(cfg.copy(splitVideoTitles = on)) },
                )
                SettingItem(
                    title = stringResource(Res.string.listenbrainz_primary),
                    subtitle = stringResource(Res.string.listenbrainz_primary_hint),
                    smallSubtitle = true,
                    switch = cfg.primaryArtist to { on: Boolean -> set(cfg.copy(primaryArtist = on)) },
                )
                if (cfg.primaryArtist) {
                    SettingItem(
                        title = stringResource(Res.string.listenbrainz_strict),
                        subtitle = stringResource(Res.string.listenbrainz_strict_hint),
                        smallSubtitle = true,
                        switch = cfg.primaryStrict to { on: Boolean -> set(cfg.copy(primaryStrict = on)) },
                    )
                }
            }

            Rules(cfg = cfg, track = track, onAdd = { presetSheet = true }, onEdit = { ruleSheet = it }, onChange = ::set)
            Spacer(Modifier.height(innerPadding.calculateBottomPadding() + 24.dp))
        }
    }

    if (presetSheet) {
        PresetSheet(
            cfg = cfg,
            onPick = { rule ->
                presetSheet = false
                set(cfg.copy(rules = cfg.rules + rule))
            },
            onBlank = {
                presetSheet = false
                ruleSheet = NEW_RULE
            },
            onDismiss = { presetSheet = false },
        )
    }

    ruleSheet?.let { i ->
        RuleSheet(
            rule = cfg.rules.getOrNull(i) ?: ScrobbleRule(),
            isNew = i == NEW_RULE,
            track = track,
            onSave = { rule ->
                ruleSheet = null
                set(cfg.copy(rules = if (i == NEW_RULE) cfg.rules + rule else cfg.rules.toMutableList().also { it[i] = rule }))
            },
            onRemove = {
                ruleSheet = null
                set(cfg.copy(rules = cfg.rules.toMutableList().also { it.removeAt(i) }))
            },
            onDismiss = { ruleSheet = null },
        )
    }

    if (showTokenDialog) {
        SettingSheet(
            title = stringResource(Res.string.listenbrainz_connect),
            onDismiss = { showTokenDialog = false },
        ) { _ ->
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(Res.string.listenbrainz_connect_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )

                Text(
                    text = "listenbrainz.org/profile/",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
                    modifier = Modifier.clickable { uriHandler.openUri("https://listenbrainz.org/profile/") },
                )

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it; tokenError = null },
                    label = { Text(stringResource(Res.string.listenbrainz_user_token)) },
                    placeholder = { Text(stringResource(Res.string.listenbrainz_user_token_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    isError = tokenError != null,
                    singleLine = true,
                )

                tokenError?.let { err ->
                    Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text(stringResource(Res.string.cancel))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = tokenInput.isNotBlank() && !isConnecting,
                        onClick = {
                            isConnecting = true
                            viewModel.connectListenbrainz(tokenInput) { auth ->
                                isConnecting = false
                                when (auth) {
                                    is ListenbrainzAuth.Valid -> {
                                        showTokenDialog = false
                                        tokenInput = ""
                                    }
                                    is ListenbrainzAuth.Invalid -> {
                                        tokenError = auth.message
                                    }
                                    else -> {}
                                }
                            }
                        },
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(stringResource(Res.string.listenbrainz_connect))
                        }
                    }
                }
            }
        }
    }
    SettingAlertDialog(viewModel)
}
