package lk.ramla.powerlink.utils;

import android.util.Log;


public final class AppLogger {

    private AppLogger() {
    }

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
