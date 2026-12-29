package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.util.Locale;
import com.google.gwt.core.client.Duration;
import com.google.gwt.core.client.Scheduler;
import com.google.gwt.i18n.client.DateTimeFormat;
import com.google.gwt.user.client.Window;

import java.util.ArrayList;
import java.util.Date;

public class LogManager extends BaseCirSimDelegate {

    public final ArrayList<String> logEntries;
    private static final int MAX_MEMORY_ENTRIES = 5000;

    /**
     * [SP_AGA_02_11] Sequence numbers: every message the session logs gets the next number,
     * starting at 1. {@code logEntries.get(i)} has number {@code firstSeq + i}; entries evicted
     * from the retained window (or cleared) advance {@code firstSeq}.
     */
    private int nextSeq = 1;
    private int firstSeq = 1;

    // File logging fields
    private String currentLogFileName;
    private String sessionStartTime;
    /** The directory of the log files, from the shell ([SP_DSH_02_03]); null until it answered. */
    private String logDirectory;
    private DateTimeFormat fileNameFormat;
    private DateTimeFormat logEntryFormat;
    /** The last formatted entry timestamp and its millisecond. */
    private String lastStamp;
    private double lastStampMillis;
    private boolean fileLoggingEnabled = ShellBridge.isAvailable();

    // Asynchronous logging fields
    private final ArrayList<String> logWriteQueue = new ArrayList<>();
    private boolean isWriting = false;
    private Scheduler.RepeatingCommand logWriteCommand;
    private static final int LOG_WRITE_DELAY_MS = 100; // Batch writes every 100ms
    private static final int MAX_QUEUE_SIZE = 1000; // Maximum queued entries before forcing write

    // AI_THINK: Track scheduled commands to allow cancellation
    private boolean logWriteScheduled = false;

    protected LogManager(BaseCirSim cirSim) {
        super(cirSim);
        logEntries = new ArrayList<>();
        initializeFileLogging();
    }

    // Initialize file logging system
    private void initializeFileLogging() {
        fileNameFormat = DateTimeFormat.getFormat("yyyyMMdd_HHmmss");
        logEntryFormat = DateTimeFormat.getFormat("HH:mm:ss.SSS");

        // Initialize asynchronous logging commands
        initializeAsyncLogTimer();

        startNewSession();

        // The shell names the log directory; entries wait in the queue until it answers
        askLogDirectory();

        // Add application start log entry
        addLogEntry("CircuitJS1 Desktop application started");
    }

    // Initialize async logging timer for batched writes
    private void initializeAsyncLogTimer() {
        logWriteCommand = () -> {
            flushLogQueue();
            return false; // Do not repeat automatically
        };
    }

    // Add log entry to async write queue
    private void queueLogEntry(String logEntry) {
        if (!fileLoggingEnabled) {
            return;
        }

        synchronized (logWriteQueue) {
            logWriteQueue.add(logEntry);

            // Force immediate write if queue is getting too large
            if (logWriteQueue.size() >= MAX_QUEUE_SIZE) {
                flushLogQueue();
                return;
            }

            // Schedule batched write if not already scheduled
            if (!isWriting && logWriteQueue.size() == 1) {
                scheduleLogWrite();
            }
        }
    }

    // Schedule async log write with timer
    private void scheduleLogWrite() {
        if (logWriteCommand != null && !isWriting) {
            Scheduler.get().scheduleFixedDelay(logWriteCommand, LOG_WRITE_DELAY_MS);
            logWriteScheduled = true;
        }
    }

    // Flush log queue to file asynchronously
    private void flushLogQueue() {
        if (!fileLoggingEnabled || logDirectory == null || logWriteQueue.isEmpty()) {
            return;
        }

        synchronized (logWriteQueue) {
            if (isWriting || logWriteQueue.isEmpty()) {
                return;
            }

            isWriting = true;

            // Create a copy of the queue for async processing
            ArrayList<String> entriesToWrite = new ArrayList<String>(logWriteQueue);
            logWriteQueue.clear();

            // Write entries asynchronously
            appendEntries(entriesToWrite, 0);
        }
    }

    /**
     * [SP_DSH_02_03] Appends the entries from {@code from} on to the log file, in texts of at most
     * {@code LOG_TEXT_MAX} characters, one {@code log.append} after the other. A failure goes to
     * the console only: the log file cannot report it.
     */
    private void appendEntries(final ArrayList<String> entries, int from) {
        if (!fileLoggingEnabled) {
            isWriting = false;
            return;
        }
        StringBuilder text = new StringBuilder();
        int i = from;
        while (i < entries.size()
                && (text.length() == 0 || text.length() + bounded(entries.get(i)).length() + 1 <= ShellBridge.LOG_TEXT_MAX)) {
            text.append(bounded(entries.get(i))).append('\n');
            i++;
        }
        final int next = i;
        ShellBridge.logAppend(currentLogFileName, text.toString(), (result, error) -> {
            if (error != null) {
                console("Error writing to log file: " + error.message);
            }
            if (next < entries.size()) {
                appendEntries(entries, next);
                return;
            }
            isWriting = false;
            checkForPendingWrites();
        });
    }

