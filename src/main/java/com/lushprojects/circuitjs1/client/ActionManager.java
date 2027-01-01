package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_A;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_BACKSPACE;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_C;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_D;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_DELETE;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_ENTER;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_ESCAPE;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_N;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_O;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_P;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_S;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_SHIFT;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_SPACE;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_T;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_V;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_X;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_Y;
import static com.google.gwt.event.dom.client.KeyCodes.KEY_Z;

import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.dialog.Dialog;
import com.lushprojects.circuitjs1.client.dialog.ScrollValuePopup;
import com.lushprojects.circuitjs1.client.dialog.ShowLogDialog;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ScopeElm;
import com.lushprojects.circuitjs1.client.io.CircuitExporter;
import com.lushprojects.circuitjs1.client.io.CircuitFormat;
import com.lushprojects.circuitjs1.client.io.CircuitFormatRegistry;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.PathNames;

public class ActionManager extends BaseCirSimDelegate {

    /** The key of the last key press: a keypress event tells only the character. */
    private int downKeyCode;

    protected ActionManager(BaseCirSim cirSim) {
        super(cirSim);
    }

    public void onPreviewNativeEvent(Event.NativePreviewEvent e) {
        int cc = e.getNativeEvent().getCharCode();
        int t = e.getTypeInt();
        int code = e.getNativeEvent().getKeyCode();
        boolean shift = e.getNativeEvent().getShiftKey();
        boolean alt = e.getNativeEvent().getAltKey();
        boolean ctrl = e.getNativeEvent().getCtrlKey();
        boolean meta = e.getNativeEvent().getMetaKey();

        CirSim cirSim = (CirSim) this.cirSim;

        if (code == KEY_SHIFT && (t & (Event.ONKEYDOWN | Event.ONKEYUP)) != 0) {
            cirSim.setNetKey((t & Event.ONKEYDOWN) != 0 && !cirSim.dialogIsShowing());
        }

        // a push button held by its key goes back even when a dialog has opened since
        if ((t & Event.ONKEYUP) != 0)
            circuitEditor().releaseSwitchKey(code);

        if (cirSim.dialogIsShowing()) {
            ScrollValuePopup scrollValuePopup = circuitEditor().scrollValuePopup;
            if (scrollValuePopup != null && scrollValuePopup.isShowing() &&
                    (t & Event.ONKEYDOWN) != 0) {
                if (code == KEY_ESCAPE || code == KEY_SPACE)
                    scrollValuePopup.close(false);
                if (code == KEY_ENTER)
                    scrollValuePopup.close(true);
            }

            // process escape/enter for dialogs
            // multiple edit dialogs could be displayed at once, pick the one in front
            Dialog dlg = dialogManager().getShowingDialog();
            if (dlg != null && dlg.isShowing() && (t & Event.ONKEYDOWN) != 0) {
                if (code == KEY_ESCAPE)
                    dlg.closeDialog();
                if (code == KEY_ENTER)
                    dlg.enterPressed();
            } else if (code == KEY_ESCAPE && (t & Event.ONKEYDOWN) != 0 && menuManager().contextPanel != null) {
                menuManager().contextPanel.hide();
            }
            return;
        }

        if ((t & Event.ONKEYDOWN) != 0) {
            downKeyCode = code;
            if (code == KEY_ESCAPE && subcircuitView().isOpen()) {
                subcircuitView().back();
                e.cancel();
                return;
            }
            if (!ctrl && !alt && !meta && circuitEditor().pressSwitchKey(CirSim.keyText(e.getNativeEvent()), code)) {
                e.cancel();
                return;
            }
        }

        // a key given to an element does not zoom or search, unless editing is disabled
        if ((t & Event.ONKEYPRESS) != 0 && (isEditingOff() || !menuManager().shortcuts.containsKey(cc))) {
            if (cc == '-') {
                menuPerformed("key", "zoomout");
                e.cancel();
            }
            if (cc == '+' || cc == '=') {
                menuPerformed("key", "zoomin");
                e.cancel();
            }
            if (cc == '0') {
                menuPerformed("key", "zoom100");
                e.cancel();
            }
            if (cc == '/') {
                menuPerformed("key", "search");
                e.cancel();
            }
        }

        // all other shortcuts are ignored when editing disabled
        if (isEditingOff())
            return;

        if ((t & Event.ONKEYDOWN) != 0) {
            String element = menuManager().shortcuts.get(KeyNames.codeOf(code, shift, ctrl, alt, meta));
            if (element != null) {
                circuitEditor().setMouseMode(element);
                cirSim.updateToolbar();
                e.cancel();
                return;
            }

            if (code == KEY_BACKSPACE || code == KEY_DELETE) {
                ScopeManager scopeManager = scopeManager();
                if (scopeManager.scopeSelected != -1) {
                    // Treat DELETE key with scope selected as "remove scope", not delete
                    circuitEditor().pushUndo();
                    scopeManager.scopes[scopeManager.scopeSelected].setElm(null);
                    scopeManager.scopeSelected = -1;
                    cirSim.setUnsavedChanges(true);
                } else {
                    circuitEditor().doDelete(true);
                    e.cancel();
                }
            }
            if (code == KEY_ESCAPE) {
                circuitEditor().setMouseMode("Select");
                cirSim.updateToolbar();
                e.cancel();
            }

            if (ctrl || meta) {
                if (code == KEY_C) {
                    menuPerformed("key", "copy");
                    e.cancel();
                }
                if (code == KEY_X) {
                    menuPerformed("key", "cut");
                    e.cancel();
                }
                if (code == KEY_V) {
                    menuPerformed("key", "paste");
                    e.cancel();
                }
                if (code == KEY_Z) {
                    menuPerformed("key", "undo");
                    e.cancel();
                }
                if (code == KEY_Y) {
                    menuPerformed("key", "redo");
                    e.cancel();
                }
                if (code == KEY_D) {
                    menuPerformed("key", "duplicate");
                    e.cancel();
                }
                if (code == KEY_A) {
                    menuPerformed("key", "selectAll");
                    e.cancel();
                }
                if (code == KEY_P) {
                    menuPerformed("key", "print");
                    e.cancel();
                }
                if (code == KEY_N) {
                    menuPerformed("key", "newwindow");
                    e.cancel();
                }
                if (code == KEY_T) {
                    if (e.getNativeEvent().getShiftKey()) {
                        menuPerformed("key", "openlastclosedtab");
                    } else {
                        menuPerformed("key", "newtab");
                    }
                    e.cancel();
                }
                if (code == KEY_S) {
                    String cmd = (circuitInfo().filePath != null) ? "save" : "saveas";
                    menuPerformed("key", cmd);
                    e.cancel();
                }
                if (code == KEY_O) {
                    menuPerformed("key", "importfromlocalfile");
                    e.cancel();
                }
                if (code == KEY_T && e.getNativeEvent().getShiftKey()) {
                    menuPerformed("key", "openlastclosedtab");
                    e.cancel();
                }
            }
        }
        if ((t & Event.ONKEYPRESS) != 0) {
            String c = menuManager().shortcuts.get((int) KeyNames.latin((char) cc, downKeyCode));
            if (cc > 32 && cc < 127)
                e.cancel();
            if (c != null) {
                circuitEditor().setMouseMode(c);
                cirSim.updateToolbar();
                e.cancel();
            } else if (cc == 32) {
                circuitEditor().setMouseMode("Select");
                cirSim.updateToolbar();
                e.cancel();
            }
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void menuPerformed(String menu, String item) {
        MenuManager menuManager = menuManager();
        DialogManager dialogManager = dialogManager();
        ScopeManager scopeManager = scopeManager();
        CirSim cirSim = (CirSim) this.cirSim;

        boolean inside = subcircuitView().isOpen();
        if ((menu == "edit" || menu == "main" || menu == "scopes") && isEditingOff()
                && !(inside && (item == "centrecircuit" || item == "search"))) {
            if (inside) {
                Window.alert(Locale.LS("The inside of a subcircuit is shown. Go back to edit the circuit."));
                return;
            }
            Window.alert(Locale.LS("Editing disabled.  Re-enable from the Options menu."));
            return;
        }
        if (item == "help")
            dialogManager.showHelpDialog();
        if (item == "license")
            dialogManager.showLicenseDialog();
        if (item == "about")
            dialogManager.showAboutBox();
        if (item == "showlogs") {
            new ShowLogDialog(cirSim).show();
        }
        if (item == "modsetup")
            dialogManager.showModDialog();
        if (item == "importfromlocalfile") {
            circuitEditor().pushUndo();
            cirSim.loadFileInput.open();
        }
        if (item == "newwindow") {
            // [SP_DSH_02_04] another window of the program
            ShellBridge.openWindow((label, error) -> {
                if (error != null) {
                    CirSim.console("New Window: " + error.message);
                }
            });
        }
        if (item == "newtab") {
            CircuitDocument newDoc = cirSim.documentManager.createDocument();
            cirSim.documentManager.setActiveDocument(newDoc);
        }
        if (item == "openlastclosedtab") {
            cirSim.documentManager.restoreLastClosedTab();
        }
        if (item == "save") {
            doSave();
        }

        if (item == "saveas") {
            doSaveAs();
        }

        if (item == "importfromtext") {
            dialogManager.showImportFromTextDialog();
        }
        /*
         * if (item=="importfromdropbox") {
         * dialogShowing = new ImportFromDropboxDialog(this);
         * }
         */
        if (item == "exportasurl") {
            doExportAsUrl();
            cirSim.setUnsavedChanges(false);
        }
        if (item == "exportastext") {
            doExportAsText();
            cirSim.setUnsavedChanges(false);
        }
        if (item == "exportasjson") {
            doExportAsJson();
            cirSim.setUnsavedChanges(false);
        }
        if (item == "exportasspice") {
            dialogManager().showExportAsSpiceDialog(getSpiceNetlist(getActiveDocument()));
        }
        if (item == "exportasimage")
            doExportAsImage();
        if (item == "copypng") {
            doImageToClipboard();
            if (menuManager.contextPanel != null)
                menuManager.contextPanel.hide();
        }
        if (item == "exportassvg")
            cirSim.doExportAsSVG();
        if (item == "createsubcircuit")
            doCreateSubcircuit();
        if (item == "dcanalysis")
            cirSim.doDCAnalysis();
        if (item == "print")
            cirSim.doPrint();

        if ((menu == "elm" || menu == "scopepop") && menuManager.contextPanel != null)
            menuManager.contextPanel.hide();
        if (menu == "options" && item == "shortcuts") {
            dialogManager.showShortcutsDialog();
        }
        if (menu == "options" && item == "subcircuits") {
            dialogManager.showModelManagerDialog();
        }
        if (item == "search") {
            dialogManager.showSearchDialog();
        }
        if (menu == "options" && item == "other")
            circuitEditor().doEditOptions();
        if (menu == "options" && item == "mcpserver")
            dialogManager.showMcpServerDialog();
        if (item == "devtools")
            CirSim.toggleDevTools();
        if (item == "remotedebug") {
            // Generate channel ID from current timestamp for uniqueness
            String channelId = "cjs-" + System.currentTimeMillis();
            String debugUrl = "http://localhost:3030/?channel=" + channelId;
            // Open Web Viewer Dashboard in default browser
            openExternal(debugUrl);
            // Note: CircuitJS1 needs to be opened with ?remote-debug=same-channel-id to
            // connect
            Window.alert(
                    Locale.LS("Remote Debug viewer opened.\\n\\nTo connect CircuitJS1, reload with:\\n?remote-debug=")
                            + channelId);
        }
        if (item == "undo")
            circuitEditor().doUndo();
        if (item == "redo")
            circuitEditor().doRedo();

        // if the mouse is hovering over an element, and a shortcut key is pressed,
        // operate on that element (treat it like a context menu item selection)
        if (menu == "key" && circuitEditor().mouseElm != null) {
            circuitEditor().menuElm = circuitEditor().mouseElm;
            menu = "elm";
        }
        // the scope popup of an in-circuit scope acts on its menu element too (cleared below), and
        // a key pressed while a context menu is open (the pointer is on the popup, so nothing is
        // hovered) keeps the element that menu was opened on for its next item
        boolean contextMenuOpen = menuManager.contextPanel != null && menuManager.contextPanel.isShowing();
        if (menu != "elm" && menu != "scopepop" && !(menu == "key" && contextMenuOpen))
            circuitEditor().menuElm = null;

        if (item == "cut") {
            circuitEditor().doCut();
        }
        if (item == "copy") {
            circuitEditor().doCopy();
        }
        if (item == "paste") {
            // Try to paste from system clipboard first, then fallback to internal
            circuitEditor().cirSim.clipboardManager.doPasteFromSystem();
        }
        if (item == "duplicate") {
            circuitEditor().doDuplicate();
        }
        if (item == "duplicateMultiple") {
            circuitEditor().doDuplicateMultiple();
        }
        if (item == "flip")
            circuitEditor().doFlip();
        if (item == "split")
            circuitEditor().doSplit(circuitEditor().menuElm);
        if (item == "selectAll")
            circuitEditor().doSelectAll();

        if (item == "centrecircuit") {
            circuitEditor().pushViewUndo();
            renderer().centreCircuit();
        }
        if (item == "flipx")
            circuitEditor().flipX();
        if (item == "flipy")
            circuitEditor().flipY();
        if (item == "rotateleft")
            circuitEditor().rotate(false);
        if (item == "rotateright")
            circuitEditor().rotate(true);
        if (item == "stackAll")
            circuitEditor().edit(new UndoManager.EditStep(), scopeManager()::stackAll);
        if (item == "unstackAll")
            circuitEditor().edit(new UndoManager.EditStep(), scopeManager()::unstackAll);
        if (item == "combineAll")
            circuitEditor().edit(new UndoManager.EditStep(), scopeManager()::combineAll);
        if (item == "separateAll")
            circuitEditor().edit(new UndoManager.EditStep(), scopeManager()::separateAll);
        if (item == "zoomin")
            renderer().zoomCircuit(20, true);
        if (item == "zoomout")
            renderer().zoomCircuit(-20, true);
        if (item == "zoom100")
            renderer().setCircuitScale(1, true);
        if (menu == "elm" && item == "edit")
            circuitEditor().doEditElementOptions(circuitEditor().menuElm);
        if (item == "delete") {
            if (menu != "elm")
                circuitEditor().menuElm = null;
            circuitEditor().doDelete(true);
        }
        if (item == "lookinside" && circuitEditor().menuElm instanceof CustomCompositeElm) {
            subcircuitView().open((CustomCompositeElm) circuitEditor().menuElm);
        }
        if (item == "sliders")
            circuitEditor().doSliders(circuitEditor().menuElm);

        SubcircuitView.Source source = circuitEditor().menuElm == null ? null
                : subcircuitView().getScopeSource(circuitEditor().menuElm);
        if (item == "viewInScope" && source != null && scopeManager().getFreeScopeSlots() > 0) {
            circuitEditor().pushUndo();
            scopeManager().addScopeView(source.elm, source.value);
            cirSim.setUnsavedChanges(true);
        }

        if (item == "viewInFloatScope" && circuitEditor().menuElm != null) {
            circuitEditor().pushUndo();
            ScopeElm newScope = new ScopeElm(getActiveDocument(),
                    circuitEditor().snapGrid(circuitEditor().menuElm.getX() + 50),
                    circuitEditor().snapGrid(circuitEditor().menuElm.getY() + 50));
            simulator().elmList.add(newScope);
            newScope.getElementId(); // [SP_AGA_03_02] generated ID on entry
            newScope.setScopeElm(circuitEditor().menuElm);

            // need to rebuild scopeElmArr
            cirSim.needAnalyze();
            cirSim.setUnsavedChanges(true);
        }

        if (item.startsWith("addToScope") && source != null) {
            int n = Integer.parseInt(item.substring(10));
            circuitEditor().pushUndo();
            scopeManager().addToScope(n, source.elm, source.value);
            cirSim.setUnsavedChanges(true);
            scopeManager().scopeMenuSelected = -1;
        }

        if (menu == "scopepop") {
            // An in-circuit scope's menu acts on the element it was opened on (menuElm): moving the
            // pointer onto the popup leaves the canvas, which clears the hovered element (mouseElm)
            CircuitElm menuElm = circuitEditor().menuElm instanceof ScopeElm ? circuitEditor().menuElm : circuitEditor().mouseElm;
            circuitEditor().menuElm = null;
            Scope s;
            if (scopeManager().menuScope != -1)
                s = scopeManager().scopes[scopeManager().menuScope];
            else if (menuElm instanceof ScopeElm)
                s = ((ScopeElm) menuElm).elmScope;
            else
                return;
            // without a free docked-scope slot Dock changes nothing: no undo step
            if (item == "dock" && scopeManager().menuScope == -1
                    && scopeManager().getScopeCount() >= scopeManager().getMaxScopes())
                return;
            if (item == "scopecsv" || item == "scopepng" || item == "scopesvg") {
                exportScope(s, item);
                return;
            }
            // the dialog pushes its own step, a reset of the curves is none
            if (item != "properties" && item != "reset")
                circuitEditor().pushUndo();

            if (item == "dock" && scopeManager().menuScope == -1) {
                scopeManager().dockScope(menuElm);
                // remove exactly this element: doDelete would take the selection instead, if
                // any, and leave a ScopeElm without its scope behind
                if (((ScopeElm) menuElm).elmScope == null) {
                    circuitEditor().forgetElement(menuElm);
                    menuElm.delete();
                    simulator().elmList.remove(menuElm);
                    cirSim.needAnalyze();
                    cirSim.setUnsavedChanges(true);
                }
            }
            if (item == "undock") {
                CircuitElm elm = s.getCircuitElm();
                ScopeElm newScope = new ScopeElm(getActiveDocument(),
                        circuitEditor().snapGrid(elm.getX() + 50),
                        circuitEditor().snapGrid(elm.getY() + 50));
                scopeManager().undockScope(newScope);

                cirSim.needAnalyze(); // need to rebuild scopeElmArr
            }
            if (item == "remove")
                s.setElm(null); // setupScopes() will clean this up
            if (item == "removeplot")
                s.removePlot(menuManager.menuPlot);
            if (item == "speed2")
                s.speedUp();
            if (item == "speed1/2")
                s.slowDown();
            // if (item=="scale")
            // scopes[menuScope].adjustScale(.5);
            if (item == "maxscale")
                s.maxScale();
            if (item == "stack")
                scopeManager.stackScope(scopeManager.menuScope);
            if (item == "unstack")
                scopeManager.unstackScope(scopeManager.menuScope);
            if (item == "combine")
                scopeManager.combineScope(scopeManager.menuScope);
            if (item == "selecty")
                s.selectY();
            if (item == "reset")
                s.resetGraph(true);
            if (item == "properties")
                s.properties();
            else if (item != "reset")
                cirSim.setUnsavedChanges(true); // every other item changes what a save writes

            simulator().deleteUnusedScopeElms();
        }
        if (menu == "circuits" && item.indexOf("setup ") == 0) {
            // Create new tab
            CircuitDocument newDoc = cirSim.documentManager.createDocument();
            cirSim.documentManager.setActiveDocument(newDoc);

            circuitEditor().pushUndo();
            int sp = item.indexOf(' ', 6);
            getActiveDocument().circuitLoader.readSetupFile(item.substring(6, sp), item.substring(sp + 1));
        }
        if (item == "newblankcircuit") {
            // Create new tab
            CircuitDocument newDoc = cirSim.documentManager.createDocument();
            cirSim.documentManager.setActiveDocument(newDoc);

            circuitEditor().pushUndo();
            getActiveDocument().circuitLoader.readSetupFile("blank.txt", "Blank Circuit");
        }

        // if (ac.indexOf("setup ") == 0) {
        // pushUndo();
        // readSetupFile(ac.substring(6),
        // ((MenuItem) e.getSource()).getLabel());
        // }

        // IES: Moved from itemStateChanged()
        if (menu == "main") {
            if (menuManager.contextPanel != null)
                menuManager.contextPanel.hide();

            circuitEditor().setMouseMode(item);

            cirSim.updateToolbar();

        }
        if (item == "fullscreen") {
            if (!Graphics.isFullScreen) {
                Graphics.viewFullScreen();
                cirSim.setSlidersDialogHeight();
            } else {
                Graphics.exitFullScreen();
                renderer().centreCircuit();
                cirSim.setSlidersDialogHeight();
            }
        }

        cirSim.repaint();
    }

    void doExportAsUrl() {
        String dump = dumpCircuit();
        dialogManager().showExportAsUrlDialog(dump);
    }

    void doExportAsText() {
        String dump = dumpCircuit();
        dialogManager().showExportAsTextDialog(dump);
    }

    void doExportAsJson() {
        String dump = dumpCircuit("json");
        dialogManager().showExportAsJsonDialog(dump);
    }

    /**
     * [SP_FBR_02_05] Save: writes to the document's file, or asks for one. The document counts as
     * saved only after the write.
     */
    private void doSave() {
        final CircuitInfo info = circuitInfo();
        final String path = info.filePath;
        if (!ShellBridge.isAvailable()) {
            downloadCircuit(path);
            return;
        }
        if (path == null || !PathNames.isAbsolute(path) || path.contains(":\\fakepath\\")) {
            doSaveAs();
            return;
        }
        if (info.savePending) {
            return;
        }
        final CircuitDocument doc = getActiveDocument();
        info.savePending = true;
        info.checkFileChangedOutside(changedOutside -> {
            info.savePending = false;
            // the document may have been closed while the file was compared: nothing is written
            if (!isOpen(doc)) {
                return;
            }
            // the document was linked to another file while this one was compared (an agent's
            // saveFile does not wait for a Save): the file asked for is no longer its file
            if (!path.equals(info.filePath)) {
                return;
            }
            if (changedOutside && !Window.confirm(PathNames.baseName(path) + ": "
                    + Locale.LS("the file on disk differs from the one this circuit was opened from or saved to. Overwrite it?"))) {
                return;
            }
            saveTo(doc, path);
        });
    }

    /** [SP_FBR_02_05] Save As: asks for a path; a cancelled dialog changes nothing. */
    private void doSaveAs() {
        CirSim cirSim = (CirSim) this.cirSim;
        if (!ShellBridge.isAvailable()) {
            downloadCircuit(null);
            return;
        }
        final CircuitDocument doc = getActiveDocument();
        ShellBridge.chooseSave(cirSim.getLastFileName(), (path, error) -> {
            if (error != null) {
                // busy: the window already shows a dialog, which the user answers
                if (!error.is(ShellBridge.BUSY)) {
                    reportSaveFailure(error.message);
                }
                return;
            }
            // the document may have been closed or left for another tab while the dialog was open
            if (path != null && isOpen(doc)) {
                saveTo(doc, path);
            }
        });
    }

    private boolean isOpen(CircuitDocument doc) {
        return ((CirSim) cirSim).documentManager.getDocuments().contains(doc);
    }

    /** The browser build can only start a download; the document counts as saved without proof. */
    private void downloadCircuit(String path) {
        CirSim cirSim = (CirSim) this.cirSim;
        sealTransaction(getActiveDocument());
        if (path != null) {
            CirSim.nodeSave(path, dumpCircuit());
        } else {
            CirSim.nodeSaveAs(dumpCircuit(), cirSim.getLastFileName());
        }
        cirSim.setUnsavedChanges(false);
    }

    /** [SP_AGA_04_01] any save of the document seals an open agent transaction first */
    private void sealTransaction(CircuitDocument doc) {
        doc.undoManager.sealTransaction();
        cirSim.enableUndoRedo();
    }

    /**
     * [SP_FBR_02_05] Writes the open document {@code doc} to {@code path}; the format follows the
     * extension. The answers come later: until the last one no second Save of the document
     * starts. A failure is told to the user and the document stays modified; when the document
     * was closed meanwhile the write still completes and its answer is dropped.
     */
    private void saveTo(final CircuitDocument doc, final String path) {
        final CirSim cirSim = (CirSim) this.cirSim;
        final CircuitInfo info = doc.circuitInfo;
        if (info.savePending) {
            // a path was chosen while another Save of the document still waits: say so
            reportSaveFailure(Locale.LS("another save of this circuit is still in progress. Try again."));
            return;
        }
        final String content = DocumentScope.call(cirSim, doc, () -> {
            sealTransaction(doc);
            return dumpCircuit(path.toLowerCase().endsWith(".json") ? "json" : CircuitFormatRegistry.DEFAULT_FORMAT_ID);
        });
        final int changes = info.getChangeCount();
        info.savePending = true;
        ShellBridge.stat(path, (existing, statError) -> {
            if (statError != null && !statError.is(ShellBridge.NOT_FOUND)) {
                info.savePending = false;
                reportSaveFailure(statError.message);
                return;
            }
            // the order stat -> write is the check the write relies on (expectedRealPath)
            ShellBridge.write(path, content, existing != null ? existing.realPath : null, (written, writeError) -> {
                info.savePending = false;
                if (writeError != null) {
                    reportSaveFailure(writeError.message);
                } else if (isOpen(doc)) {
                    // a change made while the write waited is not in the file: the document stays modified
                    DocumentScope.run(cirSim, doc,
                            () -> cirSim.setFileState(written.path, content, info.getChangeCount() != changes));
                }
            });
        });
    }

    private void reportSaveFailure(String reason) {
        cirSim.log("Save failed: " + reason);
        Window.alert(Locale.LS("The file was not saved:") + " " + reason);
    }

    /** [SP_SCP_02_10] Saves what the scope shows as a file; the circuit does not change. */
    private void exportScope(Scope s, String item) {
        if (item == "scopecsv") {
            CirSim.downloadFile(ScopeExport.fileName(".csv"), "text/csv", s.getTracesAsCsv());
        } else if (item == "scopepng") {
            CirSim.downloadImage(ScopeExport.fileName(".png"), s.getPicture().getCanvasElement());
        } else {
            ((CirSim) cirSim).loadCanvas2Svg(
                    () -> CirSim.downloadFile(ScopeExport.fileName(".svg"), "image/svg+xml", s.getPictureAsSvg()),
                    () -> Window.alert("Can't load canvas2svg.js."));
        }
    }

    void doExportAsImage() {
        dialogManager().showExportAsImageDialog(CirSim.CAC_IMAGE);
    }

    void doImageToClipboard() {
        Canvas cv = renderer().getCircuitAsCanvas(CirSim.CAC_IMAGE);
        CirSim.clipboardWriteImage(cv.getCanvasElement());
    }

    void doCreateSubcircuit() {
        cirSim.dialogManager.showEditCompositeModelDialog(null);
    }

    public void importCircuitFromText(String circuitText, boolean subcircuitsOnly) {
        int flags = subcircuitsOnly ? (CircuitConst.RC_SUBCIRCUITS | CircuitConst.RC_RETAIN) : 0;
        if (circuitText != null) {
            getActiveDocument().circuitLoader.readCircuit(circuitText, flags);
            CirSim cirSim = (CirSim) this.cirSim;
            cirSim.allowSave(false);
            circuitInfo().filePath = null;
            circuitInfo().fileName = null;
            CirSim.changeWindowTitle(false);
        }
    }

    /** [SP_IOF_02_09] The circuit of a document as a SPICE netlist, named after its file. */
    public static SpiceNetlist getSpiceNetlist(CircuitDocument document) {
        String fileName = document.circuitInfo.getFileName();
        return new SpiceNetlist(document, fileName == null || fileName.isEmpty() ? "Circuit" : fileName);
    }

    /**
     * Dump circuit in specified format.
     * 
     * @param formatId Format identifier (e.g., "text", "json")
     * @return Circuit data as string
     */
    public String dumpCircuit(String formatId) {
        CircuitFormat format = CircuitFormatRegistry.getById(formatId);
        if (format == null || format.isReadOnly()) {
            format = CircuitFormatRegistry.getDefault();
        }
        CircuitExporter exporter = format.createExporter();
        return exporter.export(getActiveDocument());
    }

    /**
     * Dump circuit in specified format with simulation state.
     * 
     * @param formatId Format identifier (e.g., "text", "json")
     * @return Circuit data as string with simulation state
     */
    public String dumpCircuitWithState(String formatId) {
        CircuitFormat format = CircuitFormatRegistry.getById(formatId);
        if (format == null || format.isReadOnly()) {
            format = CircuitFormatRegistry.getDefault();
        }
        CircuitExporter exporter = format.createExporter();
        return exporter.export(getActiveDocument(), true);
    }

    /**
     * Dump circuit in default (text) format.
     * 
     * @return Circuit data as string
     */
    public String dumpCircuit() {
        return dumpCircuit(CircuitFormatRegistry.DEFAULT_FORMAT_ID);
    }

    /**
     * Dump simulation options header in text format.
     * Used by CircuitEditor for copy/paste operations.
     * 
     * @return Options line starting with '$'
     */
    public String dumpOptions() {
        CirSim cirSim = (CirSim) this.cirSim;
        MenuManager menuManager = menuManager();
        CircuitSimulator simulator = simulator();

        // Build flags bitmask
        int flags = 0;
        flags |= menuManager.dotsCheckItem.getState() ? 1 : 0; // Bit 0: Show dots
        flags |= menuManager.smallGridCheckItem.getState() ? 2 : 0; // Bit 1: Small grid
        flags |= menuManager.voltsCheckItem.getState() ? 0 : 4; // Bit 2: Hide volts (inverted)
        flags |= menuManager.powerCheckItem.getState() ? 8 : 0; // Bit 3: Show power
        flags |= menuManager.showValuesCheckItem.getState() ? 0 : 16; // Bit 4: Hide values (inverted)
        flags |= simulator.adjustTimeStep ? 64 : 0; // Bit 6: Auto time step
        flags |= simulator.operatingPointOnReset ? 128 : 0; // Bit 7: DC operating point on reset

        return CircuitElm.dumpValues(
                "$",
                flags,
                simulator.maxTimeStep,
                cirSim.getIterCount(),
                cirSim.currentBar.getValue(),
                ColorSettings.get().getVoltageRange(),
                cirSim.powerBar.getValue(),
                simulator.minTimeStep);
    }

    /**
     * [SP_DSH_02_05] Opens an address outside the program: in the user's browser through the
     * shell, in a new tab of the browser when the page has no shell.
     */
    static void openExternal(final String url) {
        if (!ShellBridge.isAvailable()) {
            Window.open(url, "_blank", "");
            return;
        }
        ShellBridge.openExternal(url, (done, error) -> {
            if (error != null) {
                CirSim.console("The address was not opened (" + url + "): " + error.message);
            }
        });
    }
}
