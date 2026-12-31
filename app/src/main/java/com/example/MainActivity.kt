package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sharedrop.ShareDropApp
import com.example.sharedrop.domain.ThemeMode
import com.example.sharedrop.ui.ShareDropRoot
import com.example.sharedrop.ui.viewmodel.ShareDropViewModel
import com.example.ui.theme.ShareDropTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: ShareDropViewModel by viewModels {
        ShareDropViewModel.factory((application as ShareDropApp).container)
    }

    private val incomingShareSignal = MutableStateFlow(0)
    private val incomingTextSignal = MutableStateFlow(0)
    private val quickActionSignal = MutableStateFlow<Pair<Int, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        handleLaunchIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val shareSignal by incomingShareSignal.collectAsStateWithLifecycle()
            val textSignal by incomingTextSignal.collectAsStateWithLifecycle()
            val quickAction by quickActionSignal.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }
            DisposableEffect(useDark) {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                onDispose {}
            }
            ShareDropTheme(themeMode = settings.themeMode) {
                ShareDropRoot(
                    viewModel = viewModel,
                    incomingShareSignal = shareSignal,
                    incomingTextSignal = textSignal,
                    quickActionSignal = quickAction
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val quickAction = intent.getStringExtra(EXTRA_QUICK_ACTION)
        if (!quickAction.isNullOrBlank()) {
            val nextSeq = (quickActionSignal.value?.first ?: 0) + 1
            quickActionSignal.value = nextSeq to quickAction
            intent.removeExtra(EXTRA_QUICK_ACTION)
            return
        }
        when (handleIncomingShareIntent(intent)) {
            ShareIntentKind.FILES -> incomingShareSignal.value += 1
            ShareIntentKind.TEXT -> incomingTextSignal.value += 1
            ShareIntentKind.NONE -> Unit
        }
    }

    private enum class ShareIntentKind { NONE, FILES, TEXT }

    private fun handleIncomingShareIntent(intent: Intent?): ShareIntentKind {
        if (intent == null) return ShareIntentKind.NONE
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    uris.add(uri)
                } else {
                    val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
                    if (!sharedText.isNullOrEmpty()) {
                        viewModel.setPendingTextToShare(sharedText)
                        return ShareIntentKind.TEXT
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris.addAll(list)
            }
        }
        return if (uris.isNotEmpty()) {
            viewModel.addPickedUris(uris)
            ShareIntentKind.FILES
        } else {
            ShareIntentKind.NONE
        }
    }

    companion object {
        const val EXTRA_QUICK_ACTION = "com.example.sharedrop.EXTRA_QUICK_ACTION"
        const val QUICK_ACTION_HOME = "home"
        const val QUICK_ACTION_SEND = "send"
        const val QUICK_ACTION_RECEIVE = "receive"
        const val QUICK_ACTION_WEB_SHARE = "web_share"
    }
}
