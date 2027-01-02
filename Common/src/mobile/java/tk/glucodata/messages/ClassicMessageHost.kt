package tk.glucodata.messages

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.AbstractComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import tk.glucodata.MainActivity
import tk.glucodata.ui.components.timeoutFor
import tk.glucodata.ui.theme.jugglucoColorScheme
import kotlin.math.roundToInt

/**
 * Shows the app's messages over what is not Compose: the classic screens, which are added on top of
 * the activity's content, and the code scanner. Those layouts cannot make room for a message
 * themselves, so [placeMessage] finds a place where nothing can be tapped, or the content is drawn
 * a little smaller while the message is up.
 */
internal class ClassicMessageHost(private val activity: Activity) :
    ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnWindowFocusChangeListener {

    private val place = UserMessages.register(overClassicScreen = true)
    private val decor = activity.window.decorView as FrameLayout
    private val scope = MainScope()
    private var resumed = false
    private var bar: View? = null
    private var shown: UserMessage? = null
    private var countDown: Job? = null

    private val content: ViewGroup? get() = activity.findViewById(android.R.id.content)

    init {
        decor.viewTreeObserver.addOnGlobalLayoutListener(this)
        decor.viewTreeObserver.addOnWindowFocusChangeListener(this)
        scope.launch {
            combine(UserMessages.current, UserMessages.front) { message, front ->
                message?.takeIf { front?.place === place && (front.focused || shown === it) }
            }.collect { message ->
                if (message !== shown) {
                    hide()
                    if (message != null) show(message)
                }
            }
        }
    }

    fun setResumed(value: Boolean) {
        resumed = value
        updateFocus()
    }

    fun destroy() {
        scope.cancel()
        hide()
        decor.viewTreeObserver.removeOnGlobalLayoutListener(this)
        decor.viewTreeObserver.removeOnWindowFocusChangeListener(this)
        UserMessages.unregister(place)
    }

    override fun onGlobalLayout() {
        updateFocus()
        bar?.let(::position)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) = updateFocus()

    private fun updateFocus() =
        UserMessages.setFocused(place, resumed && decor.hasWindowFocus() && classicScreenInFront())

    private fun classicScreenInFront(): Boolean {
        val content = content ?: return false
        val top = (content.childCount - 1 downTo 0).map(content::getChildAt)
            .firstOrNull { it.visibility == View.VISIBLE && it.width > 0 && it.height > 0 }
        return top != null && top !is AbstractComposeView
    }

    private fun show(message: UserMessage) {
        shown = message
        bar = messageView(message).also {
            decor.addView(it, FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.LEFT))
            position(it)
            it.alpha = 0f
            it.animate().alpha(1f).setDuration(150)
        }
        countDown = scope.launch {
            val accessibility = ContextCompat.getSystemService(activity, AccessibilityManager::class.java)
            UserMessages.countDown(message, place) { m, ms -> accessibility.timeoutFor(m, ms) }
        }
    }

    private fun hide() {
        countDown?.cancel()
        countDown = null
        bar?.let(decor::removeView)
        bar = null
        shown = null
        scaleContent(null)
    }

    private fun position(view: View) {
        if (decor.width == 0 || decor.height == 0) return
        val insets = ViewCompat.getRootWindowInsets(decor)
        val free = insets?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
        )
        val left = free?.left ?: 0
        val top = free?.top ?: 0
        val bottom = decor.height - (free?.bottom ?: 0)
        val availableWidth = decor.width - left - (free?.right ?: 0)
        val margin = dp(8)
        val width = minOf(availableWidth - 2 * margin, dp(600))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        // Measured at full size, whatever it is drawn at right now.
        scaleContent(null)
        val found = placeMessage(top, bottom, view.measuredHeight + 2 * margin, touchableBands())
        if (found.contentScale < MIN_SCALE && insets?.isVisible(WindowInsetsCompat.Type.ime()) == true) {
            // Next to the keyboard there is no room for both; its layout pass brings us back here.
            ContextCompat.getSystemService(activity, InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(decor.windowToken, 0)
        }
        scaleContent(found)
        val params = view.layoutParams as FrameLayout.LayoutParams
        val x = left + (availableWidth - width) / 2
        val y = found.barTop + margin
        if (params.width != width || params.leftMargin != x || params.topMargin != y) {
            params.width = width
            params.leftMargin = x
            params.topMargin = y
            view.layoutParams = params
        }
    }

    private fun scaleContent(placement: MessagePlacement?) {
        val content = content ?: return
        val scale = placement?.contentScale ?: 1f
        if (scale != 1f && placement != null) {
            val location = IntArray(2).also(content::getLocationInWindow)
            content.pivotX = content.width / 2f
            content.pivotY = (placement.contentTop - location[1]).toFloat()
        }
        content.scaleX = scale
        content.scaleY = scale
    }

    private fun touchableBands(): List<TouchBand> = buildList {
        val rect = Rect()
        fun collect(view: View) {
            if (view.visibility != View.VISIBLE) return
            val touchable = when {
                // The curve is panned anywhere, there is no button in it to cover.
                view is SurfaceView -> return
                view is AbstractComposeView -> true
                // What scrolls by could be anywhere in it a moment later.
                view.canScrollVertically(1) || view.canScrollVertically(-1) -> true
                view is EditText || view is Button -> true
                // Text that can be selected claims to be clickable.
                view is TextView && view.isTextSelectable -> view.hasOnClickListeners()
                view is ViewGroup -> view.hasOnClickListeners()
                else -> view.isClickable
            }
            if (touchable) {
                if (view.getGlobalVisibleRect(rect)) add(TouchBand(rect.top, rect.bottom))
            } else if (view is ViewGroup) {
                for (i in 0 until view.childCount) collect(view.getChildAt(i))
            }
        }
        content?.let(::collect)
    }

    private fun messageView(message: UserMessage): View {
        val dark = activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val colors = jugglucoColorScheme(activity, dark)
        val padding = dp(16)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(colors.inverseSurface.toArgb())
            }
            elevation = dp(6).toFloat()
            addView(TextView(activity).apply {
                text = message.text
                setTextColor(colors.inverseOnSurface.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(padding, dp(14), padding, dp(14))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (message.actionLabel != null) {
                addView(Button(activity).apply {
                    text = message.actionLabel
                    isAllCaps = false
                    setTextColor(colors.inversePrimary.toArgb())
                    background = RippleDrawable(
                        ColorStateList.valueOf(colors.inversePrimary.copy(alpha = 0.2f).toArgb()), null, null
                    )
                    setOnClickListener {
                        UserMessages.finish(message)
                        message.action?.run()
                    }
                })
            }
            setOnClickListener { UserMessages.finish(message) }
            ViewCompat.setAccessibilityLiveRegion(this, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
        }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).roundToInt()

    companion object {
        private const val MIN_SCALE = 0.6f

        /** Compose activities bring their own place; only the main one also has classic screens. */
        fun isNeededIn(activity: Activity): Boolean = activity is MainActivity || activity !is ComponentActivity
    }
}
