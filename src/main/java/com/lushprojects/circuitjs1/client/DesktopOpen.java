package com.lushprojects.circuitjs1.client;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.ShellBridge.OpenRequest;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.OpenArguments;
import com.lushprojects.circuitjs1.client.util.PathNames;

import java.util.List;

/**
 * [SP_PLT_02_08] [SP_DSH_02_06] Opens the links and files a start of the desktop application
 * names: at its own start and at a second start while it runs. The shell says what was asked
 * (the core event {@code open}); what an argument is, which window takes it and bringing that
 * window forward are the shell's. Does nothing in a plain browser.
 */
final class DesktopOpen {

    /** [SP_DSH_01_09] {@code LINK_MAX}: a longer link is not passed to the program. */
    static final int MAX_LINK_LENGTH = 30000;

    private static final int MAX_FILE_BYTES = 2000000;

    private final CirSim sim;

    private DesktopOpen(CirSim sim) {
        this.sim = sim;
    }

    /** Listens for what the starts of the program ask this window to open; the last step of start-up. */
    static void start(CirSim sim) {
        if (!isDesktop()) {
            return;
        }
        final DesktopOpen opener = new DesktopOpen(sim);
        ShellBridge.onOpen(requests -> opener.openFrom(requests, 0, false));
        // the events of the shell come after app.hello
        ShellBridge.hello((info, error) -> { });
    }

    /** @return the address a link of this program starts with, up to its query */
    static String linkAddress() {
        return isDesktop() ? OpenArguments.SCHEME + "//open" : QueryParameters.pageAddress();
    }

    static boolean isDesktop() {
        return ShellBridge.isAvailable();
    }

    /** Opens the requests from {@code index} on, one after the other: a file answers later ([SP_DSH_02_02]). */
    private void openFrom(final List<OpenRequest> requests, int index, boolean answered) {
        for (int i = index; i < requests.size(); i++) {
            OpenRequest request = requests.get(i);
            if (OpenRequest.FILE.equals(request.kind)) {
                final int next = i + 1;
                final boolean before = answered;
                openFile(request.path, named -> openFrom(requests, next, before || named));
                return;
            }
            if (OpenRequest.TOO_LONG.equals(request.kind)) {
                Window.alert(Locale.LS("This link is too long for the program. Save the circuit to a file and open the file."));
                answered = true;
            } else if (OpenRequest.LINK.equals(request.kind) && request.value != null) {
                openLink(request.value);
                answered = true;
            }
        }
        if (answered) {
            // a reload within the delay of the session's own save must not lose the tab
            sim.documentManager.saveSession();
        }
    }

    private void openLink(String link) {
        QueryParameters parameters = new QueryParameters(OpenArguments.query(link));
        String compressed = parameters.getValue("ctz");
        if (sim.openLinkCircuit(compressed == null ? null : sim.decompress(compressed))) {
            // also "false": the circuit may have come into a blank tab that runs
            sim.setSimRunning(parameters.getBooleanValue("running", false));
        }
    }

    /** Receives whether a request named a file: it was opened, or a message told why not. */
    private interface Named {
        void done(boolean namedFile);
    }

    private void openFile(final String path, final Named named) {
        if (path == null || !PathNames.isAbsolute(path)) {
            named.done(false);
            return;
        }
        ShellBridge.read(path, MAX_FILE_BYTES, (file, error) -> {
            if (error != null && error.is(ShellBridge.NOT_REGULAR)) {
                named.done(false); // a folder
                return;
            }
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
}
