package tk.glucodata;

import android.app.Application;
import android.content.Context;
import android.graphics.Color;
import android.os.SystemClock;
import android.util.TypedValue;
import android.widget.TextView;
import android.widget.Toast;

/**
 * How the watch shows what Applic.showMessage and Applic.showProblem are given: as a toast. The
 * phone has a class with the same name that shows them inside the app instead.
 */
public final class MessageDisplay {
    private static final int CHARACTERS_FOR_LONG = 40;
    /** An update behind a blocked main thread is not worth showing late. */
    private static final long MAX_START_DELAY_MS = 3000;
    private static Toast last;

    private MessageDisplay() {}

    static void init(Application app) {}

    static void show(String text, String actionLabel, Runnable action) {
        final long asked = SystemClock.elapsedRealtime();
        Applic.RunOnUiThread(() -> {
            if (SystemClock.elapsedRealtime() - asked <= MAX_START_DELAY_MS)
                toast(text);
            });
        }

    static void problem(String text) {
        show(text, null, null);
        }

    static void clearProblem() {}

    @SuppressWarnings("deprecation")
    private static void toast(String message) {
        final Context app = Applic.app;
        final int duration = message.length() > CHARACTERS_FOR_LONG ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        if (last != null)
            last.cancel();
        // A view of its own: the system's toast cuts a text after two lines. In the background only
        // the system's is allowed.
        final var activity = Applic.getActivity();
        if (activity != null && activity.hasWindowFocus()) {
            last = new Toast(app);
            last.setView(messageView(app, message));
            last.setDuration(duration);
            }
        else
            last = Toast.makeText(app, message, duration);
        last.show();
        }

    private static TextView messageView(Context context, String message) {
        final var metrics = context.getResources().getDisplayMetrics();
        final var text = new TextView(context);
        text.setTextColor(Color.BLACK);
        text.setBackgroundColor(Color.WHITE);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        final int horizontal = (int) (metrics.density * 16), vertical = (int) (metrics.density * 8);
        text.setPadding(horizontal, vertical, horizontal, vertical);
        text.setMaxWidth(metrics.widthPixels - (int) (metrics.density * 32));
        text.setText(message);
        return text;
        }
}
