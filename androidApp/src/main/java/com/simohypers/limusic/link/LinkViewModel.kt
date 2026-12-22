package com.simohypers.limusic.link

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.ui.theme.StoredTheme
import com.simohypers.limusic.ui.theme.storedTheme
import com.simohypers.limusic.viewModel.SharedLinkHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** One link opened through [LinkActivity]. */
class LinkViewModel :
    ViewModel(),
    KoinComponent {
    private val sharedLinks: SharedLinkHandler by inject()
    private val dataStoreManager: DataStoreManager by inject()
    private var job: Job? = null
    private val _step = MutableStateFlow<Step?>(null)

    val step: StateFlow<Step?> = _step.asStateFlow()

    val started: Boolean get() = job != null

    fun start(videoId: String) {
        if (job != null) return
        job =
            viewModelScope.launch {
                _step.value =
                    when (val action = sharedLinks.action()) {
                        DataStoreManager.SHARED_LINK_ACTION_PLAY_NEXT, DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> {
                            sharedLinks.queue(videoId, action)
                            Step.Done
                        }

                        DataStoreManager.SHARED_LINK_ACTION_ASK -> {
                            val theme = dataStoreManager.storedTheme()
                            // Nothing may suspend after ask(), or onCleared could miss the link.
                            Step.Ask(sharedLinks.ask(videoId), theme)
                        }

                        else -> {
                            Step.OpenInApp
                        }
                    }
            }
    }

    override fun onCleared() {
        // With Limusic on screen, its own dialog takes the link over.
        if (!AppVisible.state.value) (step.value as? Step.Ask)?.let { sharedLinks.cancel(it.id) }
    }

    sealed interface Step {
        class Ask(
            val id: Long,
            val theme: StoredTheme,
        ) : Step

        data object OpenInApp : Step

        data object Done : Step
    }
}
