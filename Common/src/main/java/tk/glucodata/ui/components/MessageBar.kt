package tk.glucodata.ui.components

import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import tk.glucodata.R
import tk.glucodata.messages.UserMessage
import tk.glucodata.messages.UserMessages

/**
 * The place for the app's messages (`Applic.showMessage`) in a window. It takes up room in the
 * layout instead of floating above it, so a message never covers a button: put it between the
 * scrolling content and whatever sits below. Every window of its own (activity, full-screen dialog,
 * sheet) needs one; of several, the one in front shows the message. [shownInsets] are kept free only
 * while there is a message, for content that otherwise runs under the system bars.
 */
@Composable
fun MessageBar(modifier: Modifier = Modifier, shownInsets: WindowInsets = WindowInsets(0, 0, 0, 0)) {
    val place = remember { UserMessages.register() }
    DisposableEffect(place) { onDispose { UserMessages.unregister(place) } }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(place, windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { UserMessages.setFocused(place, it) }
    }

    val current by UserMessages.current.collectAsState()
    val front by UserMessages.front.collectAsState()
    val here = front?.place === place

    // Only starts in front of the user, but then stays while a dialog briefly takes the focus.
    var started by remember { mutableStateOf<UserMessage?>(null) }
    val message = current?.takeIf { here && (front?.focused == true || started === it) }
    SideEffect { started = message }

    val context = LocalContext.current
    LaunchedEffect(message) {
        if (message != null) {
            val accessibility = ContextCompat.getSystemService(context, AccessibilityManager::class.java)
            UserMessages.countDown(message, place) { shown, ms -> accessibility.timeoutFor(shown, ms) }
        }
    }

    // What is fading out keeps its text.
    var last by remember { mutableStateOf<UserMessage?>(null) }
    SideEffect { if (message != null) last = message }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = message != null,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            (message ?: last)?.let { MessageContent(it, Modifier.windowInsetsPadding(shownInsets)) }
        }
    }
}

@Composable
private fun MessageContent(message: UserMessage, modifier: Modifier) {
    Snackbar(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 600.dp)
            .clickable(onClickLabel = stringResource(R.string.dismiss)) { UserMessages.finish(message) }
            .semantics { liveRegion = LiveRegionMode.Polite },
        action = message.actionLabel?.let { label ->
            {
                TextButton(
                    onClick = {
                        UserMessages.finish(message)
                        message.action?.run()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)
                ) { Text(label) }
            }
        },
        actionOnNewLine = (message.actionLabel?.length ?: 0) > 16
    ) {
        Text(message.text)
    }
}

/** How long a message has to stay for people who set a longer time in the accessibility settings. */
internal fun AccessibilityManager?.timeoutFor(message: UserMessage, milliseconds: Long): Long {
    if (this == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return milliseconds
    val content = AccessibilityManager.FLAG_CONTENT_TEXT or
        (if (message.action != null) AccessibilityManager.FLAG_CONTENT_CONTROLS else 0)
    return getRecommendedTimeoutMillis(milliseconds.toInt(), content).toLong()
}
