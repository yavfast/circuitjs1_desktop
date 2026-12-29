package com.lushprojects.circuitjs1.client;

import java.util.Stack;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.google.gwt.storage.client.Storage;
import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONParser;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.json.client.JSONValue;
import com.google.gwt.user.client.Timer;
import com.lushprojects.circuitjs1.client.solver.SolverMode;

public class DocumentManager {

    public interface DocumentManagerListener {
        void onDocumentAdded(CircuitDocument document);
        void onDocumentRemoved(CircuitDocument document);
        void onActiveDocumentChanged(CircuitDocument oldDocument, CircuitDocument newDocument);
        void onDocumentTitleChanged(CircuitDocument document);
    }

    /**
     * Maximum number of closed tabs kept for "Open Last Closed Tab". Each entry is a full
     * circuit dump, so the oldest entries are dropped first.
     */
    static final int MAX_CLOSED_TABS = 20;

    private final BaseCirSim cirSim;
    private final List<CircuitDocument> documents = new ArrayList<>();
    private CircuitDocument activeDocument;
    private final Stack<String> closedTabsHistory = new Stack<>();
    private final List<DocumentManagerListener> listeners = new ArrayList<>();
    private final Timer saveTimer = new Timer() {
        @Override
        public void run() {
            saveSession();
        }
    };

    DocumentManager(BaseCirSim cirSim) {
        this.cirSim = cirSim;
    }

    public void addListener(DocumentManagerListener listener) {
        listeners.add(listener);
    }

    public void removeListener(DocumentManagerListener listener) {
        listeners.remove(listener);
    }

    public CircuitDocument createDocument() {
        CircuitDocument document = new CircuitDocument(cirSim);
        documents.add(document);
        notifyDocumentAdded(document);
        return document;
    }

    /**
     * [SP_DOC_02_09] The document for a circuit the user opens: the active one while it is blank,
     * else a new one, which becomes active.
     */
    CircuitDocument documentForNewCircuit() {
        if (isActiveBlank()) {
            return activeDocument;
        }
        CircuitDocument document = createDocument();
        setActiveDocument(document);
        return document;
    }

    /** @return whether the active document has no elements, changes or file name and waits for no example */
    boolean isActiveBlank() {
        CircuitInfo info = activeDocument.circuitInfo;
        return activeDocument.simulator.elmList.isEmpty() && !info.isModified()
                && !activeDocument.circuitLoader.isLoading()
                && (info.fileName == null || info.fileName.isEmpty());
    }

    public void closeDocument(CircuitDocument document) {
        if (document == null || !documents.contains(document)) {
            return;
        }
        // [SP_AGA_04_02] closing a document (tab close, agent closeDocument with discardChanges)
        // ends its agent run as cancelled first
        document.cancelAgentRun();
        cancelWorkingCopies(document);
        document.circuitEditor.releaseSwitchKeys();

        // Save to history. A background document is dumped inside a scoped silent bind, so
        // closing it does not switch the visible tab (SP_AGA_02_02, SP_AGA_03_08).
        String dump = dumpDocument(document);
        closedTabsHistory.push(dump);
        if (closedTabsHistory.size() > MAX_CLOSED_TABS) {
            // Stack extends Vector: index 0 is the oldest entry
            closedTabsHistory.subList(0, closedTabsHistory.size() - MAX_CLOSED_TABS).clear();
        }

        // Stop the simulation loop to prevent memory leaks
        document.dispose();

        int index = documents.indexOf(document);
        documents.remove(document);
        notifyDocumentRemoved(document);

        if (document == activeDocument) {
            if (documents.isEmpty()) {
                // If no documents left, create a new blank one
                CircuitDocument newDoc = createDocument();
                setActiveDocument(newDoc);
            } else {
                // Select the nearest document
                int newIndex = Math.min(index, documents.size() - 1);
                setActiveDocument(documents.get(newIndex));
            }
        }
    }

    /**
     * Removes a background document that was created for an operation which then failed
     * (a rejected agent {@code openFile} into a new document, [SP_AGA_02_14]): unlike
     * {@link #closeDocument} it keeps no closed-tab dump, since the document never held content
     * of its own. The active document cannot be discarded.
     */
    public void discardDocument(CircuitDocument document) {
        if (document == null || document == activeDocument || !documents.contains(document)) {
            return;
        }
        document.cancelAgentRun();
        cancelWorkingCopies(document);
        document.dispose();
        documents.remove(document);
        notifyDocumentRemoved(document);
    }

