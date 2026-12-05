package com.simohypers.limusic.link

import com.simohypers.limusic.viewModel.SharedLinkReporter
import org.koin.dsl.module

val linkModule =
    module {
        single<SharedLinkReporter> { SharedLinkToast(get()) }
    }
