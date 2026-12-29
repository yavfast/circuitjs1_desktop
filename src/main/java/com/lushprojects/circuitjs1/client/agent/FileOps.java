package com.lushprojects.circuitjs1.client.agent;

import com.google.gwt.core.client.GWT;
import com.google.gwt.http.client.Request;
import com.google.gwt.http.client.RequestBuilder;
import com.google.gwt.http.client.RequestCallback;
import com.google.gwt.http.client.RequestException;
import com.google.gwt.http.client.Response;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.json.client.JSONValue;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitModels;
import com.lushprojects.circuitjs1.client.DocumentManager;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.ShellBridge;
import com.lushprojects.circuitjs1.client.io.CircuitContentTest;
import com.lushprojects.circuitjs1.client.io.CircuitFormat;
import com.lushprojects.circuitjs1.client.io.CircuitFormatRegistry;
import com.lushprojects.circuitjs1.client.io.ImportReport;
import com.lushprojects.circuitjs1.client.io.xml.XmlCircuitFormat;
import com.lushprojects.circuitjs1.client.io.xml.XmlCircuitImporter;
import com.lushprojects.circuitjs1.client.util.EchoText;
import com.lushprojects.circuitjs1.client.util.PathNames;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * [SP_AGA_02_14] Path-based files: {@code openFile} and {@code saveFile}, and the example circuits
 * of the program: {@code openExample}. Files go through the shell seam ({@link ShellBridge}) under the
 * file rules of [SP_AGA_03_09] (SP_MCP_DEC_03: circuit files only).
 * <ul>
 * <li>All three complete asynchronously ([SP_DSH_02_02]: a file operation answers later). After
 *     each answer the call looks at its document again: it may be closed or busy by then.</li>
 * <li>Without a desktop shell the file contracts return {@code file_unavailable}, before any
 *     argument check.</li>
 * <li>Allowed files: an absolute path ending in {@code .txt} or {@code .json} (any case); an
 *     existing file reached through a symbolic link must also have such a name.</li>
 * <li>{@code openFile} reads at most 10 MB and opens only content that passes the circuit test
 *     ({@link CircuitContentTest}); into a handle it runs the {@code importCircuit} processing (agent
 *     transaction), into {@code "new"} it loads the file like a user load into a new background
 *     document (undo history reset and seeded, no transaction). A rejected open changes nothing
 *     (a new document is discarded without a closed-tab entry) and reports codes, line numbers
 *     and counts only.</li>
 * <li>{@code saveFile} overwrites an existing file only when it is empty (or blank) or its
 *     content is a circuit; it seals the open agent transaction first (a save of the document,
 *     [SP_AGA_04_01]) and writes through a flushed staging file renamed over the target — the
 *     target it checked: a target that resolves differently at the write is {@code file_error}.</li>
 * <li>After a successful open or save the document's file path and name (its title) are set and
 *     its modified flag is cleared, inside {@code DocumentScope}, through the setters the user
 *     load uses ({@code CirSim.setFileState},
 *     which also refreshes the tab title; the window title and Save item of the visible tab are
 *     re-derived at the scope exit).</li>
 * </ul>
 */
final class FileOps {

    /** Largest file openFile reads, and largest existing file saveFile checks before overwriting. */
    static final double MAX_BYTES = 10 * 1024 * 1024;
    /** At most this many line numbers are listed per code in a content-free issue. */
    private static final int MAX_LINES_LISTED = 20;

    private FileOps() {
    }

    static void register(AgentApi api) {
        // openFile names its target with "into", not "doc": the busy rule (into a handle only) and
        // the transaction field (into a handle only) are applied by the handler
        api.registerAsync("openFile", AgentApi.DocPolicy.NONE, AgentApi.BusyPolicy.SERVED, FileOps::openFile);
        // the files of the program itself, also without the desktop runtime
        api.registerAsync("openExample", AgentApi.DocPolicy.NONE, AgentApi.BusyPolicy.SERVED, FileOps::openExample);
        api.registerAsync("saveFile", AgentApi.DocPolicy.OPTIONAL, AgentApi.BusyPolicy.SERVED, FileOps::saveFile);
    }

