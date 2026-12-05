package com.simohypers.limusic.di

import com.simohypers.limusic.viewModel.SharedLinkHandler
import org.koin.dsl.module

/** Loaded once per process, unlike [viewModelModule], which MainActivity reloads on recreation. */
val sharedLinkModule =
    module {
        single { SharedLinkHandler(get(), get(), get(), get(), getOrNull()) }
    }
