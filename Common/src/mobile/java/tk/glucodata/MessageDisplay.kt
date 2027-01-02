package tk.glucodata

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import tk.glucodata.messages.ClassicMessageHost
import tk.glucodata.messages.UserMessages

/**
 * How the phone shows what [Applic.showMessage] and [Applic.showProblem] are given: inside the app,
 * in the window the user is in. A problem that turns up while the app is in the background becomes
 * a silent notification instead. The watch builds have a class with the same name.
 */
object MessageDisplay {
    private const val LOG_ID = "MessageDisplay"
    private const val CHANNEL_ID = "appProblems"
    private const val PROBLEM_TAG = "problem"
    private const val PROBLEM_ID = 1

    private val hosts = HashMap<Activity, ClassicMessageHost>()

    @Volatile
    private var startedActivities = 0
    private var notifiedProblem: String? = null

    @JvmStatic
    fun init(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                // Here the activity has set its content, which the host looks at.
                if (ClassicMessageHost.isNeededIn(activity) && activity !in hosts) {
                    hosts[activity] = ClassicMessageHost(activity)
                }
            }

            override fun onActivityResumed(activity: Activity) {
                hosts[activity]?.setResumed(true)
                // From here on the app itself shows what is wrong. An alert that opens by itself does not.
                if (activity is MainActivity) clearProblem()
            }

            override fun onActivityPaused(activity: Activity) {
                hosts[activity]?.setResumed(false)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities--
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                hosts.remove(activity)?.destroy()
            }
        })
    }

    @JvmStatic
    fun show(text: String, actionLabel: String?, action: Runnable?) = UserMessages.show(text, actionLabel, action)

    @JvmStatic
    fun problem(text: String) {
        if (startedActivities > 0) UserMessages.show(text) else notifyProblem(text)
    }

    /** What was wrong has been solved. */
    @JvmStatic
    @Synchronized
    fun clearProblem() {
        notifiedProblem = null
        try {
            manager().cancel(PROBLEM_TAG, PROBLEM_ID)
        } catch (th: Throwable) {
            Log.stack(LOG_ID, "clearProblem", th)
        }
    }

    private fun manager() = Applic.app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Synchronized
    private fun notifyProblem(text: String) {
        // Retries report the same thing again and again. Once swiped away it stays away.
        if (text == notifiedProblem) return
        try {
            val app = Applic.app
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager().createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID, app.getString(R.string.problem_channel_title), NotificationManager.IMPORTANCE_LOW
                    ).apply { description = app.getString(R.string.problem_channel_description) }
                )
                Notification.Builder(app, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(app)
            }
            val open = PendingIntent.getActivity(
                app, 0,
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            )
            manager().notify(
                PROBLEM_TAG, PROBLEM_ID,
                builder.setSmallIcon(R.drawable.loss)
                    .setContentTitle(app.getString(R.string.problem_sensor_not_connecting))
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .build()
            )
            notifiedProblem = text
        } catch (th: Throwable) {
            Log.stack(LOG_ID, "notifyProblem", th)
        }
    }
}
