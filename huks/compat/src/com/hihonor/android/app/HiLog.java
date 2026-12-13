package com.hihonor.android.app;
import android.util.Log;
import java.util.IllegalFormatException;
import java.util.Locale;
public final class HiLog {
    private HiLog() {}
    private static int print(int priority, HiLogLabel label, String format, Object[] args) {
        // HONOR format annotations distinguish public and private log arguments.
        // Redact private placeholders rather than exposing their values to logcat.
        String safeFormat = format.replace("%{public}", "%");
        if (safeFormat.contains("%{private}")) {
            return Log.println(priority, label.tag, "[private log message]");
        }
        try {
            return Log.println(priority, label.tag, String.format(Locale.ROOT, safeFormat, args));
        } catch (IllegalFormatException error) {
            return Log.println(priority, label.tag, "[invalid log format]");
        }
    }
    // OEM camera ReporterHiLog invokes this ABI from CameraDevice.onOpened.
    // Route the OEM structured log through the same privacy-aware formatter.
    public static int authPrintf(HiLogLabel label, String moduleName, String keyword,
            String procName, String functionName, String format, Object... args) {
        if (moduleName == null || keyword == null || procName == null || functionName == null) {
            return -1;
        }
        String structuredFormat = String.format(Locale.ROOT, "<%s>[%s][%s]:[%s]%s",
                moduleName, keyword, procName, functionName, format);
        return print(Log.INFO, label, structuredFormat, args);
    }
    public static int debug(HiLogLabel label, String format, Object... args) {
        return print(Log.DEBUG, label, format, args);
    }
    public static int info(HiLogLabel label, String format, Object... args) {
        return print(Log.INFO, label, format, args);
    }
    public static int warn(HiLogLabel label, String format, Object... args) {
        return print(Log.WARN, label, format, args);
    }
    public static int error(HiLogLabel label, String format, Object... args) {
        return print(Log.ERROR, label, format, args);
    }
}