    private static native void console(String message) /*-{
        $wnd.console.log(message);
    }-*/;

    // Check for pending writes after async operation completes
    private void checkForPendingWrites() {
        synchronized (logWriteQueue) {
            if (!logWriteQueue.isEmpty() && !isWriting) {
                scheduleLogWrite();
            }
        }
    }

    // GWT-compatible async operation waiting utility
    private void waitForAsyncOperation(final Runnable onComplete, final BooleanSupplier condition, int timeoutMs) {
        final int[] waitCount = {0};
        final int maxWaitCount = timeoutMs / 10; // 10ms intervals

        Scheduler.RepeatingCommand waitCommand = () -> {
            if (condition.getAsBoolean() || waitCount[0] >= maxWaitCount) {
                onComplete.run();
                return false; // Stop repeating
            }
            waitCount[0]++;
            return true; // Continue repeating
        };

        Scheduler.get().scheduleFixedPeriod(waitCommand, 10); // Check every 10ms
    }

    // Functional interface for boolean conditions (GWT-compatible)
    private interface BooleanSupplier {
        boolean getAsBoolean();
    }

    // Force immediate flush of all pending log entries
    public void forceFlushLogs() {
        if (logWriteScheduled) {
            logWriteScheduled = false;
        }
        flushLogQueue();

        // Wait for async write to complete (with timeout) using Scheduler
        waitForAsyncOperation(() -> {
            // Operation completed or timed out
        }, () -> !isWriting, 500); // Max 500ms wait
    }

    // Enhanced writeLogToFile for async operation
    private void writeLogToFileAsync(String logEntry) {
        queueLogEntry(logEntry);
    }

    /** [SP_DSH_02_01] Asks the shell for the log directory; without one the file log is off. */
    private void askLogDirectory() {
        if (!fileLoggingEnabled) {
            return;
        }
        ShellBridge.hello((info, error) -> {
            if (error != null || info.logDirectory.isEmpty()) {
                console("Could not create log directory" + (error != null ? ": " + error.message : ""));
                fileLoggingEnabled = false;
                logWriteQueue.clear();
                return;
            }
            logDirectory = info.logDirectory;
            flushLogQueue();
        });
    }

    /** Appends one entry at once, past the queue (the last line of a session). */
    private void writeLogToFile(String logEntry) {
        if (!fileLoggingEnabled || logDirectory == null) {
            return;
        }
        ShellBridge.logAppend(currentLogFileName, logEntry + "\n", (result, error) -> {
            if (error != null) {
                console("Error writing to log file: " + error.message);
            }
        });
    }

    /** @return the entry, cut to what one log operation takes with its line end */
    private static String bounded(String entry) {
        return entry.length() < ShellBridge.LOG_TEXT_MAX ? entry : entry.substring(0, ShellBridge.LOG_TEXT_MAX - 1);
    }

    /** [SP_DSH_02_03] Writes the entries held in memory as the whole log file and tells where it is. */
    private void saveAllLogsToFile() {
        if (!fileLoggingEnabled || logDirectory == null) {
            Window.alert(Locale.LS("File logging is not available in this environment."));
            return;
        }
        final ArrayList<String> entries = new ArrayList<>(logEntries);
        final StringBuilder first = new StringBuilder();
        int i = 0;
        while (i < entries.size()
                && (first.length() == 0 || first.length() + bounded(entries.get(i)).length() + 1 <= ShellBridge.LOG_TEXT_MAX)) {
            first.append(bounded(entries.get(i))).append('\n');
            i++;
        }
        final int next = i;
        ShellBridge.logWrite(currentLogFileName, first.toString(), (path, error) -> {
            if (error != null) {
                Window.alert(Locale.LS("Error saving logs:") + " " + error.message);
                console("Error saving logs: " + error.message);
                return;
            }
            // what one log.write cannot take follows through the queue
            for (int rest = next; rest < entries.size(); rest++) {
                queueLogEntry(entries.get(rest));
            }
            Window.alert(Locale.LS("Logs saved to:") + " " + path);
        });
    }

    public void addLogEntry(String message) {
        // Create timestamped log entry
        // one format per millisecond: bursts of entries (an analysis logs every unconnected node)
        double now = Duration.currentTimeMillis();
        if (now != lastStampMillis || lastStamp == null) {
            lastStamp = logEntryFormat.format(new Date((long) now));
            lastStampMillis = now;
        }
        String timestamp = lastStamp;
        String logEntry = "[" + timestamp + "] " + message;

        // Add to memory collection; keep only the newest entries in memory (the file log,
        // when enabled, still receives everything)
        appendEntry(logEntry);

        // Write to file asynchronously to avoid blocking UI
        writeLogToFileAsync(logEntry);
    }