    // ---------------------------------------------------------------- openFile

    static void openFile(final AgentApi.Call call, AgentApi.Completion completion) {
        final AgentApi.Completion done = once(completion);
        if (!ShellBridge.isAvailable()) {
            done.complete(unavailable());
            return;
        }
        final String path = call.args.requireString("path");
        final boolean activate = call.args.optBool("activate", false);
        CircuitDocument target = target(call);
        OperationResult refused = refusal(call, target);
        if (refused != null) {
            done.complete(refused);
            return;
        }
        Issue notAllowed = checkPath(path, "path");
        if (notAllowed != null) {
            done.complete(withTransaction(OperationResult.failure(notAllowed), target));
            return;
        }
        ShellBridge.read(path, MAX_BYTES, (file, error) -> later(call, done, null, "opening the file", () -> {
            // the document may be closed or busy by now
            CircuitDocument now = target(call);
            OperationResult late = refusal(call, now);
            if (late != null) {
                done.complete(late);
                return;
            }
            OperationResult failed = error != null ? readFailure(error, path) : checkRealPath(file);
            if (failed == null) {
                CircuitContentTest.Result test = CircuitContentTest.test(file.text);
                if (!test.isCircuit()) {
                    failed = OperationResult.failure(notACircuit(test, "is not a circuit file"));
                }
            }
            if (failed != null) {
                done.complete(withTransaction(failed, now));
                return;
            }
            done.complete(open(call, now, file.text, activate, whole -> call.sim.setFileState(file.path, whole ? file.text : null)));
        }));
    }

    /** @return a completion that passes the first result on and drops any other */
    private static AgentApi.Completion once(final AgentApi.Completion completion) {
        final boolean[] completed = { false };
        return result -> {
            if (!completed[0]) {
                completed[0] = true;
                completion.complete(result);
            }
        };
    }

    /**
     * Runs the part of a call that follows a file answer, with the model catalogue a handler has
     * ({@code models}: the document's, or null for the session's); a throw completes the call.
     */
    private static void later(AgentApi.Call call, AgentApi.Completion done, CircuitModels models, String what, Runnable rest) {
        CircuitModels.bind(models);
        try {
            rest.run();
        } catch (Throwable t) {
            // Shown and logged as before (RULE_ERR_004); the caller gets the message
            GWT.reportUncaughtException(t);
            done.complete(OperationResult.failure(Issue.of(IssueCode.INTERNAL_ERROR,
                    "Internal error while " + what + ".", "Report the error; the call can be retried.")));
        } finally {
            CircuitModels.bind(call.sim.getActiveDocument().getModels());
        }
    }

    /** @return the open document that {@code into} names, or null for a new one or a wrong argument */
    private static CircuitDocument target(AgentApi.Call call) {
        JSONValue into = call.args.raw("into");
        if (into == null || into.isString() != null && "new".equals(into.isString().stringValue())) {
            return null;
        }
        if (into.isString() == null) {
            call.args.invalid("into", "must be \"new\" or a document handle",
                    "Pass \"new\" or one of the open documents: " + DocumentHandles.listOpen(call.sim) + ".");
            return null;
        }
        return DocumentHandles.find(call.sim, into.isString().stringValue());
    }

    /** @return the answer to a call with wrong arguments, to an unknown or to a busy document; null when it may go on */
    private static OperationResult refusal(AgentApi.Call call, CircuitDocument target) {
        if (call.args.failed()) {
            return withTransaction(call.args.failure(), target);
        }
        JSONValue into = call.args.raw("into");
        if (into != null && target == null && !"new".equals(into.isString().stringValue())) {
            return OperationResult.failure(DocumentHandles.unknown(call.sim, into.isString().stringValue()));
        }
        if (target != null && target.isAgentBusy()) {
            return withTransaction(OperationResult.failure(AgentApi.busyIssue(target)), target);
        }
        return null;
    }

