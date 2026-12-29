package com.lushprojects.circuitjs1.client;

import com.google.gwt.core.client.GWT;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.json.client.JSONNull;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.json.client.JSONValue;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_DSH_02_01] The page's side of the shell seam: typed calls of the operations of
 * {@code war/js/shell.js} ({@code window.CircuitShell}), each answered later through a callback.
 * It is the only Java code that reaches the desktop shell (RULE_ARCH_008: the JSNI stays in this
 * one class) and the mechanism only — which paths and contents are allowed is decided by the
 * caller (the agent's {@code FileOps}, the user's Save in {@code ActionManager}).
 * <ul>
 * <li>{@link #isAvailable} and {@link #provider} answer at once; every operation answers after
 *     the call returned, also when it is refused. The one exception is {@link #hello} once its
 *     answer is known: it then calls back inside the call.</li>
 * <li>A callback gets a result or a {@link ShellError}, never both. Without a shell every
 *     operation is refused with {@link #UNAVAILABLE}.</li>
 * <li>An answer that is neither a result nor a ShellError is a defect of the seam: it goes to the
 *     uncaught-exception handler (RULE_ERR_004), and the caller gets {@link #IO_ERROR}.</li>
 * </ul>
 */
public final class ShellBridge {

    public static final String UNAVAILABLE = "unavailable";
    public static final String NOT_ALLOWED = "not_allowed";
    public static final String INVALID = "invalid";
    public static final String NOT_FOUND = "not_found";
    public static final String NOT_REGULAR = "not_regular";
    public static final String TOO_LARGE = "too_large";
    public static final String CHANGED = "changed";
    public static final String BUSY = "busy";
    public static final String IO_ERROR = "io_error";

    /** [SP_DSH_01_09] {@code LOG_TEXT_MAX}: the longest text of one log operation, in characters. */
    public static final int LOG_TEXT_MAX = 1048576;

    /** [SP_DSH_01_02] The refusal of an operation. */
    public static final class ShellError {
        public final String code;
        /** A reason for the log and for a message; of {@link #IO_ERROR} it starts with the system error's name. */
        public final String message;

        ShellError(String code, String message) {
            this.code = code;
            this.message = message;
        }

        public boolean is(String code) {
            return this.code.equals(code);
        }
    }

    /** [SP_DSH_01_03] FileInfo, FileContent and WriteResult in one. */
    public static final class FileResult {
        /** The requested path, normalised. */
        public final String path;
        /** The path with symbolic links resolved. */
        public final String realPath;
        /** Size of the file in bytes; of a write, the bytes written. */
        public final double size;
        /** The content of a read, else null. */
        public final String text;

        FileResult(String path, String realPath, double size, String text) {
            this.path = path;
            this.realPath = realPath;
            this.size = size;
            this.text = text;
        }
    }

    /** [SP_DSH_01_04] What the page uses of the answer of {@code app.hello}. */
    public static final class AppInfo {
        public final String provider;
        public final String name;
        public final String version;
        public final String windowLabel;
        public final String engineName;
        public final String engineVersion;
        /** The directory of the log files with a trailing separator; "" when there is none. */
        public final String logDirectory;

        AppInfo(JSONObject o) {
            provider = string(o, "provider");
            name = string(o, "name");
            version = string(o, "version");
            windowLabel = string(o, "windowLabel");
            JSONValue engine = o.get("engine");
            JSONObject e = engine == null ? null : engine.isObject();
            engineName = e == null ? null : string(e, "name");
            engineVersion = e == null ? null : string(e, "version");
            String dir = string(o, "logDirectory");
            logDirectory = dir == null ? "" : dir;
        }
    }

    /** Receives the answer of one operation: {@code error} is null when it succeeded. */
    public interface Callback<T> {
        void done(T result, ShellError error);
    }

    private interface Raw {
        void done(JavaScriptObject result, ShellError error);
    }

    private ShellBridge() {
    }

    // ---------------------------------------------------------------- answered at once

    /** @return the provider of this page: {@code core}, {@code nwjs} or {@code none} */
    public static native String provider() /*-{
        var shell = $wnd.CircuitShell;
        return shell && typeof shell.provider === 'string' ? shell.provider : 'none';
    }-*/;

    /** @return true when a shell is available: what needs one is shown and offered */
    public static native boolean isAvailable() /*-{
        var shell = $wnd.CircuitShell;
        return !!(shell && shell.available === true && typeof shell.call === 'function');
    }-*/;

    // ---------------------------------------------------------------- application

    private static AppInfo appInfo;
    private static List<Callback<AppInfo>> helloWaiters;

    /**
     * [SP_DSH_02_01] {@code app.hello}, asked once per page load: later callers get the same
     * AppInfo, at once when it has arrived.
     */
    public static void hello(Callback<AppInfo> callback) {
        if (appInfo != null) {
            callback.done(appInfo, null);
            return;
        }
        if (helloWaiters != null) {
            helloWaiters.add(callback);
            return;
        }
        helloWaiters = new ArrayList<>();
        helloWaiters.add(callback);
        call("app.hello", new JSONObject(), (result, error) -> {
            List<Callback<AppInfo>> waiters = helloWaiters;
            helloWaiters = null;
            if (error == null) {
                appInfo = new AppInfo(new JSONObject(result));
            }
            for (Callback<AppInfo> waiter : waiters) {
                waiter.done(appInfo, error);
            }
        });
    }

    // ---------------------------------------------------------------- files

    /** [SP_DSH_02_02] {@code files.stat}: an existing regular file, its real path and size. */
    public static void stat(String path, Callback<FileResult> callback) {
        JSONObject args = new JSONObject();
        put(args, "path", path);
        call("files.stat", args, file(callback));
    }

    /** [SP_DSH_02_02] {@code files.read}: the text of a file of at most {@code maxBytes} bytes. */
    public static void read(String path, double maxBytes, Callback<FileResult> callback) {
        JSONObject args = new JSONObject();
        put(args, "path", path);
        args.put("maxBytes", new JSONNumber(maxBytes));
        call("files.read", args, file(callback));
    }

    /**
     * [SP_DSH_02_02] {@code files.write}: the target is replaced whole or not at all.
     *
     * @param expectedRealPath the target the caller checked ({@link #stat}): the real path of the
     *                         existing file, or null when no file existed; a target that resolves
     *                         differently now is refused with {@link #CHANGED}
     */
    public static void write(String path, String text, String expectedRealPath, Callback<FileResult> callback) {
        JSONObject args = new JSONObject();
        put(args, "path", path);
        put(args, "text", text);
        put(args, "expectedRealPath", expectedRealPath);
        call("files.write", args, file(callback));
    }

    /**
     * [SP_DSH_02_02] {@code files.chooseSave}: the native save dialog. The result is the chosen
     * absolute path, or null when the dialog was cancelled. Call it from a user action.
     */
    public static void chooseSave(String suggestedName, final Callback<String> callback) {
        JSONObject args = new JSONObject();
        put(args, "suggestedName", suggestedName);
        call("files.chooseSave", args, (result, error) -> callback.done(error != null ? null : string(new JSONObject(result), "path"), error));
    }

    // ---------------------------------------------------------------- log

    /** [SP_DSH_02_03] {@code log.append}: adds {@code text} to the end of a file of the log directory. */
    public static void logAppend(String fileName, String text, final Callback<Void> callback) {
        JSONObject args = new JSONObject();
        put(args, "fileName", fileName);
        put(args, "text", text);
        call("log.append", args, (result, error) -> callback.done(null, error));
    }

    /** [SP_DSH_02_03] {@code log.write}: replaces a file of the log directory; the result is its path. */
    public static void logWrite(String fileName, String text, final Callback<String> callback) {
        JSONObject args = new JSONObject();
        put(args, "fileName", fileName);
        put(args, "text", text);
        call("log.write", args, (result, error) -> callback.done(error != null ? null : string(new JSONObject(result), "path"), error));
    }

    // ---------------------------------------------------------------- the seam

    private static Raw file(final Callback<FileResult> callback) {
        return (result, error) -> {
            if (error != null) {
                callback.done(null, error);
                return;
            }
            JSONObject o = new JSONObject(result);
            JSONValue size = o.get("size");
            callback.done(new FileResult(string(o, "path"), string(o, "realPath"),
                    size != null && size.isNumber() != null ? size.isNumber().doubleValue() : 0, string(o, "text")), null);
        };
    }

    private static void put(JSONObject args, String key, String value) {
        args.put(key, value == null ? JSONNull.getInstance() : new JSONString(value));
    }

    private static String string(JSONObject o, String key) {
        JSONValue v = o.get(key);
        return v == null || v.isString() == null ? null : v.isString().stringValue();
    }

    private static void call(String op, JSONObject args, Raw callback) {
        callNative(op, args.getJavaScriptObject(), callback);
    }

    // Called from JSNI
    private static void answer(Raw callback, JavaScriptObject result, String code, String message) {
        callback.done(result, code == null ? null : new ShellError(code, message));
    }

    // Called from JSNI: an answer outside the contract of the seam
    private static void defect(String op, String what) {
        GWT.reportUncaughtException(new IllegalStateException("The shell seam gave no valid answer to " + op + ": " + what));
    }

    private static native void callNative(String op, JavaScriptObject args, Raw callback) /*-{
        var codes = ['unavailable', 'not_allowed', 'invalid', 'not_found', 'not_regular', 'too_large', 'changed', 'busy', 'io_error'];
        var answer = $entry(function(result, code, message) {
            @com.lushprojects.circuitjs1.client.ShellBridge::answer(*)(callback, result, code, message);
        });
        var defect = $entry(function(what) {
            @com.lushprojects.circuitjs1.client.ShellBridge::defect(Ljava/lang/String;Ljava/lang/String;)(op, what);
        });
        var broken = function(what) {
            defect(String(what).substring(0, 500));
            answer(null, 'io_error', 'EIO: the shell gave no valid answer');
        };
        var shell = $wnd.CircuitShell;
        var promise;
        if (!shell || typeof shell.call !== 'function') {
            promise = $wnd.Promise.reject({ code: 'unavailable', message: 'this page has no desktop shell' });
        } else {
            try {
                promise = $wnd.Promise.resolve(shell.call(op, args));
            } catch (e) {
                promise = $wnd.Promise.reject(e);
            }
        }
        promise.then(function(result) {
            if (result !== null && typeof result === 'object') {
                answer(result, null, null);
            } else {
                broken('result ' + result);
            }
        }, function(e) {
            if (e && typeof e.message === 'string' && codes.indexOf(e.code) >= 0) {
                answer(null, e.code, e.message);
            } else {
                broken(e && e.stack ? e.stack : e);
            }
        });
    }-*/;
}
