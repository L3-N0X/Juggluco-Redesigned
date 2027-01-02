package tk.glucodata.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lets a swipe to the right send the whole app to the background, drawn like going back a screen
 * but with the watch face behind it.
 *
 * Up to Android 15 the app does this itself, as the navigation does for the other screens. The box
 * excludes its area from system gestures, so a swipe is never handled twice. The theme's
 * `windowSwipeToDismiss` is no way out: it finishes the activity instead of keeping it for the
 * next look. From Android 16 on the system does it (`bool/system_back_swipe`).
 */
@Composable
fun SwipeToLeave(enabled: Boolean, content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA || activity == null) {
        // Takes sideways drags the system leaves alone, or they would end as a tap on what is below.
        Box(
            Modifier.draggable(rememberDraggableState {}, Orientation.Horizontal, enabled = enabled),
            propagateMinConstraints = true
        ) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissValue.Dismissed) return@LaunchedEffect
        // The content stays swiped away until the app is gone, or it would flash up once more.
        if (activity.moveTaskToBack(true)) {
            withTimeoutOrNull(LEAVE_TIMEOUT_MS) {
                lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) }
            }
        }
        state.snapTo(SwipeToDismissValue.Default)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // Not through recomposition, which rests while the app is away: it has to be opaque again
        // before it comes back.
        LaunchedEffect(state) {
            snapshotFlow { state.offset > 0f }.dropWhile { !it }.collect { activity.showWhatIsBehind(it) }
        }
    }

    BasicSwipeToDismissBox(state = state, userSwipeEnabled = enabled) { isBackground ->
        if (!isBackground) content()
    }
}

private const val LEAVE_TIMEOUT_MS = 1_000L

/** An opaque window is cheaper and keeps the watch face asleep, so this only lasts for the swipe. */
@RequiresApi(Build.VERSION_CODES.R)
private fun Activity.showWhatIsBehind(show: Boolean) {
    window.setBackgroundDrawable(ColorDrawable(if (show) Color.TRANSPARENT else Color.BLACK))
    setTranslucent(show)
}