    /** Sets the name and the path of a document after its circuit was read; {@code whole}: nothing was left out. */
    private interface FileState {
        void set(boolean whole);
    }

    private static OperationResult open(AgentApi.Call call, CircuitDocument target, String text, boolean activate, FileState state) {
        OperationResult result = target != null ? openInto(call, target, text, state) : openNew(call, text, state);
        if (result.isOk() && activate) {
            CircuitDocument doc = target != null ? target : DocumentHandles.find(call.sim,
                    result.getData().get("doc").isString().stringValue());
            call.sim.documentManager.setActiveDocument(doc);
        }
        return withTransaction(result, target);
    }

    // ---------------------------------------------------------------- openExample

    /**
     * [SP_AGA_02_14] {@code openExample(example, into = "new", activate = false)}: an example circuit
     * of the program, by the path the list of examples gives. Only a listed path is read.
     */
    static void openExample(final AgentApi.Call call, final AgentApi.Completion done) {
        final String example = call.args.requireString("example");
        final boolean activate = call.args.optBool("activate", false);
        OperationResult refused = refusal(call, target(call));
        if (refused != null) {
            done.complete(refused);
            return;
        }
        fetch("setuplist.txt", call, done, list -> {
            final String title = titleOf(example, list);
            if (title == null) {
                done.complete(OperationResult.failure(Issue.of(IssueCode.FILE_NOT_FOUND,
                        "Argument 'example' names no example circuit: " + path(example) + ".",
                        "Pass the path of a listed example, for example lrc.txt.")));
                return;
            }
            fetch("circuits/" + example, call, done, text -> {
                // the document may be closed or busy by now
                CircuitDocument target = target(call);
                OperationResult late = refusal(call, target);
                done.complete(late != null ? late : open(call, target, text, activate, whole -> call.sim.setExampleState(title)));
            });
        });
    }

    /** @return the title of the example with this path in the list of the menu Circuits, or null */
    private static String titleOf(String example, String list) {
        for (String line : list.split("\r\n|\n|\r")) {
            int space = line.indexOf(' ');
            if (space <= 0 || "#+-".indexOf(line.charAt(0)) >= 0) {
                continue;
            }
            if (line.substring(line.charAt(0) == '>' ? 1 : 0, space).equals(example)) {
                return line.substring(space + 1).trim();
            }
        }
        return null;
    }

    private interface TextReader {
        void read(String text);
    }

    /** Reads a file of the program and goes on with its text; a failure completes the call. */
    private static void fetch(final String file, final AgentApi.Call call, final AgentApi.Completion done, final TextReader next) {
        RequestBuilder request = new RequestBuilder(RequestBuilder.GET, GWT.getModuleBaseURL() + file);
        try {
            request.sendRequest(null, new RequestCallback() {
                @Override
                public void onError(Request r, Throwable exception) {
                    done.complete(unreadable(file));
                }

                @Override
                public void onResponseReceived(Request r, Response response) {
                    int status = response.getStatusCode();
                    // 0: a page read from the disk
                    if (status != Response.SC_OK && status != 0 || response.getText() == null || response.getText().isEmpty()) {
                        done.complete(unreadable(file));
                        return;
                    }
                    CircuitModels.bind(null);
                    try {
                        next.read(response.getText());
                    } catch (Throwable t) {
                        GWT.reportUncaughtException(t);
                        done.complete(OperationResult.failure(Issue.of(IssueCode.INTERNAL_ERROR,
                                "Internal error while opening the example: " + t.getMessage(), "Report the error.")));
                    } finally {
                        CircuitModels.bind(call.sim.getActiveDocument().getModels());
                    }
                }
            });
        } catch (RequestException e) {
            done.complete(unreadable(file));
        }
    }

    private static OperationResult unreadable(String file) {
        return OperationResult.failure(Issue.of(IssueCode.FILE_ERROR, "The file " + path(file) + " of the program could not be read.",
                "Try again; the program may be incomplete."));
    }

