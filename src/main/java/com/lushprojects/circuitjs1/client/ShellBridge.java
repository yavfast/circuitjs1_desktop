package com.lushprojects.circuitjs1.client;

import com.google.gwt.core.client.GWT;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONBoolean;
import com.google.gwt.json.client.JSONNull;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONParser;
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
 * <li>A core event ([SP_DSH_01_05]) reaches the handler registered for it, after {@link #hello}.</li>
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
    /** [SP_DSH_03_02] The longest title {@code window.setTitle} takes, in characters. */
    public static final int TITLE_MAX = 300;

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
        /** [SP_DSH_02_09] The system's renderer when it draws in software, else null. */
        public final String softwareRenderer;
        /** The directory of the log files with a trailing separator; "" when there is none. */
        public final String logDirectory;
        /** [SP_DSH_02_08] The outcome of the move of the old profile; never null. */
        public final ProfileMove profileMove;

        AppInfo(JSONObject o) {
            provider = string(o, "provider");
            name = string(o, "name");
            version = string(o, "version");
            windowLabel = string(o, "windowLabel");
            JSONValue engine = o.get("engine");
            JSONObject e = engine == null ? null : engine.isObject();
            engineName = e == null ? null : string(e, "name");
            engineVersion = e == null ? null : string(e, "version");
            softwareRenderer = e == null ? null : string(e, "softwareRenderer");
            String dir = string(o, "logDirectory");
            logDirectory = dir == null ? "" : dir;
            JSONValue move = o.get("profileMove");
            profileMove = new ProfileMove(move == null ? null : move.isObject());
        }
    }

    /** [SP_DSH_01_04] {@code AppInfo.profileMove}: what became of the old profile's data. */
    public static final class ProfileMove {
        public static final String DONE = "done";
        public static final String FAILED = "failed";
        public static final String ABANDONED = "abandoned";

        /** {@code pending}, {@code done}, {@code none-found}, {@code failed} or {@code abandoned}. */
        public final String state;
        /** The keys the new store had no room for; they remain in the old profile. */
        public final List<String> leftOut = new ArrayList<String>();
        /** The keys that could not be read from the old profile. */
        public final List<String> skipped = new ArrayList<String>();
        /** The reason of the last failed try, or null. */
        public final String reason;
        /** The folder of the old profile, or null when there is none. */
        public final String oldFolder;
        /** Whether this window is the one that tells the user of the outcome. */
        public final boolean announce;

        ProfileMove(JSONObject o) {
            state = o == null ? "none-found" : string(o, "state");
            reason = o == null ? null : string(o, "reason");
            oldFolder = o == null ? null : string(o, "oldFolder");
            JSONValue told = o == null ? null : o.get("announce");
            announce = told != null && told.isBoolean() != null && told.isBoolean().booleanValue();
            if (o != null) {
                texts(o.get("leftOut"), leftOut);
                texts(o.get("skipped"), skipped);
            }
        }

        private static void texts(JSONValue value, List<String> into) {
            JSONArray list = value == null ? null : value.isArray();
            for (int i = 0; list != null && i < list.size(); i++) {
                JSONString text = list.get(i) == null ? null : list.get(i).isString();
                if (text != null) {
                    into.add(text.stringValue());
                }
            }
        }
    }

    /** [SP_DSH_01_05] One thing a start of the program asks this window to open. */
    public static final class OpenRequest {
        public static final String LINK = "link";
        public static final String FILE = "file";
        public static final String TOO_LONG = "too-long";

        public final String kind;
        /** Of {@link #LINK}: the link or the local web address. */
        public final String value;
        /** Of {@link #FILE}: the absolute path. */
        public final String path;

        OpenRequest(JSONObject o) {
            kind = string(o, "kind");
            value = string(o, "value");
            path = string(o, "path");
        }
    }

    /** [SP_DSH_02_05] The answer of {@code links.handlerState}. */
    public static final class LinkHandlerState {
        /** Whether this copy of the program can take over the links of the desktop. */
        public final boolean supported;
        /** Whether the links belong to this copy. */
        public final boolean on;

        LinkHandlerState(JSONObject o) {
            supported = bool(o, "supported");
            on = bool(o, "on");
        }
    }

    /** Receives the answer of one operation: {@code error} is null when it succeeded. */
    public interface Callback<T> {
        void done(T result, ShellError error);
    }

    /** [SP_DSH_02_04] The decisions of {@code window.closeReply}. */
    public static final String CLOSE_ASKING = "asking";
    public static final String CLOSE_KEEP = "keep";
    public static final String CLOSE_NOW = "close";

    /** Receives the requests of the core event {@code open}, in their order. */
    public interface OpenHandler {
        void open(List<OpenRequest> requests);
    }

    /** [SP_DSH_01_07] A call of the Agent API the core relays from its endpoint. */
    public interface AgentCallHandler {
        void call(String callId, String method, String argsJson);
    }

    private interface Event {
        void arrived(JavaScriptObject payload);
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

    // ---------------------------------------------------------------- windows

    /** [SP_DSH_02_04] {@code window.open}: another window of the program; the result is its label. */
    public static void openWindow(final Callback<String> callback) {
        call("window.open", new JSONObject(), (result, error) -> callback.done(error != null ? null : string(new JSONObject(result), "windowLabel"), error));
    }

    /**
     * [SP_DSH_02_04] {@code window.setTitle}: the text of the window's frame. The page writes
     * {@code document.title} itself; a title over {@link #TITLE_MAX} is cut here. Without a shell
     * nothing is asked, and no answer is awaited: a title that is not set harms nothing.
     */
    public static void setTitle(String title) {
        if (!isAvailable() || title == null) {
            return;
        }
        JSONObject args = new JSONObject();
        put(args, "title", title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title);
        call("window.setTitle", args, (result, error) -> { });
    }

    /** [SP_DSH_02_04] {@code window.close}: closes this window at once, after the page's own checks. */
    public static void closeWindow(final Callback<Void> callback) {
        call("window.close", new JSONObject(), (result, error) -> callback.done(null, error));
    }

    /**
     * [SP_DSH_02_04] Registers the handler of the core event {@code close-request}: the user asked
     * the system to close this window, and the core waits for {@link #closeReply}.
     */
    public static void onCloseRequest(final Runnable handler) {
        onNative("close-request", payload -> handler.run());
    }

    /**
     * [SP_DSH_02_04] {@code window.closeReply}: the page's answer to a close request, one of
     * {@link #CLOSE_ASKING}, {@link #CLOSE_KEEP}, {@link #CLOSE_NOW}. The error
     * {@link #NOT_ALLOWED} tells that no request is pending any more.
     */
    public static void closeReply(String decision, final Callback<Void> callback) {
        JSONObject args = new JSONObject();
        put(args, "decision", decision);
        call("window.closeReply", args, (result, error) -> callback.done(null, error));
    }

    /** [SP_DSH_02_06] Registers the handler of the core event {@code open}; events come after {@link #hello}. */
    public static void onOpen(final OpenHandler handler) {
        onNative("open", payload -> {
            List<OpenRequest> requests = new ArrayList<>();
            JSONValue list = new JSONObject(payload).get("requests");
            JSONArray items = list == null ? null : list.isArray();
            for (int i = 0; items != null && i < items.size(); i++) {
                JSONObject item = items.get(i).isObject();
                if (item != null) {
                    requests.add(new OpenRequest(item));
                }
            }
            handler.open(requests);
        });
    }

    // ---------------------------------------------------------------- links

    /**
     * [SP_DSH_02_05] {@code links.openExternal}: the address opens in the user's default program;
     * only {@code http}, {@code https} and {@code mailto} are taken.
     */
    public static void openExternal(String url, final Callback<Void> callback) {
        JSONObject args = new JSONObject();
        put(args, "url", url);
        call("links.openExternal", args, (result, error) -> callback.done(null, error));
    }

    /** [SP_DSH_02_05] {@code links.handlerState}: whether the desktop's links can and do come to this copy. */
    public static void linkHandlerState(final Callback<LinkHandlerState> callback) {
        call("links.handlerState", new JSONObject(), (result, error) -> callback.done(error != null ? null : new LinkHandlerState(new JSONObject(result)), error));
    }

    /** [SP_DSH_02_05] {@code links.setHandler}: takes the links over or gives them back; the result is the new state. */
    public static void setLinkHandler(boolean on, final Callback<Boolean> callback) {
        JSONObject args = new JSONObject();
        args.put("on", JSONBoolean.getInstance(on));
        call("links.setHandler", args, (result, error) -> callback.done(error != null ? null : Boolean.valueOf(bool(new JSONObject(result), "on")), error));
    }

    // ---------------------------------------------------------------- agent endpoint

    /**
     * [SP_DSH_02_07] {@code agent.attach}: asks for the MCP endpoint of this window with the
     * preferences of the page. The result is the EndpointStatus of [SP_DSH_01_06].
     */
    public static void agentAttach(boolean enabled, String host, int port, int portRange, String title,
            final Callback<JSONObject> callback) {
        JSONObject args = new JSONObject();
        args.put("enabled", JSONBoolean.getInstance(enabled));
        put(args, "host", host);
        args.put("port", new JSONNumber(port));
        args.put("portRange", new JSONNumber(portRange));
        String t = title == null ? "" : title;
        put(args, "title", t.length() > TITLE_MAX ? t.substring(0, TITLE_MAX) : t);
        call("agent.attach", args, (result, error) -> callback.done(error != null ? null : new JSONObject(result), error));
    }

    /** [SP_DSH_02_07] {@code agent.status}: the EndpointStatus of this window as it is now. */
    public static void agentStatus(final Callback<JSONObject> callback) {
        call("agent.status", new JSONObject(), (result, error) -> callback.done(error != null ? null : new JSONObject(result), error));
    }

    /** [SP_DSH_01_05] Registers the handler of the core event {@code agent-call}. */
    public static void onAgentCall(final AgentCallHandler handler) {
        onNative("agent-call", payload -> {
            JSONObject o = new JSONObject(payload);
            String callId = string(o, "callId");
            String method = string(o, "method");
            if (callId == null || method == null) {
                defect("the event agent-call", "payload " + o);
                return;
            }
            JSONValue a = o.get("args");
            handler.call(callId, method, a == null || a.isObject() == null ? "{}" : a.toString());
        });
    }

    /**
     * [SP_DSH_02_07] {@code agent.answer}: the result of a relayed call, as the JSON text the
     * Agent API gave, or the message of its failure. A result that is no JSON object is sent
     * as a failure: the core takes an object or an error, never neither.
     */
    public static void agentAnswer(String callId, String resultJson, String error, final Callback<Void> callback) {
        JSONObject result = null;
        if (error == null) {
            try {
                JSONValue v = resultJson == null ? null : JSONParser.parseStrict(resultJson);
                result = v == null ? null : v.isObject();
            } catch (RuntimeException e) {
                result = null;
            }
            if (result == null) {
                error = "the Agent API gave no result";
            }
        }
        JSONObject args = new JSONObject();
        put(args, "callId", callId);
        if (result != null) {
            args.put("result", result);
        } else {
            put(args, "error", error);
        }
        call("agent.answer", args, (r, e) -> callback.done(null, e));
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
     * [SP_DSH_02_02] {@code files.chooseOpen}: the native dialog that picks an existing file.
     * The result is the chosen absolute path, or null when the dialog was cancelled. A shell
     * without the dialog answers {@link #UNAVAILABLE}; one whose window already shows a native
     * dialog answers {@link #BUSY}.
     */
    public static void chooseOpen(final Callback<String> callback) {
        call("files.chooseOpen", new JSONObject(), (result, error) -> callback.done(error != null ? null : string(new JSONObject(result), "path"), error));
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

    private static boolean bool(JSONObject o, String key) {
        JSONValue v = o.get(key);
        return v != null && v.isBoolean() != null && v.isBoolean().booleanValue();
    }

    // Called from JSNI
    private static void event(Event handler, JavaScriptObject payload) {
        handler.arrived(payload);
    }

    /** Registers a handler of a core event; a payload that is no object is a defect of the seam. */
    private static native void onNative(String type, Event handler) /*-{
        var shell = $wnd.CircuitShell;
        if (!shell || typeof shell.on !== 'function') return;
        shell.on(type, $entry(function(payload) {
            if (payload !== null && typeof payload === 'object') {
                @com.lushprojects.circuitjs1.client.ShellBridge::event(*)(handler, payload);
            } else {
                @com.lushprojects.circuitjs1.client.ShellBridge::defect(Ljava/lang/String;Ljava/lang/String;)('the event ' + type, 'payload ' + payload);
            }
        }));
    }-*/;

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
