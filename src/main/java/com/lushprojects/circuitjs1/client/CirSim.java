/*
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client;

// GWT conversion (c) 2015 by Iain Sharp

// For information about the theory behind this, see Electronic Circuit & System Simulation Methods by Pillage
// or https://github.com/sharpie7/circuitjs1/blob/master/INTERNALS.md

import com.google.gwt.json.client.JSONArray;
import com.google.gwt.json.client.JSONBoolean;
import com.google.gwt.json.client.JSONNumber;
import com.google.gwt.json.client.JSONObject;
import com.google.gwt.json.client.JSONString;
import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.core.client.Callback;
import com.google.gwt.core.client.GWT;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.core.client.JsArray;
import com.google.gwt.core.client.JsArrayString;
import com.google.gwt.core.client.Scheduler;
import com.google.gwt.core.client.ScriptInjector;
import com.google.gwt.dom.client.CanvasElement;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.MetaElement;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Node;
import com.google.gwt.dom.client.NodeList;
import com.google.gwt.dom.client.Style.Unit;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ContextMenuEvent;
import com.google.gwt.event.logical.shared.ResizeEvent;
import com.google.gwt.event.logical.shared.ResizeHandler;
import com.google.gwt.http.client.URL;
import com.google.gwt.user.client.DOM;
import com.google.gwt.user.client.Element;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.Event.NativePreviewEvent;
import com.google.gwt.user.client.Event.NativePreviewHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.Window.ClosingEvent;
import com.google.gwt.user.client.ui.DockLayoutPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.MenuBar;
import com.google.gwt.user.client.ui.MenuItem;
import com.google.gwt.user.client.ui.RootLayoutPanel;
import com.google.gwt.user.client.ui.RootPanel;
import com.lushprojects.circuitjs1.client.agent.AgentJsBridge;
import com.lushprojects.circuitjs1.client.dialog.ControlsDialog;
import com.lushprojects.circuitjs1.client.dialog.SlidersDialog;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.ExtVoltageElm;
import com.lushprojects.circuitjs1.client.element.LabeledNodeElm;
import com.lushprojects.circuitjs1.client.io.CircuitContentTest;
import com.lushprojects.circuitjs1.client.io.ImportReport;
import com.lushprojects.circuitjs1.client.run.UserRun;
import com.lushprojects.circuitjs1.client.ui.tabs.TabBarPanel;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.PathNames;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("deprecation")
public class CirSim extends BaseCirSim implements NativePreviewHandler {

    public static int MENU_BAR_HEIGHT = 30;
    public static int TOOLBAR_HEIGHT = 40;
    public static int TAB_BAR_HEIGHT = 28;
    private static final int SUBCIRCUIT_BAR_HEIGHT = 28;
    public static int INFO_WIDTH = 160;

    Toolbar toolbar;
    TabBarPanel tabBarPanel;
    private SubcircuitBar subcircuitBar;

    DockLayoutPanel layoutPanel;

    public ControlsDialog controlsDialog;
    public SlidersDialog slidersDialog;
    /** Session state of the in-app MCP server (PL_MCP); updated through AgentJsBridge. */
    public final McpServerStatus mcpServerStatus = new McpServerStatus();

    /** [SP_APC_01_05] The text last accepted by the "Run for" dialog; not saved between sessions. */
    String lastRunForSpan = "100 ms";

    public Label powerLabel;
    public Scrollbar speedBar;
    public Scrollbar currentBar;
    public Scrollbar powerBar;
    public Scrollbar timeStepBar;


    private static CirSim theSim;

    private final CircuitDocument.SimulationStateListener stateListener = new CircuitDocument.SimulationStateListener() {
        @Override
        public void onSimulationStateChanged(boolean isRunning, String errorMessage) {
            if (toolbar != null) {
                toolbar.updateRunStopButton();
            }
        }
    };

    static native float devicePixelRatio() /*-{
        return window.devicePixelRatio;
    }-*/;

    void redrawCanvasSize() {
        layoutPanel.setWidgetSize(menuManager.menuBar, MENU_BAR_HEIGHT);
        if (MENU_BAR_HEIGHT < 30)
            menuManager.menuBar.addStyleName("modSmallMenuBar");
        else
            menuManager.menuBar.removeStyleName("modSmallMenuBar");
        setCanvasSize(0, 0);
        repaint();
    }

    native boolean isMobile(Element element) /*-{
        if (!element)
            return false;
        var style = getComputedStyle(element);
        return style.display != 'none';
    }-*/;

    public void setCanvasSize(int width, int height) {
        if (width == 0 || height == 0) {
            width = RootLayoutPanel.get().getOffsetWidth();
            height = RootLayoutPanel.get().getOffsetHeight();

            height = height - (getActiveDocument().circuitInfo.hideMenu ? 0 : MENU_BAR_HEIGHT);
            height -= TAB_BAR_HEIGHT;
            if (subcircuitBar != null && !subcircuitBar.isEmpty()) {
                height -= SUBCIRCUIT_BAR_HEIGHT;
            }

            if (menuManager.toolbarCheckItem.getState()) {
                height -= TOOLBAR_HEIGHT;
            }
        }

        super.setCanvasSize(width, height);
    }

    native String decompress(String dump) /*-{
        return $wnd.LZString.decompressFromEncodedURIComponent(dump);
    }-*/;

    /** [SP_MCP_02_05] Stops the in-app MCP server (listener and instance record); File → Exit calls it. */
    public void stopMcpServer() {
        AgentJsBridge.stopMcpServer();
    }

    public static void executeJS(String js) {
        ScriptInjector.fromString(js)
                .setWindow(ScriptInjector.TOP_WINDOW)
                .inject();
    }

    public static native float getDefaultScale() /*-{
		try {
			var scrWidth = $wnd.screen.width;
			var defaultScale = 1.0;
			// TODO:
			return defaultScale;
		} catch (e) {
			console.warn('Failed to get screen info:', e);
			return 1.0; // Fallback for any errors
		}
	}-*/;

    public static native void setSidebarAnimation(String duration, String speedcurve) /*-{
		var triggerLabel = $doc.querySelector(".triggerLabel");
		var sidebar = $doc.querySelector(".trigger+.triggerLabel+div");
		// property name | duration | timing function | delay
		var split = " "+duration+"ms "+speedcurve;
		triggerLabel.style.transition = (duration=="none") ? duration : "right"+split;
		sidebar.style.transition = (duration=="none") ? duration : "width"+split;
	}-*/;

    void modSetDefault() {
        double MOD_UIScale = OptionsManager.getDoubleOptionFromStorage("MOD_UIScale", getDefaultScale());
        String MOD_TopMenuBar = OptionsManager.getOptionFromStorage("MOD_TopMenuBar", "standart");

        executeJS("document.body.style.zoom = " + MOD_UIScale + ";");

        if (MOD_TopMenuBar == "small") {
            MENU_BAR_HEIGHT = 20;
            redrawCanvasSize();
        }
    }

    CirSim() {
        super();
        theSim = this;
    }

    @Override
    void bindDocument(CircuitDocument document) {
        if (getActiveDocument() != null && stateListener != null) {
            getActiveDocument().removeStateListener(stateListener);
        }
        if (getActiveDocument() != null) {
            getActiveDocument().getCircuitEditor().releaseSwitchKeys();
        }
        super.bindDocument(document);
        if (getActiveDocument() != null && stateListener != null) {
            getActiveDocument().addStateListener(stateListener);
        }
        if (toolbar != null) {
            toolbar.updateRunStopButton();
        }
    }

    public void init() {
        console("Start");
        
        // Note: CircuitElementFactory.init() is called lazily on first JSON import/export
        // to avoid initialization order issues with element constructors

        // Ensure stateListener is attached (it might have been skipped in constructor)
        if (getActiveDocument() != null) {
            getActiveDocument().removeStateListener(stateListener);
            getActiveDocument().addStateListener(stateListener);
        }

        // sets the meta tag to allow the css media queries to work
        MetaElement meta = Document.get().createMetaElement();
        meta.setName("viewport");
        meta.setContent("width=device-width");
        NodeList<com.google.gwt.dom.client.Element> node = Document.get().getElementsByTagName("head");
        node.getItem(0).appendChild(meta);

        CircuitInfo circuitInfo = getActiveDocument().circuitInfo;
        circuitInfo.loadQueryParameters();

        // "Recover Auto-Save" was removed (tab-session restore covers it); drop the stale dump
        // older builds kept writing to this key so it no longer takes local-storage quota.
        OptionsManager.removeOptionFromStorage("circuitRecovery");

        layoutPanel = new DockLayoutPanel(Unit.PX);

        slidersDialog = new SlidersDialog();
        controlsDialog = new ControlsDialog(this);
        controlsDialog.show();

        Element topPanelCheckbox = DOM.createInputCheck();
        Element topPanelCheckboxLabel = DOM.createLabel();
        topPanelCheckbox.setId("toptrigger");
        topPanelCheckbox.addClassName("toptrigger");
        topPanelCheckboxLabel.addClassName("toptriggerlabel");
        topPanelCheckboxLabel.setAttribute("for", "toptrigger");

        StoredModels.load();
        menuManager.initMainMenuBar();
        MenuBar menuBar = menuManager.menuBar;

        menuManager.loadShortcuts();

        DOM.appendChild(layoutPanel.getElement(), topPanelCheckbox);
        DOM.appendChild(layoutPanel.getElement(), topPanelCheckboxLabel);

        toolbar = new Toolbar(this);
        toolbar.setEuroResistors(circuitInfo.euroSetting);

        tabBarPanel = new TabBarPanel(documentManager);

        // Now that UI is initialized, restore the UI state from the active document
        getActiveDocument().restoreUIState(menuManager, this);

        // boolean sessionRestored = documentManager.restoreSession();

        if (!circuitInfo.hideMenu)
            layoutPanel.addNorth(menuBar, MENU_BAR_HEIGHT);

        // add toolbar immediately after menuBar
        layoutPanel.addNorth(toolbar, TOOLBAR_HEIGHT);
        layoutPanel.addNorth(tabBarPanel, TAB_BAR_HEIGHT);
        subcircuitBar = new SubcircuitBar(() -> getActiveDocument().subcircuitView.back());
        layoutPanel.addNorth(subcircuitBar, SUBCIRCUIT_BAR_HEIGHT);
        layoutPanel.setWidgetHidden(subcircuitBar, true);

        menuBar.getElement().insertFirst(menuBar.getElement().getChild(1));
        menuBar.getElement().getFirstChildElement().setAttribute("onclick",
                "document.getElementsByClassName('toptrigger')[0].checked = false");

        RootLayoutPanel.get().add(layoutPanel);

        Canvas cv = renderer.initCanvas();
        if (cv == null) {
            RootPanel.get().add(new Label("Not working. You need a browser that supports the CANVAS element."));
            return;
        }

        // Use delegating event handler that routes events to activeDocument.circuitEditor
        // This enables proper multi-tab support where each tab has its own editor
        CircuitEditorEventHandler eventHandler = new CircuitEditorEventHandler(this);
        cv.addMouseDownHandler(eventHandler);
        cv.addMouseMoveHandler(eventHandler);
        cv.addMouseOutHandler(eventHandler);
        cv.addMouseUpHandler(eventHandler);
        cv.addClickHandler(eventHandler);
        cv.addDoubleClickHandler(eventHandler);
        cv.addMouseWheelHandler(eventHandler);

        doTouchHandlers(this, cv.getCanvasElement());
        cv.addDomHandler(eventHandler, ContextMenuEvent.getType());

        modSetDefault();

        Window.addResizeHandler(new ResizeHandler() {
            public void onResize(ResizeEvent event) {
                repaint();
                updateControlsDialogPosition();
                updateSlidersDialogPosition();
                setSlidersDialogHeight();
            }
        });

        setToolbar(); // calls setCanvasSize()
        layoutPanel.add(cv);

        if (LoadFile.isSupported()) {
            controlsDialog.panel.add(loadFileInput);
            loadFileInput.setVisible(false);
        }

        getActiveDocument().circuitEditor.setGrid();

        menuManager.initElmMenuBar();

        setColors(circuitInfo.positiveColor, circuitInfo.negativeColor, circuitInfo.neutralColor,
                circuitInfo.selectColor, circuitInfo.currentColor);

        boolean sessionRestored = documentManager.restoreSession();

        // [SP_DOC_02_09] after a reload the session already holds the circuit of the link
        boolean linkOpened = !(sessionRestored && QueryParameters.isPageRevisited()) && openStartCircuit(circuitInfo);
        // the address was read into the first document, the circuit may be in another tab
        getActiveDocument().circuitInfo.hideInfoBox = circuitInfo.hideInfoBox;
        boolean openDefault = !sessionRestored && !linkOpened && circuitInfo.startCircuitLink == null;
        CircuitLoader.loadSetupList(this, openDefault);

        if (circuitInfo.mouseModeReq != null)
            actionManager.menuPerformed("main", circuitInfo.mouseModeReq);

        enableUndoRedo();
        enablePaste();
        enableDisableMenuItems();

        menuBar.addDomHandler(event -> {
            menuManager.doMainMenuChecks();
        }, ClickEvent.getType());

        Event.addNativePreviewHandler(this);
        releaseKeysOnBlur();

        Window.addWindowClosingHandler(new Window.ClosingHandler() {
            public void onWindowClosing(ClosingEvent event) {
                // there is a bug in electron that makes it impossible to close the app if this
                // warning is given
                // Check every open tab, not just the document that was active at startup
                if (documentManager.hasModifiedDocuments() && !isElectron())
                    event.setMessage(Locale.LS("Are you sure?  There are unsaved changes."));
            }
        });
        // [SP_DSH_02_04] a shell that asks before it closes the window is answered here; the
        // message above stays for a page that only the browser closes
        ShellBridge.onCloseRequest(this::answerCloseRequest);
        setupJSInterface();
        // [SP_MCP_02_05] the in-app MCP server starts right after the Agent API export
        AgentJsBridge.startMcpServer(this);

        resetAction();
        setSimRunning(circuitInfo.running);
        toolbar.updateRunStopButton();
        showStartNotices();

        // [SP_AGA_02] Readiness: agent contracts answer not_ready until this point. The loaded
        // hook fires after it, so a host calling CircuitJS1Agent from the hook is served.
        markStartupCompleted();
        callLoadedHook();
        DesktopOpen.start(this);
    }

    /** [SP_DOC_02_09] Opens the circuit the page's address names, if any. @return whether it did */
    private boolean openStartCircuit(CircuitInfo circuitInfo) {
        if (circuitInfo.startCircuitText != null) {
            boolean opened = openLinkCircuit(circuitInfo.startCircuitText);
            if (opened) {
                // a reload within the delay of the session's own save must not lose the tab
                documentManager.saveSession();
            }
            return opened;
        }
        if (circuitInfo.startCircuit != null) {
            documentManager.documentForNewCircuit().circuitLoader.readSetupFile(circuitInfo.startCircuit,
                    circuitInfo.startLabel);
            return true;
        }
        return false;
    }

    /**
     * [SP_DOC_02_09] Opens the circuit a link carries in a tab of its own, or tells the user that
     * the link holds none.
     *
     * @param text the circuit in any format the program reads; null or empty when the link is damaged
     * @return whether a circuit was opened
     */
    boolean openLinkCircuit(String text) {
        CircuitContentTest.Result content = CircuitContentTest.test(text);
        // lines this version does not know are left to the importer, as when a file is opened
        if (!content.isCircuit() && content.elementLines == 0 && content.optionsLines == 0) {
            Window.alert(Locale.LS("This link holds no circuit, or it is damaged."));
            return false;
        }
        CircuitDocument document = documentManager.documentForNewCircuit();
        document.circuitLoader.readCircuit(text, null, 0, new ImportReport().userLoad());
        document.undoManager.resetAndSeedFromCurrentCircuit();
        enableUndoRedo();
        setUnsavedChanges(false);
        return true;
    }

    void setColors(String positiveColor, String negativeColor, String neutralColor, String selectColor,
            String currentColor) {
        ColorSettings cs = ColorSettings.get();
        
        if (positiveColor == null)
            positiveColor = OptionsManager.getOptionFromStorage("positiveColor", null);
        if (negativeColor == null)
            negativeColor = OptionsManager.getOptionFromStorage("negativeColor", null);
        if (neutralColor == null)
            neutralColor = OptionsManager.getOptionFromStorage("neutralColor", null);
        if (selectColor == null)
            selectColor = OptionsManager.getOptionFromStorage("selectColor", null);
        if (currentColor == null)
            currentColor = OptionsManager.getOptionFromStorage("currentColor", null);

        if (positiveColor != null)
            cs.setPositiveColor(new Color(URL.decodeQueryString(positiveColor)));
        else if (OptionsManager.getBoolOptionFromStorage("alternativeColor", false))
            cs.setPositiveColor(Color.blue);

        if (negativeColor != null)
            cs.setNegativeColor(new Color(URL.decodeQueryString(negativeColor)));
        if (neutralColor != null)
            cs.setNeutralColor(new Color(URL.decodeQueryString(neutralColor)));

        if (selectColor != null)
            cs.setSelectColor(new Color(URL.decodeQueryString(selectColor)));
        else
            cs.setSelectColor(Color.cyan);

        if (currentColor != null)
            cs.setCurrentColor(new Color(URL.decodeQueryString(currentColor)));
        else
            cs.setCurrentColor(menuManager.conventionCheckItem.getState() ? Color.yellow : Color.cyan);

        cs.updateColorScale();
    }

    /** The release of a key goes to another window when this one lost the focus. */
    private native void releaseKeysOnBlur() /*-{
	var sim = this;
	$wnd.addEventListener("blur", $entry(function() {
	    sim.@com.lushprojects.circuitjs1.client.CirSim::releaseKeys()();
	}));
    }-*/;

    private void releaseKeys() {
        setNetKey(false);
        getActiveDocument().getCircuitEditor().releaseSwitchKeys();
    }

    /** @return the character that a pressed key types, or the name of the key ("F1", "Shift") */
    static native String keyText(NativeEvent event) /*-{
	return event.key || "";
    }-*/;

    // install touch handlers
    // don't feel like rewriting this in java. Anyway, java doesn't let us create
    // mouse
    // events and dispatch them.
    public native static void doTouchHandlers(CirSim sim, CanvasElement cv) /*-{
	// Set up touch events for mobile, etc
	var lastTap;
	var tmout;
	var lastScale;

	cv.addEventListener("touchstart", function (e) {
        	mousePos = getTouchPos(cv, e);
  		var touch = e.touches[0];

  		var etype = "mousedown";
  		lastScale = 1;
  		clearTimeout(tmout);
  		e.preventDefault();

  		if (e.timeStamp-lastTap < 300) {
     		    etype = "dblclick";
  		} else {
  		    tmout = setTimeout(function() {
  		        sim.@com.lushprojects.circuitjs1.client.CirSim::longPress()();
  		    }, 500);
  		}
  		lastTap = e.timeStamp;

  		var touch1 = e.touches[0];
  		var touch2 = e.touches[e.touches.length-1];
  		lastScale = Math.hypot(touch1.clientX-touch2.clientX, touch1.clientY-touch2.clientY);
  		var mouseEvent = new MouseEvent(etype, {
    			buttons: 1,
    			clientX: .5*(touch1.clientX+touch2.clientX),
    			clientY: .5*(touch1.clientY+touch2.clientY)
  		});
  		cv.dispatchEvent(mouseEvent);
  		if (e.touches.length > 1)
  		    sim.@com.lushprojects.circuitjs1.client.CirSim::twoFingerTouch(II)(mouseEvent.clientX, mouseEvent.clientY - cv.getBoundingClientRect().y);
	}, false);
	cv.addEventListener("touchend", function (e) {
  		var mouseEvent = new MouseEvent("mouseup", {});
  		e.preventDefault();
  		clearTimeout(tmout);
  		cv.dispatchEvent(mouseEvent);
	}, false);
	cv.addEventListener("touchmove", function (e) {
  		e.preventDefault();
  		clearTimeout(tmout);
  		var touch1 = e.touches[0];
  		var touch2 = e.touches[e.touches.length-1];
	        if (e.touches.length > 1) {
  		    var newScale = Math.hypot(touch1.clientX-touch2.clientX, touch1.clientY-touch2.clientY);
	            sim.@com.lushprojects.circuitjs1.client.CirSim::zoomCircuit(D)(40*(Math.log(newScale)-Math.log(lastScale)));
	            lastScale = newScale;
	        }
  		var mouseEvent = new MouseEvent("mousemove", {
    			buttons: 1,
    			clientX: .5*(touch1.clientX+touch2.clientX),
    			clientY: .5*(touch1.clientY+touch2.clientY)
  		});
  		cv.dispatchEvent(mouseEvent);
	}, false);

	// Get the position of a touch relative to the canvas
	function getTouchPos(canvasDom, touchEvent) {
  		var rect = canvasDom.getBoundingClientRect();
  		return {
    			x: touchEvent.touches[0].clientX - rect.left,
    			y: touchEvent.touches[0].clientY - rect.top
  		};
	}

    }-*/;

    public void setSlidersDialogHeight() {
        if (slidersDialog == null)
            return;
        int ih = RootLayoutPanel.get().getOffsetHeight() - 80;
        if (ih < 100)
            ih = 100;
        slidersDialog.setMaxHeight(ih);
    }

    public void setSimRunning(boolean isRunning) {
        super.setSimRunning(isRunning);
        toolbar.updateRunStopButton();
    }

    public Color getBackgroundColor() {
        if (menuManager.printableCheckItem.getState())
            return Color.white;
        return Color.black;
    }

    /** The event was sent while no mouse button is down. NativeEvent.getButton() tells the left one then. */
    static native boolean noButtonDown(NativeEvent event) /*-{
        return event.buttons === 0;
    }-*/;

    /**
     * How far the wheel was turned: 3 for one notch of a mouse, a part of 1 for a slow touchpad, positive towards
     * the user. GWT's getDeltaY() of a wheel event tells only the direction, 1 or -1.
     */
    public static native double wheelUnits(NativeEvent event) /*-{
        return event.wheelDeltaY ? -event.wheelDeltaY / 40 : (event.deltaY || 0) / (event.deltaMode ? 1 : 40);
    }-*/;

    public static native void debugger() /*-{ debugger; }-*/;

    public static native void js_console(String text)
    /*-{
        console.log(text);
    }-*/;

    public static void console(String s) {
        if (theSim != null) {
            if (theSim.getActiveDocument() != null) {
                theSim.getActiveDocument().logBuffer.log(s);
            }
            // Also feed the session log so ShowLogDialog / the log file see import and
            // solver messages, not only the per-document buffer read by the JS API.
            theSim.logManager.addLogEntry(s);
        }
        GWT.log(s);
    }

    public double getIterCount() {
        int speedValue = speedBar.getValue();
        if (speedValue == 0)
            return 0;

        return 0.1 * Math.exp((speedValue - 61) / 24.0);

    }

    public void setUnsavedChanges(boolean hasChanges) {
        super.setUnsavedChanges(hasChanges);
        changeWindowTitle(hasChanges);
        if (documentManager != null && getActiveDocument() != null) {
            documentManager.notifyTitleChanged(getActiveDocument());
        }
    }

    /**
     * File state of the bound document after its file was opened or written: path, name (title),
     * last file name, Save item, modified flag cleared (also refreshes the tab and window title).
     *
     * @param text the file's text, read or written; null when the document does not hold all of it
     */
    public void setFileState(String path, String text) {
        setFileState(path, text, false);
    }

    /**
     * As {@link #setFileState(String, String)}, after a write that waited ([SP_FBR_02_05]).
     *
     * @param changedSince the document changed after {@code text} was taken from it: it stays modified
     */
    public void setFileState(String path, String text, boolean changedSince) {
        String name = PathNames.baseName(path);
        getActiveDocument().circuitInfo.setFile(path, name, text);
        setLastFileName(name);
        allowSave(true);
        setUnsavedChanges(changedSince);
    }

    /** The bound document holds an example circuit: it has its title, no file, and is not modified. */
    public void setExampleState(String title) {
        allowSave(false);
        getActiveDocument().circuitInfo.unlinkFile();
        getActiveDocument().circuitInfo.fileName = title;
        setUnsavedChanges(false);
    }

    /**
     * [SP_FBR_02_05] The content of the active document was replaced from another source: it is no
     * longer linked to its file (Save asks for a path) and is not saved anywhere.
     */
    public void detachFile() {
        getActiveDocument().circuitInfo.unlinkFile();
        getActiveDocument().circuitInfo.fileName = null;
        setUnsavedChanges(true);
    }

    /**
     * [SP_DSH_02_04] "Closing asked by the user": the window closes at once when nothing is
     * unsaved; else the page says it is asking and shows its prompt, once.
     */
    private void answerCloseRequest() {
        final ShellBridge.Callback<Void> ignored = (result, error) -> { };
        if (!documentManager.hasModifiedDocuments()) {
            ShellBridge.closeReply(ShellBridge.CLOSE_NOW, ignored);
            return;
        }
        ShellBridge.closeReply(ShellBridge.CLOSE_ASKING, (result, error) -> {
            if (error != null) {
                return; // no request is pending any more: no prompt for it
            }
            dialogManager.showClosePrompt(
                    // a request that ended while the prompt was shown: Discard still closes the window
                    () -> ShellBridge.closeReply(ShellBridge.CLOSE_NOW, (r, refused) -> {
                        if (refused != null) {
                            ShellBridge.closeWindow(ignored);
                        }
                    }),
                    () -> ShellBridge.closeReply(ShellBridge.CLOSE_KEEP, ignored));
        });
    }

    /**
     * What the shell has for the user at a start, one message after the other: the outcome of
     * the move of the old profile ([SP_DSH_02_08]), then drawing without a GPU ([SP_DSH_02_09]).
     */
    private void showStartNotices() {
        ShellBridge.hello((info, error) -> {
            if (info == null) {
                return;
            }
            final boolean software = info.softwareRenderer != null;
            if (software) {
                logManager.logWarning("Drawing is not accelerated on this system (renderer: " + info.softwareRenderer + ")");
            }
            Runnable drawing = () -> {
                if (software) {
                    noticeSoftwareDrawing();
                }
            };
            String moved = profileMoveMessage(info.profileMove, NAMES_SHOWN);
            if (moved == null) {
                drawing.run();
                return;
            }
            logManager.logWarning(profileMoveMessage(info.profileMove, Integer.MAX_VALUE));
            dialogManager.showNotice(Locale.LS("Data of the Previous Version"), moved, drawing);
        });
    }

    /**
     * [SP_DSH_02_08] "What the user is told": the one message of the run that changed the
     * state of the move, with at most {@code namesShown} keys of a list, or null when there is
     * nothing to tell. The reason comes from the
     * core in its own language ([SP_DSH_DEC_08]).
     */
    static String profileMoveMessage(ShellBridge.ProfileMove move, int namesShown) {
        if (!move.announce) {
            return null;
        }
        String folder = move.oldFolder == null ? "" : " " + move.oldFolder;
        String reason = move.reason == null ? "" : ": " + move.reason;
        if (ShellBridge.ProfileMove.FAILED.equals(move.state)) {
            return Locale.LS("The settings and circuits of the previous version could not be moved") + reason
                    + ". " + Locale.LS("The move is tried again at the next start; it then replaces what is stored from now on under the same names.");
        }
        if (ShellBridge.ProfileMove.ABANDONED.equals(move.state)) {
            return Locale.LS("The settings and circuits of the previous version could not be moved") + reason
                    + ". " + Locale.LS("They remain in the folder") + folder;
        }
        if (!ShellBridge.ProfileMove.DONE.equals(move.state) || (move.leftOut.isEmpty() && move.skipped.isEmpty())) {
            return null;
        }
        StringBuilder text = new StringBuilder(Locale.LS("The settings and circuits of the previous version were moved."));
        if (!move.leftOut.isEmpty()) {
            text.append(' ').append(Locale.LS("There was no room for these items; they remain in the folder")).append(folder)
                    .append(": ").append(joined(move.leftOut, namesShown)).append('.');
        }
        if (!move.skipped.isEmpty()) {
            text.append(' ').append(Locale.LS("These items could not be read")).append(": ").append(joined(move.skipped, namesShown)).append('.');
        }
        return text.toString();
    }

    /**
     * The names the dialog shows of a list. The warning line of the page's log and the state
     * file of the core hold the list as the core gives it (at most a hundred entries).
     */
    private static final int NAMES_SHOWN = 10;

    private static String joined(java.util.List<String> names, int shown) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < names.size() && i < shown; i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(names.get(i));
        }
        if (names.size() > shown) {
            text.append(", … +").append(names.size() - shown);
        }
        return text.toString();
    }

    /**
     * [SP_DSH_02_09] "Drawing without a GPU": one message per profile; the warning of every
     * start is written to the log by {@link #showStartNotices}.
     */
    private void noticeSoftwareDrawing() {
        if ("true".equals(OptionsManager.getOptionFromStorage(SOFTWARE_DRAW_NOTICE_SHOWN, "false"))) {
            return;
        }
        OptionsManager.setOptionInStorage(SOFTWARE_DRAW_NOTICE_SHOWN, true);
        dialogManager.showNotice(Locale.LS("Drawing"),
                Locale.LS("Drawing is not accelerated on this system; the simulator will work, but slowly"));
    }

    /** [SP_USR] the preference that remembers the message of {@link #noticeSoftwareDrawing} */
    private static final String SOFTWARE_DRAW_NOTICE_SHOWN = "shellSoftwareDrawNoticeShown";

    /** [SP_DSH_02_04] The page writes its title; the shell gives the same text to the window's frame. */
    static void changeWindowTitle(boolean isCircuitChanged) {
        ShellBridge.setTitle(writeDocumentTitle(isCircuitChanged));
    }

    private static native String writeDocumentTitle(boolean isCircuitChanged)/*-{
		var newTitle = "CircuitJS1 Desktop Mod";
		var filename = @com.lushprojects.circuitjs1.client.CirSim::theSim.@com.lushprojects.circuitjs1.client.CirSim::getCircuitInfoFileName()();
		var changed = (isCircuitChanged) ? "*" : "";
		if (filename!=null) {
			$doc.title = changed+filename+" - "+newTitle;
		} else {
			$doc.title = newTitle;
		}
		return $doc.title;
	}-*/;

    static native void nodeSave(String path, String dump) /*-{
		// Use standard download approach instead of the desktop runtime's file system
		try {
			var blob = new Blob([dump], {type: 'text/plain;charset=utf-8'});
			var url = $wnd.URL.createObjectURL(blob);
			var link = $doc.createElement('a');
			link.href = url;
			link.download = path.substring(path.lastIndexOf('/') + 1).substring(path.lastIndexOf('\\') + 1) || 'circuit.txt';
			link.style.display = 'none';
			$doc.body.appendChild(link);
			link.click();
			$doc.body.removeChild(link);
			$wnd.URL.revokeObjectURL(url);
			console.log("File download initiated!");
		} catch (e) {
			console.warn('Failed to download file:', e);
		}
    }-*/;

    static native void nodeSaveAs(String dump, String fileName) /*-{
		// Use standard download with file picker dialog fallback
		try {
			var blob = new Blob([dump], {type: 'text/plain;charset=utf-8'});
			var url = $wnd.URL.createObjectURL(blob);
			var link = $doc.createElement('a');
			link.href = url;
			link.download = fileName || 'circuit.txt';
			link.style.display = 'none';
			$doc.body.appendChild(link);
			link.click();
			$doc.body.removeChild(link);
			$wnd.URL.revokeObjectURL(url);

			// Update circuit info for browser environment
			@com.lushprojects.circuitjs1.client.CirSim::theSim.@com.lushprojects.circuitjs1.client.CirSim::setCircuitInfoFileName(Ljava/lang/String;)(fileName);
			@com.lushprojects.circuitjs1.client.CirSim::theSim.@com.lushprojects.circuitjs1.client.CirSim::setCircuitInfoLastFileName(Ljava/lang/String;)(fileName);

			if ($wnd.CircuitJS1 && $wnd.CircuitJS1.allowSave) {
				$wnd.CircuitJS1.allowSave(true);
			}
			@com.lushprojects.circuitjs1.client.CirSim::changeWindowTitle(Z)(false);
			console.log("File download completed: " + fileName);
		} catch (e) {
			console.warn('Failed to download file:', e);
		}
    }-*/;

    /** Offers a text as a file to save; the desktop program asks where. */
    public static native void downloadFile(String fileName, String type, String text) /*-{
		@com.lushprojects.circuitjs1.client.CirSim::downloadBlob(Ljava/lang/String;Lcom/google/gwt/core/client/JavaScriptObject;)(
			fileName, new Blob([text], {type: type + ';charset=utf-8'}));
    }-*/;

    /** Offers the picture of a canvas as a PNG file to save. */
    static native void downloadImage(String fileName, CanvasElement canvas) /*-{
		canvas.toBlob(function(blob) {
			@com.lushprojects.circuitjs1.client.CirSim::downloadBlob(Ljava/lang/String;Lcom/google/gwt/core/client/JavaScriptObject;)(fileName, blob);
		}, 'image/png');
    }-*/;

    private static native void downloadBlob(String fileName, JavaScriptObject blob) /*-{
		var url = $wnd.URL.createObjectURL(blob);
		var link = $doc.createElement('a');
		link.href = url;
		link.download = fileName;
		link.style.display = 'none';
		$doc.body.appendChild(link);
		link.click();
		$doc.body.removeChild(link);
		$wnd.URL.revokeObjectURL(url);
    }-*/;

    // JSInterface
    static void electronSaveAsCallback(String s) {
        s = s.substring(s.lastIndexOf('/') + 1);
        s = s.substring(s.lastIndexOf('\\') + 1);
        theSim.setCircuitTitle(s);
        theSim.allowSave(true);
        theSim.setUnsavedChanges(false);
        theSim.repaint();
    }

    // JSInterface
    static void electronSaveCallback() {
        theSim.setUnsavedChanges(false);
        theSim.repaint();
    }

    static native void electronSaveAs(String dump) /*-{
        $wnd.showSaveDialog().then(function (file) {
            if (file.canceled)
            	return;
            $wnd.saveFile(file, dump);
            @com.lushprojects.circuitjs1.client.CirSim::electronSaveAsCallback(Ljava/lang/String;)(file.filePath.toString());
        });
    }-*/;

    static native void electronSave(String dump) /*-{
        $wnd.saveFile(null, dump);
        @com.lushprojects.circuitjs1.client.CirSim::electronSaveCallback()();
    }-*/;

    // JSInterface
    static void electronOpenFileCallback(String text, String name) {
        LoadFile.doLoadCallback(text, name, null);
        theSim.allowSave(true);
    }

    static native void electronOpenFile() /*-{
        $wnd.openFile(function (text, name) {
            @com.lushprojects.circuitjs1.client.CirSim::electronOpenFileCallback(Ljava/lang/String;Ljava/lang/String;)(text, name);
        });
    }-*/;

    static native void toggleDevTools() /*-{
        $wnd.toggleDevTools();
    }-*/;

    static native boolean isElectron() /*-{
        return ($wnd.openFile != undefined);
    }-*/;

    static native String getElectronStartCircuitText() /*-{
    	return $wnd.startCircuitText;
    }-*/;

    // JSInterface
    String dumpCircuit() {
        return actionManager.dumpCircuit();
    }

    // JSInterface
    public void importCircuitFromText(String circuitText, boolean subcircuitsOnly) {
        actionManager.importCircuitFromText(circuitText, subcircuitsOnly);
        if (documentManager != null && getActiveDocument() != null) {
            documentManager.notifyTitleChanged(getActiveDocument());
        }
    }

    static native void clipboardWriteImage(CanvasElement cv) /*-{
	cv.toBlob(function(blob) {
	    var promise = parent.navigator.clipboard.write([new ClipboardItem({ "image/png": blob })]);
	    promise.then(function(x) { console.log(x); });
	});
    }-*/;

    /**
     * Diagnostic snapshot of the session view state, for the live harness (not an API contract):
     * renderer transform, canvas size, circuit area, hint, and the bound document's scope rects.
     *
     * @return a JSON object string
     */
    public String getViewStateJson() {
        JSONObject o = new JSONObject();
        JSONArray t = new JSONArray();
        for (int i = 0; i < 6; i++) {
            t.set(i, new JSONNumber(renderer.transform[i]));
        }
        o.put("transform", t);
        o.put("canvas", rectJson(new Rectangle(0, 0, renderer.canvasWidth, renderer.canvasHeight)));
        if (renderer.circuitArea != null) {
            o.put("circuitArea", rectJson(renderer.circuitArea));
        }
        o.put("hint", new JSONString(renderer.getHintType() + " " + renderer.getHintItem1() + " " + renderer.getHintItem2()));
        ScopeManager sm = getActiveDocument().scopeManager;
        JSONArray scopes = new JSONArray();
        for (int i = 0; i < sm.scopeCount; i++) {
            Rectangle r = sm.scopes[i].rect;
            if (r != null) {
                scopes.set(scopes.size(), rectJson(r));
            }
        }
        o.put("scopes", scopes);
        return o.toString();
    }

    /**
     * Diagnostic snapshot of the session UI that [SP_AGA_03_08] R1 protects, for the live harness
     * (not an API contract): menu check items, the mode check marks, the time-step, speed, current
     * and power bars, voltage range and printable colour mode, enabled state and labels of the
     * Edit and Save items, and the visible tab's mouse mode. Read-only.
     *
     * @return a JSON object string
     */
    public String getSessionStateJson() {
        MenuManager mm = menuManager;
        JSONObject o = new JSONObject();
        JSONObject checks = new JSONObject();
        CheckboxMenuItem[] items = { mm.dotsCheckItem, mm.voltsCheckItem, mm.powerCheckItem, mm.smallGridCheckItem,
                mm.crossHairCheckItem, mm.showValuesCheckItem, mm.conductanceCheckItem, mm.euroResistorCheckItem,
                mm.euroGatesCheckItem, mm.printableCheckItem, mm.conventionCheckItem, mm.noEditCheckItem,
                mm.mouseWheelEditCheckItem, mm.toolbarCheckItem, mm.mouseModeCheckItem, mm.ohmCheckItem,
                mm.wiresFollowCheckItem };
        String[] names = { "dots", "volts", "power", "smallGrid", "crossHair", "showValues", "conductance",
                "euroResistor", "euroGates", "printable", "convention", "noEdit", "mouseWheelEdit", "toolbar",
                "mouseMode", "showOhm", "wiresFollow" };
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null) {
                checks.put(names[i], JSONBoolean.getInstance(items[i].getState()));
            }
        }
        o.put("checks", checks);
        JSONArray modes = new JSONArray();
        for (int i = 0; i < mm.mainMenuItems.size(); i++) {
            if (mm.mainMenuItems.get(i).getState()) {
                modes.set(modes.size(), new JSONNumber(i));
            }
        }
        o.put("modeChecks", modes);
        JSONObject bars = new JSONObject();
        bars.put("speed", new JSONNumber(speedBar.getValue()));
        bars.put("current", new JSONNumber(currentBar.getValue()));
        bars.put("power", new JSONNumber(powerBar.getValue()));
        bars.put("timeStep", new JSONNumber(timeStepBar.getValue()));
        bars.put("powerEnabled", JSONBoolean.getInstance(powerBar.enabled));
        o.put("bars", bars);
        o.put("voltageRange", new JSONNumber(ColorSettings.get().getVoltageRange()));
        o.put("printableColors", JSONBoolean.getInstance(ColorSettings.get().isPrintable()));
        JSONObject menu = new JSONObject();
        MenuItem[] mis = { mm.undoItem, mm.redoItem, mm.cutItem, mm.copyItem, mm.pasteItem, mm.flipXItem,
                mm.flipYItem, mm.rotateLeftItem, mm.rotateRightItem, mm.saveFileItem };
        String[] mnames = { "undo", "redo", "cut", "copy", "paste", "flipX", "flipY", "rotateLeft", "rotateRight", "save" };
        for (int i = 0; i < mis.length; i++) {
            if (mis[i] != null) {
                menu.put(mnames[i], new JSONString((mis[i].isEnabled() ? "on " : "off ") + mis[i].getText()));
            }
        }
        o.put("menu", menu);
        o.put("mouseMode", new JSONString(String.valueOf(getActiveDocument().circuitEditor.mouseModeStr)));
        return o.toString();
    }

    /**
     * Diagnostic for the live harness (not an API contract): renders the visible tab now and returns
     * the session canvas as a PNG data URL, for pixel comparisons around agent operations.
     */
    public String getCanvasPixelsForDebug() {
        if (renderer.getCanvas() == null) {
            return null;
        }
        renderer.render();
        return renderer.getCanvas().toDataUrl("image/png");
    }

    private static JSONObject rectJson(Rectangle r) {
        JSONObject o = new JSONObject();
        o.put("x", new JSONNumber(r.x));
        o.put("y", new JSONNumber(r.y));
        o.put("width", new JSONNumber(r.width));
        o.put("height", new JSONNumber(r.height));
        return o;
    }

    /** @return true when the File > Save item is enabled */
    boolean isSaveAllowed() {
        return menuManager.saveFileItem != null && menuManager.saveFileItem.isEnabled();
    }

    /**
     * Re-derives the session widgets that reflect the bound document: time-step bar (without its
     * command, so the document's time step and analysis state are untouched), power bar
     * enablement, Undo/Redo and edit-menu enablement, the Save item and the window title.
     * Called after a scoped background bind is undone ({@link DocumentScope}), so the visible tab's
     * widgets show its own state again.
     *
     * @param saveAllowed enabled state of the Save item to put back (it is not derived from the document)
     */
    void refreshSessionWidgets(boolean saveAllowed) {
        if (controlsDialog != null && timeStepBar != null) {
            controlsDialog.syncTimeStepBar();
        }
        if (powerLabel != null && powerBar != null) {
            setPowerBarEnable();
        }
        if (menuManager.undoItem != null && menuManager.redoItem != null) {
            enableUndoRedo();
        }
        if (menuManager.cutItem != null) {
            enableDisableMenuItems();
        }
        allowSave(saveAllowed);
        changeWindowTitle(getActiveDocument().circuitInfo.isModified());
    }

    public void setPowerBarEnable() {
        if (menuManager.powerCheckItem.getState()) {
            powerLabel.setStyleName("disabled", false);
            powerBar.enable();
        } else {
            powerLabel.setStyleName("disabled", true);
            powerBar.disable();
        }
    }

    public void enableItems() {
    }

    /** [SP_EDI_02_14] @param path the subcircuit whose inside is shown, or null */
    void showSubcircuitPath(String path) {
        if (subcircuitBar != null && subcircuitBar.setPath(path)) {
            layoutPanel.setWidgetHidden(subcircuitBar, path == null);
            setCanvasSize(0, 0);
            renderer.setCircuitArea();
        }
    }

    void setToolbar() {
        layoutPanel.setWidgetHidden(toolbar, !menuManager.toolbarCheckItem.getState());
        setSlidersDialogHeight();
        updateControlsDialogPosition();
        setCanvasSize(0, 0);
    }

    public void onPreviewNativeEvent(NativePreviewEvent e) {
        if (getActiveDocument().circuitEditor.dragFromToolbar(e)) {
            e.cancel();
            return;
        }
        if (e.getTypeInt() == Event.ONMOUSEUP) {
            // the canvas hears only of releases over itself; the page hears of all of them
            Node target = Node.as(e.getNativeEvent().getEventTarget());
            if (!renderer.getCanvas().getElement().isOrHasChild(target)) {
                getActiveDocument().circuitEditor.onMouseUpOutside(e.getNativeEvent().getButton());
            }
        }
        actionManager.onPreviewNativeEvent(e);
    }

    @Override
    void updateToolbar() {
        toolbar.highlightButton(menuDocument().circuitEditor.mouseModeStr);
    }

    @Override
    void createNewLoadFile(String path, String name, String text) {
        // This is a hack to fix what IMHO is a bug in the <INPUT FILE element
        // reloading the same file doesn't create a change event so importing the same
        // file twice
        // doesn't work unless you destroy the original input element and replace it
        // with a new one
        @SuppressWarnings("unused")
        int idx = controlsDialog.panel.getWidgetIndex(loadFileInput);

        super.createNewLoadFile(path, name, text);

        changeWindowTitle(false);
        if (documentManager != null && getActiveDocument() != null) {
            documentManager.notifyTitleChanged(getActiveDocument());
        }
    }

    /** Places the sliders panel below Controls, unless the user chose its position. */
    void updateSlidersDialogPosition() {
        placeSlidersDialog();
        // again when the rows added after this call have given the panel its final size
        Scheduler.get().scheduleDeferred(this::placeSlidersDialog);
    }

    private void placeSlidersDialog() {
        if (slidersDialog == null || !slidersDialog.isShowing() || slidersDialog.isPositionRestored())
            return;
        int mainWidth = RootLayoutPanel.get().getOffsetWidth();
        int dialogWidth = slidersDialog.getOffsetWidth();
        int left = mainWidth - dialogWidth - 20;
        int top;
        if (controlsDialog != null && controlsDialog.isShowing())
            top = controlsDialog.getAbsoluteTop() + controlsDialog.getOffsetHeight();
        else
            top = 50;
        int maxTop = RootLayoutPanel.get().getOffsetHeight() - slidersDialog.getOffsetHeight();
        slidersDialog.setPopupPosition(Math.max(left, 0), Math.max(Math.min(top, maxTop), 0));
    }

    void updateControlsDialogPosition() {
        if (controlsDialog == null || !controlsDialog.isShowing() || controlsDialog.isPositionRestored())
            return;
        int mainWidth = RootLayoutPanel.get().getOffsetWidth();
        int dialogWidth = controlsDialog.getOffsetWidth();
        int left = mainWidth - dialogWidth - 20;
        controlsDialog.setPopupPosition(left, 80);
    }

    native boolean weAreInUS(boolean orCanada) /*-{
    try {
	l = navigator.languages ? navigator.languages[0] : (navigator.language || navigator.userLanguage) ;
    	if (l.length > 2) {
    		l = l.slice(-2).toUpperCase();
    		return (l == "US" || (l=="CA" && orCanada));
    	} else {
    		return 0;
    	}

    } catch (e) { return 0;
    }
    }-*/;

    native boolean weAreInGermany() /*-{
    try {
	l = navigator.languages ? navigator.languages[0] : (navigator.language || navigator.userLanguage) ;
	return (l.toUpperCase().startsWith("DE"));
    } catch (e) { return 0;
    }
    }-*/;

    // [SP_MEN_02_01] prints from the frame's load event: before it the frame is still empty
    native void printCanvas(CanvasElement cv) /*-{
		var iframe = $doc.createElement("iframe");
		iframe.style = "position:fixed;width:0;height:0;border:0";
		iframe.onload = function() {
			var contentWindow = iframe.contentWindow;
			contentWindow.addEventListener('afterprint', function(){iframe.remove()});
			contentWindow.print();
		};
		iframe.srcdoc = '<body style="margin:0"><img style="display:block;max-width:100%;max-height:100vh" src="'
			+ cv.toDataURL("image/png") + '"></body>';
		$doc.body.appendChild(iframe);
	}-*/;

    void doPrint() {
        Canvas cv = renderer.getCircuitAsCanvas(CAC_PRINT);
        printCanvas(cv.getCanvasElement());
    }

    boolean loadedCanvas2SVG = false;
    /** Callbacks waiting for the canvas2svg load in progress (null while no load runs). */
    private List<Runnable[]> canvas2SvgWaiters;
    /** Harness diagnostic: the next canvas2svg load requests a missing file (PL_AGA Phase 8). */
    private static boolean failNextCanvas2SvgLoad;

    /** Arms {@link #loadCanvas2Svg} to fail its next load (harness diagnostic, not a contract). */
    public static void armCanvas2SvgLoadFailure() {
        failNextCanvas2SvgLoad = true;
    }

    /**
     * Loads the vector exporter {@code canvas2svg.js} once, asynchronously, and then calls
     * {@code onLoaded}; when it cannot be loaded, {@code onFailed} (no alert — the user path shows
     * its own). Requests made during a load wait for it; a failed load is retried by the next
     * request. With the exporter already loaded, {@code onLoaded} runs at once.
     */
    public void loadCanvas2Svg(Runnable onLoaded, Runnable onFailed) {
        boolean forceFailure = failNextCanvas2SvgLoad;
        failNextCanvas2SvgLoad = false;
        if (loadedCanvas2SVG && !forceFailure) {
            onLoaded.run();
            return;
        }
        if (canvas2SvgWaiters != null) {
            canvas2SvgWaiters.add(new Runnable[] { onLoaded, onFailed });
            return;
        }
        canvas2SvgWaiters = new ArrayList<>();
        canvas2SvgWaiters.add(new Runnable[] { onLoaded, onFailed });
        String url = forceFailure ? "canvas2svg-missing.js" : "canvas2svg.js";
        ScriptInjector.fromUrl(url).setCallback(new Callback<Void, Exception>() {
            public void onFailure(Exception reason) {
                finish(false);
            }

            public void onSuccess(Void result) {
                loadedCanvas2SVG = true;
                finish(true);
            }

            private void finish(boolean ok) {
                List<Runnable[]> waiters = canvas2SvgWaiters;
                canvas2SvgWaiters = null;
                for (Runnable[] w : waiters) {
                    try {
                        (ok ? w[0] : w[1]).run();
                    } catch (Throwable t) {
                        // one failing waiter must not starve the others (shown as before, RULE_ERR_004)
                        GWT.reportUncaughtException(t);
                    }
                }
            }
        }).inject();
    }

    boolean initializeSVGScriptIfNecessary(final String followupAction) {
        // load canvas2svg if we haven't already
        if (!loadedCanvas2SVG) {
            loadCanvas2Svg(() -> {
                if (followupAction.equals("doExportAsSVG")) {
                    doExportAsSVG();
                } else if (followupAction.equals("doExportAsSVGFromAPI")) {
                    doExportAsSVGFromAPI();
                }
            }, () -> Window.alert("Can't load canvas2svg.js."));
            return false;
        }
        return true;
    }

    void doExportAsSVG() {
        if (!initializeSVGScriptIfNecessary("doExportAsSVG")) {
            return;
        }
        dialogManager.showExportAsImageDialog(CAC_SVG);
    }

    public void doExportAsSVGFromAPI() {
        if (!initializeSVGScriptIfNecessary("doExportAsSVGFromAPI")) {
            return;
        }
        String svg = renderer.getCircuitAsSVG();
        callSVGRenderedHook(svg);
    }

    public static final int CAC_PRINT = 0;
    public static final int CAC_IMAGE = 1;
    public static final int CAC_SVG = 2;

    // create SVG context using canvas2svg
    public native static Context2d createSVGContext(int w, int h) /*-{
	    return new C2S(w, h);
	}-*/;

    public native static String getSerializedSVG(Context2d context) /*-{
	    return context.getSerializedSvg();
	}-*/;

    // JSInterface
    void longPress() {
        menuManager.doPopupMenu();
    }

    // JSInterface
    double getLabeledNodeVoltage(String name) {
        // [SP_AGA_03_08] the node comes from the active document's own analysed labels, not the
        // session-wide label registry, which holds the labels of whichever document was analysed
        // last (an agent call may analyse a background document)
        for (CircuitElm ce : getActiveDocument().simulator.elmList) {
            if (ce instanceof LabeledNodeElm && ((LabeledNodeElm) ce).text.equals(name)) {
                // ground reads 0; otherwise the solved voltage the simulator set on the label's post
                return ce.getNode(0) <= 0 ? 0 : ce.getNodeVoltage(0);
            }
        }
        return 0;
    }

    // JSInterface
    void setExtVoltage(String name, double v) {
        int i;
        for (i = 0; i != getActiveDocument().simulator.elmList.size(); i++) {
            CircuitElm ce = getActiveDocument().simulator.elmList.get(i);
            if (ce instanceof ExtVoltageElm) {
                ExtVoltageElm eve = (ExtVoltageElm) ce;
                if (eve.getName().equals(name))
                    eve.setVoltage(v);
            }
        }
    }

    native JsArray<JavaScriptObject> getJSArray() /*-{ return []; }-*/;

    // JSInterface
    JsArray<JavaScriptObject> getJSElements() {
        int i;
        JsArray<JavaScriptObject> arr = getJSArray();
        for (i = 0; i != getActiveDocument().simulator.elmList.size(); i++) {
            CircuitElm ce = getActiveDocument().simulator.elmList.get(i);
            ce.addJSMethods();
            arr.push(ce.getJavaScriptObject());
        }
        return arr;
    }

    // JSInterface
    void twoFingerTouch(int x, int y) {
        getActiveDocument().circuitEditor.twoFingerTouch(x, y);
    }

    // JSInterface
    void zoomCircuit(double dy) {
        renderer.zoomCircuit(dy);
    }

    // JSInterface
    double getTime() {
        return getActiveDocument().simulator.t;
    }

    // JSInterface
    double getTimeStep() {
        return getActiveDocument().simulator.timeStep;
    }

    // JSInterface
    void setTimeStep(double ts) {
        getActiveDocument().simulator.changeTimeStep(ts);
    }

    // JSInterface
    double getMaxTimeStep() {
        return getActiveDocument().simulator.maxTimeStep;
    }

    // JSInterface
    void setMaxTimeStep(double ts) {
        getActiveDocument().simulator.setMaxTimeStep(ts);
        getActiveDocument().simulator.timeStep = ts;
        needAnalyze();
    }

    // JSInterface - Extended API for JSON export/import
    String exportAsJson() {
        return actionManager.dumpCircuit("json");
    }

    // JSInterface - Export as a SPICE netlist; what it leaves out stands in its first lines
    String exportAsSpice() {
        return ActionManager.getSpiceNetlist(getActiveDocument()).getText();
    }

    // JSInterface - Export JSON with simulation state (voltages, currents, internal state)
    String exportAsJsonWithState() {
        return actionManager.dumpCircuitWithState("json");
    }

    // JSInterface - Import from JSON
    void importFromJson(String json) {
        importCircuitFromText(json, false);
    }

    // JSInterface - Get element by index
    JavaScriptObject getElementByIndex(int index) {
        CircuitSimulator simulator = getActiveDocument().simulator;
        if (index < 0 || index >= simulator.elmList.size()) {
            return null;
        }
        CircuitElm ce = simulator.elmList.get(index);
        ce.addJSMethods();
        return ce.getJavaScriptObject();
    }

    // JSInterface - Get element count
    int getElementCount() {
        return getActiveDocument().simulator.elmList.size();
    }

    // JSInterface - Clear circuit
    void clearCircuit() {
        CircuitDocument doc = getActiveDocument();
        // [SP_AGA_04_01] clear replaces the content: an open agent transaction is sealed first
        doc.undoManager.sealTransaction();
        CircuitSimulator simulator = doc.simulator;
        CircuitEditor circuitEditor = doc.circuitEditor;
        ScopeManager scopeManager = doc.scopeManager;
        
        // Clear mouse element reference first
        circuitEditor.clearMouseElm();
        
        // Delete all elements properly
        for (int i = 0; i < simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            element.delete();
        }
        
        // Clear the list
        simulator.elmList.clear();

        // Clear node-related state so old node dots can't persist after clear
        simulator.nodeList.clear();
        simulator.postDrawList.clear();
        simulator.badConnectionList.clear();
        com.lushprojects.circuitjs1.client.element.LabeledNodeElm.resetNodeList();
        com.lushprojects.circuitjs1.client.element.GroundElm.resetNodeList();
        
        // Reset scope count
        scopeManager.setScopeCount(0);
        
        // Clear adjustables
        doc.adjustableManager.reset();
        
        // Reset simulation state
        simulator.t = simulator.timeStepAccum = 0;
        simulator.lastIterTime = 0;
        
        // Reset element ID counters
        doc.resetElementIds(); // [SP_AGA_03_02] clear = content replacement
        // [SP_FBR_02_05] Save must not write the emptied document over its file
        doc.circuitInfo.unlinkFile();
        
        needAnalyze();
        // Force redraw
        repaint();
    }

    // JSInterface - Get element by ID (e.g., "R1", "C2", "Q3")
    JavaScriptObject getElementById(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        CircuitSimulator simulator = getActiveDocument().simulator;
        for (CircuitElm ce : simulator.elmList) {
            if (id.equals(ce.getElementId())) {
                ce.addJSMethods();
                return ce.getJavaScriptObject();
            }
        }
        return null;
    }
    
    // JSInterface - Get all element IDs
    JsArrayString getElementIds() {
        JsArrayString ids = JsArrayString.createArray().cast();
        CircuitSimulator simulator = getActiveDocument().simulator;
        for (CircuitElm ce : simulator.elmList) {
            ids.push(ce.getElementId());
        }
        return ids;
    }
    
    // JSInterface - Get element info as JSON object
    JavaScriptObject getElementInfo(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        CircuitSimulator simulator = getActiveDocument().simulator;
        for (CircuitElm ce : simulator.elmList) {
            if (id.equals(ce.getElementId())) {
                return buildElementInfo(ce);
            }
        }
        return null;
    }
    
    // Build element info as JavaScript object
    private native JavaScriptObject buildElementInfo(CircuitElm elm) /*-{
        var that = elm;
        return {
            id: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getElementId()(),
            type: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getClassName()(),
            typeName: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getJsonTypeName()(),
            description: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getDescription()(),
            postCount: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getPostCount()(),
            voltageDiff: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getVoltageDiff()(),
            current: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getCurrent()(),
            power: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getPower()(),
            x: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getX()(),
            y: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getY()(),
            x2: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getX2()(),
            y2: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::getY2()(),
            selected: that.@com.lushprojects.circuitjs1.client.element.CircuitElm::selected
        };
    }-*/;
    
    // JSInterface - Set element property by ID
    boolean setElementProperty(String id, String property, double value) {
        if (id == null || id.isEmpty() || property == null) {
            return false;
        }
        CircuitSimulator simulator = getActiveDocument().simulator;
        for (CircuitElm ce : simulator.elmList) {
            if (id.equals(ce.getElementId())) {
                boolean result = ce.setPropertyValue(property, value);
                if (result) {
                    needAnalyze();
                }
                return result;
            }
        }
        return false;
    }
    
    // JSInterface - Get element properties as JSON
    JavaScriptObject getElementProperties(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        CircuitSimulator simulator = getActiveDocument().simulator;
        for (CircuitElm ce : simulator.elmList) {
            if (id.equals(ce.getElementId())) {
                return buildElementProperties(ce);
            }
        }
        return null;
    }
    
    // Build properties as JavaScript object - using simpler approach
    private native JavaScriptObject buildElementProperties(CircuitElm elm) /*-{
        var result = {};
        var propsArray = elm.@com.lushprojects.circuitjs1.client.element.CircuitElm::getJsonPropertiesAsArray()();
        for (var i = 0; i < propsArray.length; i += 2) {
            var key = propsArray[i];
            var val = propsArray[i + 1];
            if (key && val != null) {
                result[key] = val;
            }
        }
        return result;
    }-*/;
    
    // JSInterface - Delete element by ID
    boolean deleteElementById(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        CircuitDocument doc = getActiveDocument();
        CircuitSimulator simulator = doc.simulator;
        for (int i = 0; i < simulator.elmList.size(); i++) {
            CircuitElm ce = simulator.elmList.get(i);
            if (id.equals(ce.getElementId())) {
                ce.delete();
                simulator.elmList.remove(i);
                needAnalyze();
                repaint();
                return true;
            }
        }
        return false;
    }
    
    // JSInterface - Select element by ID
    boolean selectElementById(String id, boolean addToSelection) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        CircuitDocument doc = getActiveDocument();
        CircuitSimulator simulator = doc.simulator;
        CircuitEditor circuitEditor = doc.circuitEditor;
        
        if (!addToSelection) {
            // Clear previous selection
            for (CircuitElm ce : simulator.elmList) {
                ce.selected = false;
            }
        }
        
        for (CircuitElm ce : simulator.elmList) {
            if (id.equals(ce.getElementId())) {
                ce.selected = true;
                circuitEditor.setMouseElm(ce);
                repaint();
                return true;
            }
        }
        return false;
    }

    // JSInterface - Update element properties from JavaScript object
    // This allows updating element without recreating it, preserving simulation state
    native boolean updateElementProperties(String id, JavaScriptObject properties) /*-{
        if (!id || !properties) {
            return false;
        }
        
        var that = this;
        var simulator = that.@com.lushprojects.circuitjs1.client.CirSim::getActiveDocument()().@com.lushprojects.circuitjs1.client.CircuitDocument::simulator;
        var elmList = simulator.@com.lushprojects.circuitjs1.client.CircuitSimulator::elmList;
        var size = elmList.@java.util.ArrayList::size()();
        
        for (var i = 0; i < size; i++) {
            var elm = elmList.@java.util.ArrayList::get(I)(i);
            var elmId = elm.@com.lushprojects.circuitjs1.client.element.CircuitElm::getElementId()();
            
            if (elmId === id) {
                // Convert JS object to Java Map
                var map = @java.util.HashMap::new()();
                for (var key in properties) {
                    if (properties.hasOwnProperty(key)) {
                        var value = properties[key];
                        // Handle numeric values
                        if (typeof value === 'number') {
                            map.@java.util.HashMap::put(Ljava/lang/Object;Ljava/lang/Object;)(key, @java.lang.Double::valueOf(D)(value));
                        } else if (typeof value === 'boolean') {
                            map.@java.util.HashMap::put(Ljava/lang/Object;Ljava/lang/Object;)(key, @java.lang.Boolean::valueOf(Z)(value));
                        } else if (typeof value === 'string') {
                            map.@java.util.HashMap::put(Ljava/lang/Object;Ljava/lang/Object;)(key, value);
                        }
                    }
                }
                
                // Apply properties to element
                elm.@com.lushprojects.circuitjs1.client.element.CircuitElm::applyJsonProperties(Ljava/util/Map;)(map);
                // a chip whose properties changed its pins has no places for the new ones yet
                elm.@com.lushprojects.circuitjs1.client.element.CircuitElm::setPoints()();
                
                // Mark circuit for reanalysis
                that.@com.lushprojects.circuitjs1.client.CirSim::needAnalyze()();
                
                return true;
            }
        }
        return false;
    }-*/;

    // JSInterface - Run/stop: a scripted run/stop ends an agent run of the document first
    // ([SP_AGA_04_02]); internal callers use setSimRunning directly.
    void scriptSetSimRunning(boolean run) {
        getActiveDocument().cancelAgentRun();
        setSimRunning(run);
    }

    /**
     * [SP_APC_02_07] "Run for": advances the active document by {@code span} seconds of simulated
     * time as fast as possible and leaves it paused.
     *
     * @param text the span as the user wrote it, offered again by the next dialog
     * @return null when the run started, else the reason as a {@code Locale} key
     */
    String runFor(String text, double span) {
        lastRunForSpan = text;
        UserRun.Refusal refusal = UserRun.start(this, span, toolbar::updateRunStopButton);
        // the button shows Stop while the run owns the document
        toolbar.updateRunStopButton();
        return refusal == null ? null : refusal.message;
    }

    // JSInterface - Reset simulation
    void resetSimulation() {
        CircuitDocument doc = getActiveDocument();
        // [SP_AGA_04_02] a scripted reset ends an agent run of the document first
        doc.cancelAgentRun();
        setSimRunning(false);
        doc.simulator.lastIterTime = 0;
        resetAction();
    }

    // JSInterface - Step simulation once
    void stepSimulation() {
        CircuitDocument doc = getActiveDocument();
        // [SP_AGA_04_02] a scripted step ends an agent run of the document first
        doc.cancelAgentRun();
        CircuitSimulator simulator = doc.simulator;
        
        // Ensure we're stopped
        boolean wasRunning = doc.isRunning();
        if (wasRunning) {
            setSimRunning(false);
        }
        
        // Analyze if needed
        if (doc.circuitInfo.analyzeFlag) {
            simulator.analyzeCircuit();
            doc.circuitInfo.analyzeFlag = false;
        }
        
        // Stamp if needed
        if (simulator.needsStamp) {
            try {
                boolean stamped = simulator.preStampAndStampCircuit();
                if (!stamped) {
                    renderer.repaint();
                    return;
                }
            } catch (Exception e) {
                doc.noteAnalysisFailed();
                doc.logBuffer.log("Exception in stampCircuit(): " + e.getMessage());
                stop("Exception in stampCircuit(): " + e.getMessage(), null);
                return;
            }
        }
        
        // Force one iteration
        simulator.lastIterTime = System.currentTimeMillis() - 1000; // Force iteration
        simulator.runCircuit(true);
        renderer.repaint();
    }

    // JSInterface - Get simulation info
    JavaScriptObject getSimInfo() {
        CircuitSimulator simulator = getActiveDocument().simulator;
        return createSimInfoObject(
            simulator.t,
            simulator.timeStep,
            simulator.maxTimeStep,
            getActiveDocument().isRunning(),
            simulator.stopMessage != null ? simulator.stopMessage : "",
            getActiveDocument().getErrorMessage() != null ? getActiveDocument().getErrorMessage() : "",
            simulator.elmList.size()
        );
    }

    private native JavaScriptObject createSimInfoObject(double time, double timeStep, double maxTimeStep, 
            boolean running, String stopMessage, String errorMessage, int elementCount) /*-{
        return {
            time: time,
            timeStep: timeStep,
            maxTimeStep: maxTimeStep,
            running: running,
            stopMessage: stopMessage,
            errorMessage: errorMessage,
            elementCount: elementCount
        };
    }-*/;

    // JSInterface - Get scope count
    int getScopeCount() {
        return getActiveDocument().scopeManager.getScopeCount();
    }

    // JSInterface - Get scope info
    JavaScriptObject getScopeInfo(int index) {
        ScopeManager scopeManager = getActiveDocument().scopeManager;
        if (index < 0 || index >= scopeManager.getScopeCount()) {
            return null;
        }
        Scope scope = scopeManager.getScope(index);
        if (scope == null || scope.plots == null || scope.plots.isEmpty()) {
            return null;
        }
        
        ScopePlot plot = scope.plots.get(0);
        CircuitElm elm = plot.getElm();
        String elmType = elm != null ? elm.getClass().getSimpleName() : "";
        
        return createScopeInfoObject(
            index,
            elmType,
            scope.showV,
            scope.showI,
            scope.showFFT,
            scope.speed,
            scope.plots.size()
        );
    }

    private native JavaScriptObject createScopeInfoObject(int index, String elementType,
            boolean showVoltage, boolean showCurrent, boolean showFFT, int speed, int plotCount) /*-{
        return {
            index: index,
            elementType: elementType,
            showVoltage: showVoltage,
            showCurrent: showCurrent,
            showFFT: showFFT,
            speed: speed,
            plotCount: plotCount
        };
    }-*/;

    // JSInterface - Get scope data
    JavaScriptObject getScopeData(int scopeIndex, int plotIndex) {
        ScopeManager scopeManager = getActiveDocument().scopeManager;
        if (scopeIndex < 0 || scopeIndex >= scopeManager.getScopeCount()) {
            return null;
        }
        Scope scope = scopeManager.getScope(scopeIndex);
        if (scope == null || scope.plots == null || plotIndex < 0 || plotIndex >= scope.plots.size()) {
            return null;
        }
        
        ScopePlot plot = scope.plots.get(plotIndex);
        if (plot.minValues == null || plot.maxValues == null) {
            return null;
        }
        
        // Convert arrays to plain JS arrays (not Java array objects).
        return createScopeDataObject(plot.minValues, plot.maxValues, plot.ptr, plot.scopePointCount, plot.units, scope.rect.width);
    }

    private native JavaScriptObject createScopeDataObject(double[] minValues, double[] maxValues, 
            int ptr, int pointCount, int units, int width) /*-{
        var mn = [];
        var mx = [];
        var len = minValues.length;
        for (var i = 0; i < len; i++) {
            mn[i] = minValues[i];
            mx[i] = maxValues[i];
        }
        return {
            minValues: mn,
            maxValues: mx,
            ptr: ptr,
            pointCount: pointCount,
            units: units,
            width: width
        };
    }-*/;

    // JSInterface - Delete element by index
    boolean deleteElementByIndex(int index) {
        CircuitSimulator simulator = getActiveDocument().simulator;
        if (index < 0 || index >= simulator.elmList.size()) {
            return false;
        }
        CircuitElm ce = simulator.elmList.get(index);
        simulator.elmList.remove(ce);
        ce.delete();
        needAnalyze();
        return true;
    }

    // JSInterface
    String getCircuitInfoFileName() {
        return getActiveDocument().circuitInfo.fileName;
    }

    // JSInterface
    void setCircuitInfoFileName(String fileName) {
        getActiveDocument().circuitInfo.fileName = fileName;
        if (documentManager != null && getActiveDocument() != null) {
            documentManager.notifyTitleChanged(getActiveDocument());
        }
    }

    // JSInterface
    void setCircuitInfoLastFileName(String fileName) {
        getActiveDocument().circuitInfo.lastFileName = fileName;
    }

    // JSInterface - Get log entries
    JsArrayString getLogs() {
        JsArrayString arr = (JsArrayString) JsArrayString.createArray();
        for (String entry : logManager.logEntries) {
            arr.push(entry);
        }
        return arr;
    }

    // JSInterface - Get last N log entries
    JsArrayString getLastLogs(int count) {
        JsArrayString arr = (JsArrayString) JsArrayString.createArray();
        int start = Math.max(0, logManager.logEntries.size() - count);
        for (int i = start; i < logManager.logEntries.size(); i++) {
            arr.push(logManager.logEntries.get(i));
        }
        return arr;
    }

    // JSInterface - Get log count
    int getLogCount() {
        return logManager.logEntries.size();
    }

    // JSInterface - Add log entry
    void addLog(String message) {
        logManager.addLogEntry(message);
    }

    // JSInterface - Clear logs
    void clearLogs() {
        logManager.clearMemoryEntries();
    }

    native void setupJSInterface() /*-{
	    var that = this;
	    $wnd.CircuitJS1 = {
	        // Simulation control
	        setSimRunning: $entry(function(run) { that.@com.lushprojects.circuitjs1.client.CirSim::scriptSetSimRunning(Z)(run); } ),
	        isRunning: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::simIsRunning()(); } ),
	        getTime: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getTime()(); } ),
	        getTimeStep: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getTimeStep()(); } ),
	        setTimeStep: $entry(function(ts) { that.@com.lushprojects.circuitjs1.client.CirSim::setTimeStep(D)(ts); } ),
	        getMaxTimeStep: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getMaxTimeStep()(); } ),
	        setMaxTimeStep: $entry(function(ts) { that.@com.lushprojects.circuitjs1.client.CirSim::setMaxTimeStep(D)(ts); } ),
	        resetSimulation: $entry(function() { that.@com.lushprojects.circuitjs1.client.CirSim::resetSimulation()(); } ),
	        stepSimulation: $entry(function() { that.@com.lushprojects.circuitjs1.client.CirSim::stepSimulation()(); } ),
	        getSimInfo: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getSimInfo()(); } ),
	        
	        // Node and voltage access
	        getNodeVoltage: $entry(function(n) { return that.@com.lushprojects.circuitjs1.client.CirSim::getLabeledNodeVoltage(Ljava/lang/String;)(n); } ),
	        setExtVoltage: $entry(function(n, v) { that.@com.lushprojects.circuitjs1.client.CirSim::setExtVoltage(Ljava/lang/String;D)(n, v); } ),
	        
	        // Element access
	        getElements: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getJSElements()(); } ),
	        getElementCount: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementCount()(); } ),
	        getElementByIndex: $entry(function(i) { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementByIndex(I)(i); } ),
	        deleteElementByIndex: $entry(function(i) { return that.@com.lushprojects.circuitjs1.client.CirSim::deleteElementByIndex(I)(i); } ),
	        
	        // Element access by ID
	        getElementById: $entry(function(id) { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementById(Ljava/lang/String;)(id); } ),
	        getElementIds: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementIds()(); } ),
	        getElementInfo: $entry(function(id) { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementInfo(Ljava/lang/String;)(id); } ),
	        getElementProperties: $entry(function(id) { return that.@com.lushprojects.circuitjs1.client.CirSim::getElementProperties(Ljava/lang/String;)(id); } ),
	        setElementProperty: $entry(function(id, prop, val) { return that.@com.lushprojects.circuitjs1.client.CirSim::setElementProperty(Ljava/lang/String;Ljava/lang/String;D)(id, prop, val); } ),
	        updateElementProperties: $entry(function(id, props) { return that.@com.lushprojects.circuitjs1.client.CirSim::updateElementProperties(Ljava/lang/String;Lcom/google/gwt/core/client/JavaScriptObject;)(id, props); } ),
	        deleteElementById: $entry(function(id) { return that.@com.lushprojects.circuitjs1.client.CirSim::deleteElementById(Ljava/lang/String;)(id); } ),
	        selectElementById: $entry(function(id, addToSelection) { return that.@com.lushprojects.circuitjs1.client.CirSim::selectElementById(Ljava/lang/String;Z)(id, addToSelection || false); } ),
	        
	        // Circuit export/import - Text format
	        exportCircuit: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::dumpCircuit()(); } ),
	        importCircuit: $entry(function(circuit, subcircuitsOnly) { return that.@com.lushprojects.circuitjs1.client.CirSim::importCircuitFromText(Ljava/lang/String;Z)(circuit, subcircuitsOnly); }),
	        
	        // Circuit export/import - JSON format
	        exportAsJson: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::exportAsJson()(); } ),
	        exportAsJsonWithState: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::exportAsJsonWithState()(); } ),
	        exportAsSpice: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::exportAsSpice()(); } ),
	        importFromJson: $entry(function(json) { that.@com.lushprojects.circuitjs1.client.CirSim::importFromJson(Ljava/lang/String;)(json); } ),
	        
	        // Circuit management
	        clearCircuit: $entry(function() { that.@com.lushprojects.circuitjs1.client.CirSim::clearCircuit()(); } ),
	        
	        // SVG export
	        getCircuitAsSVG: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::doExportAsSVGFromAPI()(); } ),
	        
	        // Scope access
	        getScopeCount: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getScopeCount()(); } ),
	        getScopeInfo: $entry(function(i) { return that.@com.lushprojects.circuitjs1.client.CirSim::getScopeInfo(I)(i); } ),
	        getScopeData: $entry(function(scopeIdx, plotIdx) { return that.@com.lushprojects.circuitjs1.client.CirSim::getScopeData(II)(scopeIdx, plotIdx); } ),
	        
	        // Logging
	        getLogs: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getLogs()(); } ),
	        getLastLogs: $entry(function(count) { return that.@com.lushprojects.circuitjs1.client.CirSim::getLastLogs(I)(count); } ),
	        getLogCount: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::getLogCount()(); } ),
	        addLog: $entry(function(msg) { that.@com.lushprojects.circuitjs1.client.CirSim::addLog(Ljava/lang/String;)(msg); } ),
	        clearLogs: $entry(function() { that.@com.lushprojects.circuitjs1.client.CirSim::clearLogs()(); } ),
	        
	        // Canvas
			redrawCanvasSize: $entry(function() { return that.@com.lushprojects.circuitjs1.client.CirSim::redrawCanvasSize()(); } ),
			
			// Permissions
			allowSave: $entry(function(b) { return that.@com.lushprojects.circuitjs1.client.CirSim::allowSave(Z)(b);})
	    };
	    // Agent API export ($wnd.CircuitJS1Agent), separate from $wnd.CircuitJS1 (PL_AGA Phase 1)
	    @com.lushprojects.circuitjs1.client.agent.AgentJsBridge::install(Lcom/lushprojects/circuitjs1/client/CirSim;)(that);
	}-*/;

    // Fires $wnd.oncircuitjsloaded once start-up has completed (end of init), so a host may call
    // both CircuitJS1 and CircuitJS1Agent from the hook.
    native void callLoadedHook() /*-{
	    var hook = $wnd.oncircuitjsloaded;
	    if (hook)
	    	hook($wnd.CircuitJS1);
	}-*/;

    native void callUpdateHook() /*-{
	    var hook = $wnd.CircuitJS1.onupdate;
	    if (hook)
	    	hook($wnd.CircuitJS1);
	}-*/;

    /**
     * The visible tab's document while {@code DocumentScope} has a background document bound,
     * else null ([SP_AGA_03_08] R1: session hooks must not fire for a background document).
     */
    private CircuitDocument visibleWhileBound;

    CircuitDocument getVisibleWhileBound() {
        return visibleWhileBound;
    }

    /** The visible tab's document, also while a background document is bound. */
    @Override
    protected CircuitDocument menuDocument() {
        return visibleWhileBound != null ? visibleWhileBound : getActiveDocument();
    }

    void setVisibleWhileBound(CircuitDocument doc) {
        visibleWhileBound = doc;
    }

    // The user's onanalyze hook belongs to the visible tab: skipped while an agent call has a
    // background document bound (its analysis is not the visible circuit's).
    void callAnalyzeHook() {
        if (visibleWhileBound != null && getActiveDocument() != visibleWhileBound) {
            return;
        }
        callAnalyzeHookNative();
    }

    private native void callAnalyzeHookNative() /*-{
        var hook = $wnd.CircuitJS1.onanalyze;
        if (hook)
            hook($wnd.CircuitJS1);
    }-*/;

    // The user's ontimestep hook belongs to the visible tab: skipped while an agent run steps a
    // background document (its timesteps are not the visible circuit's), as callAnalyzeHook does.
    void callTimeStepHook() {
        if (visibleWhileBound != null && getActiveDocument() != visibleWhileBound) {
            return;
        }
        callTimeStepHookNative();
    }

    private native void callTimeStepHookNative() /*-{
	    var hook = $wnd.CircuitJS1.ontimestep;
	    if (hook)
	    	hook($wnd.CircuitJS1);
	}-*/;

    native void callSVGRenderedHook(String svgData) /*-{
		var hook = $wnd.CircuitJS1.onsvgrendered;
		if (hook)
			hook($wnd.CircuitJS1, svgData);
	}-*/;

}