    /** [SP_AGA_02_14] "Opening into a document": the importCircuit processing, then the file state. */
    private static OperationResult openInto(AgentApi.Call call, final CircuitDocument doc, String text, FileState state) {
        OperationResult loaded = ImportOps.importString(call.sim, doc, text);
        if (!loaded.isOk()) {
            OperationResult rejected = withoutContent(loaded);
            ImportOps.keepLastImport(doc, rejected);
            return rejected;
        }
        ImportOps.keepLastImport(doc, loaded);
        // applied last: the modified flag the mutation set is cleared
        DocumentScope.run(call.sim, doc, () -> state.set(!leftOut(loaded) && !XmlCircuitImporter.isXmlCircuit(text)));
        return loaded.withData(openData(doc));
    }

    /** @return true when the import left out something the file holds: the user's Save then asks ([SP_FBR_02_05]) */
    private static boolean leftOut(OperationResult loaded) {
        for (Issue issue : loaded.getIssues()) {
            switch (issue.getCode()) {
                case VALUE_ADJUSTED:
                case SCOPE_LIMIT:
                case IMPORT_ELEMENT_SKIPPED:
                case IMPORT_WIRE_SKIPPED:
                case IMPORT_SETTING_INVALID:
                    return true;
                default:
                    break;
            }
        }
        return false;
    }

    /** [SP_AGA_02_14] Into {@code "new"}: a user-like load into a new background document. */
    private static OperationResult openNew(AgentApi.Call call, final String content, FileState state) {
        final CirSim sim = call.sim;
        List<Issue> pre = new ArrayList<>();
        final String formatId = ImportOps.checkString(content, pre, null);
        if (!pre.isEmpty()) {
            return withoutContent(OperationResult.failure(pre));
        }
        DocumentManager dm = sim.documentManager;
        final CircuitDocument doc = dm.createDocument();
        final ImportReport report = new ImportReport();
        try {
            DocumentScope.run(sim, doc, () -> {
                doc.circuitLoader.readCircuit(content, formatId, 0, report);
                if (report.hasErrors()) {
                    return;
                }
                // as the user load (LoadFile.doLoad): history reset and seeded with the loaded state
                doc.undoManager.resetAndSeedFromCurrentCircuit();
                sim.needAnalyze();
                // nodes only, as importCircuit: the stamp waits for a run or reading
                doc.ensureNodesAnalysed();
                // [SP_FBR_02_05] what the load left out is not lost unnoticed: the user's Save asks
                state.set(!report.isIncomplete() && !XmlCircuitFormat.ID.equals(formatId));
            });
        } catch (Throwable t) {
            report.restoreModels();
            dm.discardDocument(doc);
            // Shown and logged as before (RULE_ERR_004); the caller gets the message
            GWT.reportUncaughtException(t);
            return OperationResult.failure(Issue.of(IssueCode.INTERNAL_ERROR,
                    // no exception text: it could quote file content (the global handler shows it)
                    "Internal error while opening the file; no document was created.",
                    "Report the error; the call can be retried."));
        }
        List<Issue> issues = ImportOps.issuesOf(report);
        if (report.hasErrors()) {
            // [SP_AGA_03_04] model catalogue entries the text load changed go back; no document
            report.restoreModels();
            dm.discardDocument(doc);
            return withoutContent(OperationResult.failure(issues));
        }
        OperationResult result = OperationResult.success(openData(doc));
        for (Issue i : issues) {
            result.addIssue(i);
        }
        ImportOps.keepLastImport(doc, result);
        return result;
    }

    private static JSONObject openData(CircuitDocument doc) {
        JSONObject data = new JSONObject();
        data.put("doc", new JSONString(DocumentHandles.of(doc)));
        data.put("elements", new JSONNumber(doc.simulator.elmList.size()));
        return data;
    }

    /** openFile into a handle is mutating: its results carry the target's transaction state. */
    private static OperationResult withTransaction(OperationResult r, CircuitDocument target) {
        if (target != null) {
            r.setTransaction(AgentTransaction.toJson(target));
        }
        return r;
    }

    // ---------------------------------------------------------------- saveFile

