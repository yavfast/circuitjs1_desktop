package com.lushprojects.circuitjs1.client;

import com.google.gwt.core.client.JavaScriptException;
import com.google.gwt.core.client.JsArrayString;
import com.google.gwt.http.client.URL;
import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.OpenArguments;
import com.lushprojects.circuitjs1.client.util.PathNames;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_PLT_02_08] Opens the links and files given to the desktop application on its command line,
 * at its start and by a second start while it runs. Does nothing in a plain browser.
 */
final class DesktopOpen {

    /** The parameter of the page of File → New Window: the arguments belong to the first window. */
    static final String NEW_WINDOW = "newWindow";
    /** A longer link is not passed to the program ({@code scripts/open-link.sh}). */
    static final int MAX_LINK_LENGTH = 30000;

    private static final int MAX_FILE_BYTES = 2000000;

    private final CirSim sim;

    private DesktopOpen(CirSim sim) {
        this.sim = sim;
    }

    /** Opens what the program was started with and listens for further starts; the last step of start-up. */
    static void start(CirSim sim) {
        if (!isDesktop()) {
            return;
        }
        DesktopOpen opener = new DesktopOpen(sim);
        opener.listen();
        if (new QueryParameters().getBooleanValue(NEW_WINDOW, false) || QueryParameters.isPageRevisited()) {
            return;
        }
        JsArrayString arguments = startArguments();
        List<String> items = new ArrayList<>();
        for (int i = 0; i < arguments.length(); i++) {
            items.add(arguments.get(i));
        }
        opener.openAll(items);
    }

    /** @return the address a link of this program starts with, up to its query */
    static String linkAddress() {
        return isDesktop() ? OpenArguments.SCHEME + "//open" : QueryParameters.pageAddress();
    }

    static native boolean isDesktop() /*-{
        return !!($wnd.nw && $wnd.nw.App && typeof $wnd.nw.App.on === 'function');
    }-*/;

    private static native JsArrayString startArguments() /*-{
        return $wnd.nw.App.argv || [];
    }-*/;

    /**
     * NW.js tells every window about a second start, and {@code circuitjs.html} keeps the command
     * lines from the start of the page. The window that holds the lock answers them, the others
     * drop them; when it closes, the lock goes to the next one.
     */
    private native void listen() /*-{
        var that = this;
        var starts = $wnd.CircuitJS1SecondStarts, locks = $wnd.navigator.locks;
        var answer = $entry(function() {
            while (starts.lines.length) {
                var line = starts.lines.shift();
                that.@com.lushprojects.circuitjs1.client.DesktopOpen::onSecondStart(Ljava/lang/String;)(
                    typeof line === 'string' ? line : String(line[0]));
            }
        });
        var drop = function() {
            starts.lines.length = 0;
        };
        var hold = function() {
            starts.arrived = answer;
            answer();
            return new $wnd.Promise(function() {});
        };
        locks.request('circuitjs1-open', { ifAvailable: true }, function(lock) {
            if (lock) return hold();
            starts.arrived = drop; // another window answers
            drop();
            locks.request('circuitjs1-open', hold);
        });
    }-*/;

    private void onSecondStart(String commandLine) {
        List<String> items = OpenArguments.split(commandLine);
        // the first item is the program itself
        openAll(items.isEmpty() ? items : items.subList(1, items.size()));
    }

    private void openAll(List<String> arguments) {
        openFrom(arguments, 0, false);
    }

    /** Opens the arguments from {@code index} on, one after the other: a file answers later ([SP_DSH_02_02]). */
    private void openFrom(final List<String> arguments, int index, boolean answered) {
        for (int i = index; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            if (argument.startsWith("-")) {
                continue;
            }
            if (OpenArguments.isLink(argument)) {
                bringToFront();
                openLink(argument);
                answered = true;
            } else {
                final int next = i + 1;
                final boolean before = answered;
                openFile(argument, named -> openFrom(arguments, next, before || named));
                return;
            }
        }
        if (answered) {
            // a reload within the delay of the session's own save must not lose the tab
            sim.documentManager.saveSession();
        }
    }

    private void openLink(String link) {
        if (OpenArguments.isTooLong(link)) {
            Window.alert(Locale.LS("This link is too long for the program. Save the circuit to a file and open the file."));
            return;
        }
        QueryParameters parameters = new QueryParameters(OpenArguments.query(link));
        String compressed = parameters.getValue("ctz");
        if (sim.openLinkCircuit(compressed == null ? null : sim.decompress(compressed))) {
            // also "false": the circuit may have come into a blank tab that runs
            sim.setSimRunning(parameters.getBooleanValue("running", false));
        }
    }

    /** Receives whether an argument named a file: it was opened, or a message told why not. */
    private interface Named {
        void done(boolean namedFile);
    }

    private void openFile(String argument, final Named named) {
        final String path = argument.startsWith("file://") ? pathOf(argument) : argument;
        // a relative path: the folder of a second start is not known here
        if (!PathNames.isAbsolute(path)) {
            named.done(false);
            return;
        }
        ShellBridge.read(path, MAX_FILE_BYTES, (file, error) -> {
            if (error != null && error.is(ShellBridge.NOT_REGULAR)) {
                named.done(false); // the folder of the application, when NW.js was started with one
                return;
            }
            bringToFront();
            if (error == null) {
                LoadFile.doLoadCallback(file.text, PathNames.baseName(file.path), file.path);
            } else if (error.is(ShellBridge.TOO_LARGE)) {
                Window.alert(Locale.LS("File too large!") + "\n" + path);
            } else {
                Window.alert(Locale.LS("Can't open the file:") + "\n" + path);
            }
            named.done(true);
        });
    }

    private static String pathOf(String fileAddress) {
        String path = fileAddress.substring("file://".length());
        if (path.startsWith("localhost/")) {
            path = path.substring("localhost".length());
        }
        try {
            return URL.decodePathSegment(path);
        } catch (JavaScriptException e) {
            return path; // not percent-encoded
        }
    }

    private static native void bringToFront() /*-{
        var win = $wnd.nw.Window.get();
        if ($doc.visibilityState === 'hidden') {
            win.restore();
        }
        win.show();
        win.focus();
    }-*/;
}
