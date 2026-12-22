package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.listenbrainz.ListenbrainzAuth
import com.simohypers.limusic.listenbrainz.ListenbrainzProblem
import com.simohypers.limusic.listenbrainz.listenbrainzProfileUrl
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SettingsViewModel
import com.simohypers.limusic.viewModel.SharedViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.listenbrainz_connect
import limusic.composeapp.generated.resources.listenbrainz_connect_hint
import limusic.composeapp.generated.resources.listenbrainz_listens
import limusic.composeapp.generated.resources.listenbrainz_open_settings
import limusic.composeapp.generated.resources.listenbrainz_problem_email
import limusic.composeapp.generated.resources.listenbrainz_problem_rejected
import limusic.composeapp.generated.resources.listenbrainz_scrobbling_as
import limusic.composeapp.generated.resources.listenbrainz_token_invalid
import limusic.composeapp.generated.resources.listenbrainz_unreachable
import limusic.composeapp.generated.resources.listenbrainz_user_token
import limusic.composeapp.generated.resources.log_out_from_listenbrainz
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

internal val ListenbrainzProblem.text: StringResource
    get() =
        when (this) {
            ListenbrainzProblem.EMAIL -> Res.string.listenbrainz_problem_email
            ListenbrainzProblem.REJECTED -> Res.string.listenbrainz_problem_rejected
        }

/** The ListenBrainz account on top of the page Last.fm has: a pasted user token instead of a browser sign-in. */
@Composable
fun ListenbrainzSettingsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: SettingsViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val user by viewModel.listenbrainzUser.collectAsStateWithLifecycle()
    val listens by viewModel.listenbrainzListens.collectAsStateWithLifecycle()
    val problem by viewModel.listenbrainzProblem.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val disconnectLabel = stringResource(Res.string.log_out_from_listenbrainz)
    ScrobblePage(ScrobbleService.LISTENBRAINZ, innerPadding, navController, viewModel, sharedViewModel) {
        if (user.isNotEmpty()) {
            SettingGroup(title = null) {
                SettingItem(
                    title = stringResource(Res.string.listenbrainz_scrobbling_as, user),
                    subtitle = listens?.let { stringResource(Res.string.listenbrainz_listens, grouped(it)) }.orEmpty(),
                    smallSubtitle = true,
                    leading = { ServiceBadge(ScrobbleService.LISTENBRAINZ) },
                    otherView =
                        problem?.let {
                            { Text(stringResource(it.text), style = typo().bodySmall, color = MaterialTheme.colorScheme.error) }
                        },
                    navigates = true,
                    onClick = {
                        // Where a MetaBrainz account verifies its email.
                        uriHandler.openUri(if (problem == ListenbrainzProblem.EMAIL) "https://metabrainz.org/profile" else listenbrainzProfileUrl(user))
                    },
                )
                SettingItem(
                    title = disconnectLabel,
                    subtitle = "",
                    onClick = { viewModel.confirmLogOut(confirmLabel = disconnectLabel) { viewModel.logOutListenbrainz() } },
                )
            }
        } else {
            ConnectWithToken(
                onOpenSettings = { uriHandler.openUri("https://listenbrainz.org/settings/") },
                onConnect = viewModel::connectListenbrainz,
            )
        }
    }
}

@Composable
private fun ConnectWithToken(
    onOpenSettings: () -> Unit,
    onConnect: (token: String, onResult: (ListenbrainzAuth) -> Unit) -> Unit,
) {
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<StringResource?>(null) }
    var connecting by remember { mutableStateOf(false) }
    val ready = token.isNotBlank() && !connecting

    fun connect() {
        if (!ready) return
        connecting = true
        error = null
        onConnect(token.trim()) { auth ->
            connecting = false
            error =
                when (auth) {
                    is ListenbrainzAuth.Valid -> null
                    ListenbrainzAuth.Invalid -> Res.string.listenbrainz_token_invalid
                    ListenbrainzAuth.Unreachable -> Res.string.listenbrainz_unreachable
                }
        }
    }
    SettingGroup(title = null) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ServiceBadge(ScrobbleService.LISTENBRAINZ, 56)
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.listenbrainz_connect_hint),
                style = typo().bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenSettings) { Text(stringResource(Res.string.listenbrainz_open_settings)) }
            OutlinedTextField(
                value = token,
                onValueChange = {
                    token = it
                    error = null
                },
                label = { Text(stringResource(Res.string.listenbrainz_user_token)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(stringResource(it)) } },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { connect() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = ::connect, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.listenbrainz_connect))
            }
        }
    }
}