    static void saveFile(final AgentApi.Call call, AgentApi.Completion completion) {
        final AgentApi.Completion done = once(completion);
        if (!ShellBridge.isAvailable()) {
            done.complete(unavailable());
            return;
        }
        String given = call.args.optString("path", null);
        String format = call.args.optEnum("format", new String[] { "text", "json" }, null);
        if (call.args.failed()) {
            done.complete(call.args.failure());
            return;
        }
        final CircuitDocument doc = call.doc;
        final String handle = DocumentHandles.of(doc);
        final String path = given != null ? given : doc.circuitInfo.getFilePath();
        if (path == null) {
            done.complete(OperationResult.failure(Issue.of(IssueCode.NO_PATH,
                    "Document " + handle + " has never been saved and no path was given.",
                    "Pass an absolute path ending in .txt or .json.")));
            return;
        }
        Issue notAllowed = checkPath(path, given != null ? "path" : "the document's file path");
        if (notAllowed != null) {
            done.complete(OperationResult.failure(notAllowed));
            return;
        }
        final CircuitFormat f = CircuitFormatRegistry.getById(
                format != null ? format : path.toLowerCase().endsWith(".json") ? "json" : "text");
        checkOverwrite(call, done, path, checked -> {
            if (checked.refused != null) {
                done.complete(checked.refused);
                return;
            }
            final CirSim sim = call.sim;
            // the document may be closed by now
            if (!sim.documentManager.isOpen(doc)) {
                done.complete(OperationResult.failure(DocumentHandles.unknown(sim, handle)));
                return;
            }
            final String content = DocumentScope.call(sim, doc, () -> {
                // [SP_AGA_02_14] "Before saving" / [SP_AGA_04_01]: any save seals the open transaction
                doc.undoManager.sealTransaction();
                sim.enableUndoRedo();
                return f.createExporter().export(doc);
            });
            final int changes = doc.circuitInfo.getChangeCount();
            // [SP_AGA_03_09] the write goes to the target checked above, or is refused
            ShellBridge.write(path, content, checked.realPath, (written, error) -> later(call, done, doc.getModels(), "saving the file", () -> {
                if (error != null) {
                    done.complete(writeFailure(error, path));
                    return;
                }
                // a document closed meanwhile is written all the same; a change made while the
                // write waited is not in the file, and the document stays modified
                if (sim.documentManager.isOpen(doc)) {
                    DocumentScope.run(sim, doc,
                            () -> sim.setFileState(written.path, content, doc.circuitInfo.getChangeCount() != changes));
                }
                JSONObject data = new JSONObject();
                data.put("path", new JSONString(written.path));
                data.put("bytes", new JSONNumber(written.size));
                done.complete(OperationResult.success(data));
            }));
        });
    }

    /** Receives the outcome of {@link #checkOverwrite}, with the model catalogue of the call's document bound. */
    private interface CheckedCallback {
        void done(Checked checked);
    }

    /** Outcome of the overwrite check: the rejection, or the checked target. */
    private static final class Checked {
        final OperationResult refused;
        /** Resolved path of the existing file that was checked; null when no file existed. */
        final String realPath;

        Checked(OperationResult refused, String realPath) {
            this.refused = refused;
            this.realPath = realPath;
        }
    }

    private static Checked refuse(OperationResult r) {
        return new Checked(r, null);
    }

