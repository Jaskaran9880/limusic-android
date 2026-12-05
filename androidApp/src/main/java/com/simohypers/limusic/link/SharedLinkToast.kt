package com.simohypers.limusic.link

import android.content.Context
import android.widget.Toast
import com.simohypers.limusic.viewModel.SharedLinkReporter

/** A plain text toast, as Android doesn't show custom toasts from the background. */
class SharedLinkToast(
    private val context: Context,
) : SharedLinkReporter {
    override fun report(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
