package lk.ramla.powerlink.utils;

import android.util.Log;

/**
 * Fix #5: Centralised logging wrapper.
 *
 * The "{0}" / "{1}" format strings you see in logcat from ManagedChannelImpl come from
 * gRPC's internal SLF4J logger — not your code. Those cannot be fixed here. However, this
 * class ensures your own log calls always use Android's %s format (not SLF4J {} placeholders),
 * preventing you from accidentally introducing the same issue in your own code.
 *
 * Usage:
 *   AppLogger.d("MyTag", "Loaded %d items", list.size());
 *   AppLogger.e("MyTag", "Failed to load user: %s", e.getMessage());
 */
public final class AppLogger {

    private AppLogger() {}

    public static void d(String tag, String message, Object... args) {
        if (args.length > 0) Log.d(tag, String.format(message, args));
        else Log.d(tag, message);
    }

    public static void i(String tag, String message, Object... args) {
        if (args.length > 0) Log.i(tag, String.format(message, args));
        else Log.i(tag, message);
    }

    public static void w(String tag, String message, Object... args) {
        if (args.length > 0) Log.w(tag, String.format(message, args));
        else Log.w(tag, message);
    }

    public static void e(String tag, String message, Object... args) {
        if (args.length > 0) Log.e(tag, String.format(message, args));
        else Log.e(tag, message);
    }

    public static void e(String tag, String message, Throwable throwable) {
        Log.e(tag, message, throwable);
    }
}