    /** Hidden copies in use and what they are copies of; {@link DocumentScope} binds them like a background document. */
    private final Map<CircuitDocument, CircuitDocument> workingCopies = new HashMap<>();

    /** [SP_AGA_02_10] What a working copy starts from: a document at one moment. */
    public static final class CopySource {
        private final CircuitDocument document;
        private final UndoManager.UndoItem state;
        private final SolverMode solverOverride;

        private CopySource(CircuitDocument document, UndoManager.UndoItem state) {
            this.document = document;
            this.state = state;
            solverOverride = document.getSolverOverride();
        }
    }

    /** @return {@code document} as it is now, for any number of working copies */
    public CopySource copySource(CircuitDocument document) {
        return DocumentScope.call((CirSim) cirSim, document,
                () -> new CopySource(document, document.undoManager.captureState()));
    }

    /**
     * [SP_AGA_02_10] A hidden copy of a document: circuit, element IDs, own models, options and
     * solver mode. It has no tab, no handle and is never saved; what is done to it does not reach
     * the document. Closing the document cancels a run of the copy. The caller ends the copy with
     * {@link #closeWorkingCopy}.
     */
    public CircuitDocument openWorkingCopy(CopySource source) {
        CircuitDocument copy = CircuitDocument.createScratch(cirSim);
        copy.setSolverOverride(source.solverOverride);
        workingCopies.put(copy, source.document);
        int divisions = Scope.lastManDivisions;
        try {
            DocumentScope.run((CirSim) cirSim, copy, () -> copy.undoManager.restoreState(source.state));
        } catch (RuntimeException e) {
            closeWorkingCopy(copy);
            throw e;
        } finally {
            Scope.lastManDivisions = divisions; // the scopes of the copy are no choice of the user
        }
        return copy;
    }

    public void closeWorkingCopy(CircuitDocument copy) {
        if (workingCopies.remove(copy) != null) {
            copy.dispose();
        }
    }

    /** {@code document} goes: the runs of its working copies end. */
    private void cancelWorkingCopies(CircuitDocument document) {
        for (Map.Entry<CircuitDocument, CircuitDocument> e : new HashMap<>(workingCopies).entrySet()) {
            if (e.getValue() == document) {
                e.getKey().cancelAgentRun();
            }
        }
    }

    /** @return true for an open document and for a working copy in use */
    public boolean isOpen(CircuitDocument document) {
        return documents.contains(document) || workingCopies.containsKey(document);
    }

    public void restoreLastClosedTab() {
        if (closedTabsHistory.isEmpty()) {
            return;
        }
        String dump = closedTabsHistory.pop();
        CircuitDocument newDoc = createDocument();
        setActiveDocument(newDoc);
        newDoc.circuitLoader.readCircuit(dump);
        newDoc.undoManager.resetAndSeedFromCurrentCircuit();
        cirSim.enableUndoRedo();
        cirSim.updateToolbar();
    }

    /** @return the closed-tab dumps, oldest first (live-harness diagnostic for [SP_AGA_03_08] R2) */
    public List<String> getClosedTabDumps() {
        return new ArrayList<>(closedTabsHistory);
    }

    public boolean hasClosedTabs() {
        return !closedTabsHistory.isEmpty();
    }

    /** @return true if any open document has unsaved changes */
    public boolean hasModifiedDocuments() {
        for (CircuitDocument doc : documents) {
            if (doc.circuitInfo.isModified()) {
                return true;
            }
        }
        return false;
    }

    public void setInitialDocument(CircuitDocument doc) {
        this.activeDocument = doc;
        cirSim.bindDocument(doc);
    }

    public void setActiveDocument(CircuitDocument document) {
        if (document == null) {
            throw new IllegalArgumentException("document must not be null");
        }

        if (document == activeDocument) {
            return;
        }

        if (!documents.contains(document)) {
            documents.add(document);
            notifyDocumentAdded(document);
        }

        if (activeDocument != null) {
            activeDocument.saveUIState(cirSim.menuManager, (CirSim)cirSim);
        }

        CircuitDocument oldDocument = activeDocument;
        activeDocument = document;
        cirSim.bindDocument(document);
        
        document.restoreUIState(cirSim.menuManager, (CirSim)cirSim);
        // the Undo/Redo items (enabled state, "Undo: <comment>" labels) follow the new tab
        if (cirSim.menuManager != null && cirSim.menuManager.undoItem != null) {
            cirSim.enableUndoRedo();
            cirSim.updateToolbar();
        }
        
        notifyActiveDocumentChanged(oldDocument, document);
        
        // Update window title and UI
        if (cirSim instanceof CirSim) {
            ((CirSim)cirSim).setUnsavedChanges(document.circuitInfo.isModified());
            ((CirSim)cirSim).needAnalyze(); // Re-analyze/repaint
        }

        // Make keyboard shortcuts work immediately after switching tabs.
        // (Without explicit focus, keypress events may not reach the app until the user clicks.)
        new Timer() {
            @Override
            public void run() {
                if (cirSim.renderer.getCanvas() != null) {
                    cirSim.renderer.getCanvas().setFocus(true);
                }
            }
        }.schedule(1);
    }