    /**
     * [SP_AGA_03_09] "Overwriting": an existing target must be a regular file that is empty or
     * blank, or whose content is a circuit. A missing file may be created. The checked target
     * (its resolved path) is what the write must still find.
     */
    private static void checkOverwrite(final AgentApi.Call call, final AgentApi.Completion done, final String path,
            final CheckedCallback next) {
        final CircuitModels models = call.doc.getModels();
        ShellBridge.stat(path, (st, statError) -> later(call, done, models, "checking the existing file", () -> {
            if (statError != null) {
                if (statError.is(ShellBridge.NOT_FOUND)) {
                    next.done(new Checked(null, null));
                } else if (statError.is(ShellBridge.NOT_REGULAR)) {
                    next.done(refuse(OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                            "The path " + path(path) + " exists and is not a regular file.",
                            "Save to a .txt or .json circuit file."))));
                } else if (statError.is(ShellBridge.UNAVAILABLE)) {
                    next.done(refuse(unavailable()));
                } else {
                    next.done(refuse(OperationResult.failure(fileError("Cannot check the existing file", statError))));
                }
                return;
            }
            OperationResult real = checkRealPath(st);
            if (real != null) {
                next.done(refuse(real));
                return;
            }
            final Checked ok = new Checked(null, st.realPath);
            if (st.size == 0) {
                next.done(ok);
                return;
            }
            if (st.size > MAX_BYTES) {
                next.done(refuse(OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                        "The existing file " + path(st.path) + " is larger than 10 MB and is not overwritten.",
                        "Save to a new file."))));
                return;
            }
            ShellBridge.read(path, MAX_BYTES, (existing, readError) -> later(call, done, models, "checking the existing file", () -> {
                if (readError != null) {
                    next.done(refuse(readFailure(readError, path)));
                    return;
                }
                if (!st.realPath.equals(existing.realPath)) {
                    next.done(refuse(OperationResult.failure(Issue.of(IssueCode.FILE_ERROR,
                            "The file " + path(st.path) + " was re-linked while it was checked.", "Retry the save."))));
                    return;
                }
                if (existing.text.trim().isEmpty()) {
                    next.done(ok);
                    return;
                }
                CircuitContentTest.Result test = CircuitContentTest.test(existing.text);
                next.done(test.isCircuit() ? ok
                        : refuse(OperationResult.failure(notACircuit(test, "exists and is not a circuit file; it is not overwritten"))));
            }));
        }));
    }

    // ---------------------------------------------------------------- shared

    /** [SP_AGA_03_09] "Allowed files": an absolute path ending in .txt or .json. */
    private static Issue checkPath(String path, String what) {
        if (path == null || path.isEmpty() || !PathNames.isAbsolute(path)) {
            return Issue.of(IssueCode.FILE_NOT_ALLOWED, "The " + what + " '" + path(path) + "' is not an absolute path.",
                    "Pass an absolute path ending in .txt or .json.");
        }
        if (!hasCircuitExtension(path)) {
            return Issue.of(IssueCode.FILE_NOT_ALLOWED, "The " + what + " '" + path(path) + "' does not end in .txt or .json.",
                    "Only circuit files (.txt, .json) can be opened or saved.");
        }
        return null;
    }

    /** An existing file reached through a symbolic link must have a circuit file name as well. */
    private static OperationResult checkRealPath(ShellBridge.FileResult file) {
        if (file.realPath != null && !hasCircuitExtension(file.realPath)) {
            return OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                    "The path " + path(file.path) + " is a link to " + path(file.realPath) + ", which does not end in .txt or .json.",
                    "Only circuit files (.txt, .json) can be opened or saved."));
        }
        return null;
    }

    /** A path or file-system reason quoted in a message: bounded ([SP_AGA_01_07] bounded echo). */
    private static String path(String text) {
        return EchoText.clip(text, EchoText.MAX_PATH);
    }

    private static boolean hasCircuitExtension(String path) {
        String p = path.toLowerCase();
        return p.endsWith(".txt") || p.endsWith(".json");
    }

    /** @return the rejection of a failed read of {@code path} */
    private static OperationResult readFailure(ShellBridge.ShellError error, String path) {
        if (error.is(ShellBridge.UNAVAILABLE)) {
            return unavailable();
        }
        if (error.is(ShellBridge.NOT_FOUND)) {
            return OperationResult.failure(Issue.of(IssueCode.FILE_NOT_FOUND,
                    "No file exists at " + path(path) + ".", "Check the path; it must be absolute."));
        }
        if (error.is(ShellBridge.NOT_REGULAR)) {
            return OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                    "The path " + path(path) + " is not a regular file.", "Pass a .txt or .json circuit file."));
        }
        if (error.is(ShellBridge.TOO_LARGE)) {
            return OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                    "The file " + path(path) + " is larger than 10 MB.", "Circuit files are at most 10 MB."));
        }
        return OperationResult.failure(fileError("Cannot read the file", error));
    }

    private static OperationResult writeFailure(ShellBridge.ShellError error, String path) {
        if (error.is(ShellBridge.UNAVAILABLE)) {
            return unavailable();
        }
        if (error.is(ShellBridge.NOT_REGULAR)) {
            return OperationResult.failure(Issue.of(IssueCode.FILE_NOT_ALLOWED,
                    "The path " + path(path) + " is not a regular file.", "Save to a .txt or .json circuit file."));
        }
        return OperationResult.failure(fileError("Cannot write the file", error));
    }

    private static Issue fileError(String what, ShellBridge.ShellError error) {
        return Issue.of(IssueCode.FILE_ERROR, what + ": " + path(error.message) + ".",
                "Check the path and the file permissions.");
    }

    private static OperationResult unavailable() {
        return OperationResult.failure(Issue.of(IssueCode.FILE_UNAVAILABLE,
                "File access needs the desktop application; this runtime has no file system.",
                "Use importCircuit and exportCircuit with the circuit content instead."));
    }

    /** The file_not_allowed issue of content that fails the circuit test: line number and count only. */
    private static Issue notACircuit(CircuitContentTest.Result test, String what) {
        String detail = test.unknownLines > 0
                ? " (" + test.unknownLines + " line" + (test.unknownLines == 1 ? "" : "s")
                        + " of no circuit line type, the first at line " + test.firstUnknownLine + ")"
                : " (no element or options line)";
        return Issue.of(IssueCode.FILE_NOT_ALLOWED, "The file " + what + detail + ".",
                "Only circuit files (legacy text or JSON v2 with the circuitjs schema) are allowed.");
    }

    /**
     * [SP_AGA_03_09] "No content disclosure": the issues of a rejected open, reduced to codes,
     * line numbers and counts — one issue per code and severity, without element names.
     */
    static OperationResult withoutContent(OperationResult r) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, List<Integer>> lines = new LinkedHashMap<>();
        Map<String, Issue> first = new LinkedHashMap<>();
        for (Issue i : r.getIssues()) {
            String k = i.getCode().code() + "|" + i.getSeverity().wire();
            if (!counts.containsKey(k)) {
                counts.put(k, new int[1]);
                lines.put(k, new ArrayList<>());
                first.put(k, i);
            }
            counts.get(k)[0]++;
            int line = lineOf(i.getMessage());
            List<Integer> l = lines.get(k);
            if (line > 0 && !l.contains(line)) {
                l.add(line);
            }
        }
        List<Issue> out = new ArrayList<>();
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            Issue sample = first.get(e.getKey());
            int n = e.getValue()[0];
            List<Integer> l = lines.get(e.getKey());
            StringBuilder msg = new StringBuilder("The file content has ").append(n)
                    .append(n == 1 ? " problem" : " problems").append(" of type ").append(sample.getCode().code());
            if (!l.isEmpty()) {
                msg.append(l.size() == 1 ? " at line " : " at lines ");
                for (int j = 0; j < l.size() && j < MAX_LINES_LISTED; j++) {
                    msg.append(j > 0 ? ", " : "").append(l.get(j));
                }
                if (l.size() > MAX_LINES_LISTED) {
                    msg.append(" and ").append(l.size() - MAX_LINES_LISTED).append(" more");
                }
            }
            msg.append('.');
            out.add(Issue.of(sample.getCode(), sample.getSeverity(), msg.toString(),
                    "Fix the file at the reported lines; issue texts never quote the file content."));
        }
        return OperationResult.failure(out);
    }

    /** @return the line number of an issue message starting with "Line n:", else 0 */
    private static int lineOf(String message) {
        if (message == null || !message.startsWith("Line ")) {
            return 0;
        }
        int end = message.indexOf(':');
        if (end < 0) {
            return 0;
        }
        try {
            return Integer.parseInt(message.substring(5, end).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
