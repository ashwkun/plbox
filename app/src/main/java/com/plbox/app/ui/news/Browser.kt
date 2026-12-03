package com.plbox.app.ui.news

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Opens web pages in a Custom Tab without the androidx.browser dependency (design.md 3.9: a Partial Custom Tab,
 * 90 % height, ink toolbar, share on), using the documented intent extras. A browser without Custom Tabs gets a
 * plain VIEW intent. Launching for a result is what lets Chrome show the partial (resizable) height without a
 * service connection.
 */
object Browser {
    private const val EXTRA_SESSION = "android.support.customtabs.extra.SESSION"
    private const val EXTRA_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
    private const val EXTRA_COLOR_SCHEME = "androidx.browser.customtabs.extra.COLOR_SCHEME"
    private const val EXTRA_SHARE_STATE = "androidx.browser.customtabs.extra.SHARE_STATE"
    private const val EXTRA_TITLE_VISIBILITY = "android.support.customtabs.extra.TITLE_VISIBILITY"
    private const val EXTRA_INITIAL_HEIGHT = "androidx.browser.customtabs.extra.INITIAL_ACTIVITY_HEIGHT_PX"
    private const val EXTRA_RESIZE = "androidx.browser.customtabs.extra.ACTIVITY_HEIGHT_RESIZE_BEHAVIOR"
    private const val SHARE_ON = 1
    private const val SHOW_TITLE = 1
    private const val RESIZE_ADJUSTABLE = 1
    private const val REQUEST = 0x5ab

    fun open(context: Context, url: String, toolbar: Color, dark: Boolean) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            putExtras(Bundle().apply { putBinder(EXTRA_SESSION, null) })
            putExtra(EXTRA_TOOLBAR_COLOR, toolbar.toArgb())
            putExtra(EXTRA_COLOR_SCHEME, if (dark) 2 else 1)
            putExtra(EXTRA_SHARE_STATE, SHARE_ON)
            putExtra(EXTRA_TITLE_VISIBILITY, SHOW_TITLE)
            putExtra(EXTRA_INITIAL_HEIGHT, (context.resources.displayMetrics.heightPixels * 0.9f).toInt())
            putExtra(EXTRA_RESIZE, RESIZE_ADJUSTABLE)
        }
        val activity = context.activity()
        try {
            if (activity != null) {
                @Suppress("DEPRECATION")
                activity.startActivityForResult(intent, REQUEST)
            } else {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (_: ActivityNotFoundException) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** The system share sheet with the title and, when there is one, the link. */
    fun share(context: Context, title: String, url: String?) {
        val text = listOfNotNull(title, url).joinToString("\n")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }
}