    public CircuitDocument getActiveDocument() {
        return activeDocument;
    }

    /**
     * Silent bind of {@code document} as the bound document of the session: swaps this manager's
     * and {@code BaseCirSim}'s active-document fields only — no listener notification, no
     * {@code setActive}, no UI-state save/restore. The visible tab does not change.
     * Only {@link DocumentScope} calls it; it saves and restores the session UI around the swap
     * and always swaps back (PL_AGA_DEC_01).
     */
    void swapActiveSilently(CircuitDocument document) {
        if (document == null) {
            throw new IllegalArgumentException("document must not be null");
        }
        activeDocument = document;
        cirSim.swapDocumentSilently(document);
    }

    public List<CircuitDocument> getDocuments() {
        return Collections.unmodifiableList(documents);
    }

    /** @return the document's title without the modified marker: file name, display title or "Untitled" */
    public String getDocumentTitle(CircuitDocument doc) {
        String name = doc.circuitInfo.fileName;
        if (name == null || name.isEmpty()) {
            name = doc.getDisplayTitle();
        }
        if (name == null || name.isEmpty()) {
            name = "Untitled";
        }
        return name;
    }

    public String getTabTitle(CircuitDocument doc) {
        String name = getDocumentTitle(doc);
        if (doc.circuitInfo.isModified()) {
            name += "*";
        }
        return name;
    }

    public void notifyTitleChanged(CircuitDocument doc) {
        notifyDocumentTitleChanged(doc);
        scheduleSave();
    }

    /**
     * [SP_FBR_02_05] A restored document whose file holds another text than the document last read
     * or wrote counts as modified. The file answers later ([SP_DSH_02_02]).
     */
    private void markWhenFileChangedOutside(final CircuitDocument doc) {
        final CircuitInfo info = doc.circuitInfo;
        info.checkFileChangedOutside(changedOutside -> {
            if (!changedOutside || info.isModified() || !documents.contains(doc)) {
                return;
            }
            if (cirSim.getActiveDocument() == doc) {
                // also the window title
                cirSim.setUnsavedChanges(true);
            } else {
                info.setModified(true);
                notifyTitleChanged(doc);
            }
        });
    }

    private void notifyDocumentAdded(CircuitDocument doc) {
        for (DocumentManagerListener listener : listeners) {
            listener.onDocumentAdded(doc);
        }
        scheduleSave();
    }

    private void notifyDocumentRemoved(CircuitDocument doc) {
        for (DocumentManagerListener listener : listeners) {
            listener.onDocumentRemoved(doc);
        }
        scheduleSave();
    }

    private void notifyActiveDocumentChanged(CircuitDocument oldDoc, CircuitDocument newDoc) {
        for (DocumentManagerListener listener : listeners) {
            listener.onActiveDocumentChanged(oldDoc, newDoc);
        }
        scheduleSave();
    }

    private void notifyDocumentTitleChanged(CircuitDocument doc) {
        for (DocumentManagerListener listener : listeners) {
            listener.onDocumentTitleChanged(doc);
        }
    }

    private void scheduleSave() {
        saveTimer.cancel();
        saveTimer.schedule(1000); // Debounce 1s
    }

    /**
     * Dumps a document in the default format. An inactive document is dumped inside a scoped
     * silent bind ({@link DocumentScope}), with its own options, transform and hint applied to the
     * session widgets the exporters read, so it is not saved with the active tab's settings and
     * the active tab's simulation loop, sliders and widgets are left alone.
     */
    private String dumpDocument(CircuitDocument doc) {
        return DocumentScope.call((CirSim) cirSim, doc, () -> cirSim.actionManager.dumpCircuit());
    }

