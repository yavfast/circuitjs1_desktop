package com.lushprojects.circuitjs1.client.util;

import java.util.LinkedList;

import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.user.client.Timer;

/**
 * [SP_APC_02_08] "Between slices": runs a continuation as the next task of the page.
 * <p>
 * A zero-delay timer is held back by the browser (4 ms once timers nest), which a run of many
 * slices pays between every two of them. A message on a channel of the page is a task of its own
 * with no such delay: the page can still paint and take input before it. Where the page has no
 * message channel, the zero-delay timer is used.
 * <p>
 * Browser adapter (RULE_ARCH_008): no domain code here.
 */
public final class PageTask {

    private static final LinkedList<Runnable> queue = new LinkedList<>();
    /** The sending port of the channel; null before the first post and where there is no channel. */
    private static JavaScriptObject port;
    private static boolean opened;

    private PageTask() {
    }

    /** Runs {@code task} on a later task of the page, in the order of the posts. */
    public static void post(Runnable task) {
        if (!opened) {
            opened = true;
            port = open();
        }
        if (port == null) {
            new Timer() {
                @Override
                public void run() {
                    task.run();
                }
            }.schedule(0);
            return;
        }
        queue.addLast(task);
        signal(port);
    }

    /** One message, one task: called by the receiving port. */
    private static void runNext() {
        Runnable task = queue.pollFirst();
        if (task != null) {
            task.run();
        }
    }

    private static native JavaScriptObject open() /*-{
        if (typeof $wnd.MessageChannel !== 'function') {
            return null;
        }
        var channel = new $wnd.MessageChannel();
        channel.port1.onmessage = $entry(function() {
            @com.lushprojects.circuitjs1.client.util.PageTask::runNext()();
        });
        return channel.port2;
    }-*/;

    private static native void signal(JavaScriptObject sendingPort) /*-{
        sendingPort.postMessage(0);
    }-*/;
}