    public void clearLogs() {
        // Flush any pending writes and UI updates before clearing
        forceFlushLogs();

        clearMemoryEntries();
        updateLogCount();
    }

    /** Appends one entry to the in-memory window with the next sequence number. */
    private void appendEntry(String logEntry) {
        logEntries.add(logEntry);
        nextSeq++;
        if (logEntries.size() > MAX_MEMORY_ENTRIES) {
            int evicted = logEntries.size() - MAX_MEMORY_ENTRIES;
            logEntries.subList(0, evicted).clear();
            firstSeq += evicted;
        }
    }

    /** Clears the in-memory entries only; their sequence numbers count as evicted. */
    public void clearMemoryEntries() {
        logEntries.clear();
        firstSeq = nextSeq;
    }

    /** [SP_AGA_02_11] One window of the session log read by sequence number. */
    public static final class LogWindow {
        public final ArrayList<Integer> seqs = new ArrayList<>();
        public final ArrayList<String> texts = new ArrayList<>();
        /** The last returned sequence number, or {@code since} when nothing was returned. */
        public int cursor;
        /** True when entries after {@code since} were already evicted from the retained window. */
        public boolean gap;
    }

    /**
     * [SP_AGA_02_11] The retained entries with {@code seq > since}, oldest first, at most
     * {@code limit} of them, each cut at {@code maxChars} characters.
     */
    public LogWindow getLogsSince(int since, int limit, int maxChars) {
        LogWindow w = new LogWindow();
        w.cursor = since;
        // entries since+1 .. firstSeq-1 existed and are gone
        w.gap = since < firstSeq - 1;
        int start = Math.max(0, since + 1 - firstSeq);
        for (int i = start; i < logEntries.size() && w.seqs.size() < limit; i++) {
            String text = logEntries.get(i);
            if (text.length() > maxChars) {
                text = text.substring(0, maxChars);
            }
            w.seqs.add(firstSeq + i);
            w.texts.add(text);
            w.cursor = firstSeq + i;
        }
        return w;
    }

    /** @return the sequence number of the newest logged message (0 before the first one) */
    public int getLastSeq() {
        return nextSeq - 1;
    }

    // Cleanup method to call before application shutdown
    public void shutdown() {
        // Cancel scheduled commands by setting flags
        logWriteScheduled = false;

        // Force flush all remaining log entries and UI updates
        forceFlushLogs();

        // Add shutdown log entry
        String shutdownMessage = "=== CircuitJS1 session ended at " +
            DateTimeFormat.getFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " ===";

        // Write shutdown message directly (bypass queue since we're shutting down)
        if (fileLoggingEnabled) {
            writeLogToFile(shutdownMessage);
        }
    }

    // Get file write queue status for monitoring
    public int getQueueSize() {
        synchronized (logWriteQueue) {
            return logWriteQueue.size();
        }
    }

    // Check if write operations are in progress
    public boolean isWriteInProgress() {
        return isWriting;
    }

    // Add log entry with specific log level
    public void addLogEntry(String message, String level) {
        String levelPrefix = "[" + level.toUpperCase() + "] ";
        addLogEntry(levelPrefix + message);
    }

    // Convenience methods for different log levels
    public void logInfo(String message) {
        addLogEntry(message, "INFO");
    }

    public void logWarning(String message) {
        addLogEntry(message, "WARN");
    }

    public void logError(String message) {
        addLogEntry(message, "ERROR");
    }

    public void logDebug(String message) {
        addLogEntry(message, "DEBUG");
    }

    public void updateLogCount() {
        // int count = logEntries.size();
    }

    public void saveLogsToFile() {
        // Force flush any pending writes before saving
        forceFlushLogs();
        saveAllLogsToFile();
    }

    // Start a new logging session with a unique filename
    public void startNewSession() {
        // Initialize session start time for filename generation
        sessionStartTime = fileNameFormat.format(new Date());
        currentLogFileName = "circuit_log_" + sessionStartTime + ".txt";

        // Add session start entry but don't add to UI immediately
        String startMessage = "=== New CircuitJS1 session started at " +
            DateTimeFormat.getFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " ===";

        // Add to memory and queue for file writing
        appendEntry(startMessage);
        if (fileLoggingEnabled) {
            queueLogEntry(startMessage);
        }
    }

    // Get current log file path for external access
    public String getCurrentLogFilePath() {
        if (fileLoggingEnabled && logDirectory != null && currentLogFileName != null) {
            return logDirectory + currentLogFileName;
        }
        return null;
    }

    // Check if file logging is available
    public boolean isFileLoggingEnabled() {
        return fileLoggingEnabled;
    }

    // Set file logging state
    public void setFileLoggingEnabled(boolean enabled) {
        this.fileLoggingEnabled = enabled;
    }

}