    public void saveSession() {
        Storage storage = Storage.getLocalStorageIfSupported();
        if (storage == null) return;

        JSONArray docsArray = new JSONArray();
        for (int i = 0; i < documents.size(); i++) {
            CircuitDocument doc = documents.get(i);
            JSONObject docObj = new JSONObject();
            docObj.put("title", new JSONString(getTabTitle(doc)));
            
            if (doc.circuitInfo.fileName != null) {
                docObj.put("fileName", new JSONString(doc.circuitInfo.fileName));
            }
            if (doc.circuitInfo.filePath != null) {
                docObj.put("filePath", new JSONString(doc.circuitInfo.filePath));
                if (doc.circuitInfo.fileStamp != null) {
                    docObj.put("fileStamp", new JSONString(doc.circuitInfo.fileStamp));
                }
            }
            if (doc.circuitInfo.isModified()) {
                docObj.put("modified", new JSONString("true"));
            }
            if (doc.circuitInfo.lastFileName != null) {
                docObj.put("lastFileName", new JSONString(doc.circuitInfo.lastFileName));
            }
            if (doc.getDisplayTitle() != null) {
                docObj.put("displayTitle", new JSONString(doc.getDisplayTitle()));
            }
            
            String dump = dumpDocument(doc);
            
            docObj.put("data", new JSONString(dump));
            if (doc == activeDocument) {
                docObj.put("active", new JSONString("true"));
            }
            docsArray.set(i, docObj);
        }
        
        try {
            storage.setItem("circuitjs_tabs_session", docsArray.toString());
        } catch (Exception e) {
            CirSim.console("Failed to save session: " + e.getMessage());
        }
    }

    public boolean restoreSession() {
        Storage storage = Storage.getLocalStorageIfSupported();
        if (storage == null) return false;

        String sessionData = storage.getItem("circuitjs_tabs_session");
        if (sessionData == null || sessionData.isEmpty()) return false;

        try {
            JSONValue jsonVal = JSONParser.parseStrict(sessionData);
            JSONArray docsArray = jsonVal.isArray();
            if (docsArray == null || docsArray.size() == 0) return false;

            // Clear existing documents if any (though usually empty at start)
            // But we might have created one default document.
            // If we have only one empty document, we can reuse it or remove it.
            
            boolean first = true;
            CircuitDocument activeDocToSet = null;

            for (int i = 0; i < docsArray.size(); i++) {
                JSONObject docObj = docsArray.get(i).isObject();
                if (docObj == null) continue;

                String data = docObj.get("data").isString().stringValue();
                // String title = docObj.get("title").isString().stringValue(); // Title is derived from data/filename usually

                CircuitDocument doc;
                if (first && documents.size() == 1) {
                    // Reuse the initial empty document
                    doc = documents.get(0);
                    first = false;
                } else {
                    doc = createDocument();
                }
                
                // We must make the document active to load it correctly because CircuitLoader interacts with global UI
                setActiveDocument(doc);
                doc.circuitLoader.readCircuit(data);
                
                if (docObj.containsKey("fileName")) {
                    doc.circuitInfo.fileName = docObj.get("fileName").isString().stringValue();
                }
                if (docObj.containsKey("filePath")) {
                    doc.circuitInfo.filePath = docObj.get("filePath").isString().stringValue();
                    if (docObj.containsKey("fileStamp")) {
                        doc.circuitInfo.fileStamp = docObj.get("fileStamp").isString().stringValue();
                    }
                }
                // [SP_FBR_02_05] the restored content is in no file, or not what its file holds
                doc.circuitInfo.setModified(docObj.containsKey("modified"));
                if (!doc.circuitInfo.isModified() && doc.circuitInfo.filePath != null) {
                    markWhenFileChangedOutside(doc);
                }
                if (docObj.containsKey("lastFileName")) {
                    doc.circuitInfo.lastFileName = docObj.get("lastFileName").isString().stringValue();
                }
                if (docObj.containsKey("displayTitle")) {
                    doc.setDisplayTitle(docObj.get("displayTitle").isString().stringValue());
                }
                
                notifyTitleChanged(doc);
                
                if (docObj.containsKey("active")) {
                    activeDocToSet = doc;
                }
            }

            if (activeDocToSet != null) {
                setActiveDocument(activeDocToSet);
            } else if (!documents.isEmpty()) {
                setActiveDocument(documents.get(0));
            }
            // the names were restored after the activation that set the window title
            CirSim.changeWindowTitle(activeDocument.circuitInfo.isModified());

            return true;

        } catch (Exception e) {
            CirSim.console("Failed to restore session: " + e.getMessage());
            return false;
        }
    }
}
