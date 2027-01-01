package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;

public class CircuitInfo extends BaseCirSimDelegate {

    /** A larger file is not read for the comparison; it counts as changed. */
    private static final int MAX_COMPARED_BYTES = 10 * 1024 * 1024;

    /** Path to the current circuit file */
    String filePath;
    /** Name of the current circuit file */
    String fileName;
    /**
     * [SP_FBR_02_05] The file's text as this document last read or wrote it ({@link #stampOf}), or
     * null when unknown: Save asks before it overwrites a file with another text.
     */
    String fileStamp;
    /** Name of the last saved file */
    String lastFileName;

    /**
     * Single per-document "modified since last save/load" state. Read it through
     * {@link #isModified()}; UI code changes it through {@code CirSim.setUnsavedChanges},
     * which also refreshes the window title and the tab "*" marker.
     */
    private boolean modified;
    private int changeCount;
    /** [SP_FBR_02_05] A Save of this document waits for its file answers: no second one is started. */
    boolean savePending;
    /** The circuit changed since its last analysis: the next frame analyses it. */
    public boolean analyzeFlag;
    /** The DC operating point is being looked for ({@link CircuitSimulator#findOperatingPoint}). */
    public boolean dcAnalysisFlag;
    /** Flag for developer mode */
    public boolean developerMode = false;
    /** Flag to show resistance in voltage sources */
    public boolean showResistanceInVoltageSources;
    /** Flag to hide the information box */
    public boolean hideInfoBox;
    /** Flag to hide the menu */
    public boolean hideMenu = false;
    /** Flag for European resistor style */
    public boolean euroSetting;
    /** Flag for European-style logic gates */
    public boolean euroGates = false;
    /** Flag for printable version */
    public boolean printable = false;
    /** Flag for conventional current direction */
    public boolean convention = true;
    /** Flag for European resistor style */
    public boolean euroRes = false;
    /** Flag for US resistor style */
    public boolean usRes = false;
    /** Flag indicating if the simulation is running */
    public boolean running = false;
    /** Flag to disable editing */
    public boolean noEditing = false;
    /** Flag to enable editing with the mouse wheel */
    public boolean mouseWheelEdit = false;

    /** Initial circuit to load */
    String startCircuit = null;
    /** Initial label for the circuit */
    String startLabel = null;
    /** Initial circuit definition as text */
    String startCircuitText = null;
    /** Link to the initial circuit */
    String startCircuitLink = null;
    /** Color for positive voltage */
    String positiveColor = null;
    /** Color for negative voltage */
    String negativeColor = null;
    /** Color for neutral voltage/ground */
    String neutralColor = null;
    /** Color for selected components */
    String selectColor = null;
    /** Color for current flow visualization */
    String currentColor = null;

    /** Requested mouse mode */
    String mouseModeReq = null;

    public CircuitInfo(BaseCirSim cirSim, CircuitDocument circuitDocument) {
        super(cirSim, circuitDocument);
    }

    /** @return the path of the document's file, or null when it has none */
    public String getFilePath() {
        return filePath;
    }

    /** @return the name of the document's file, or null when it has none */
    public String getFileName() {
        return fileName;
    }

    /**
     * Links the document to its file after an open or a save; no UI refresh (the caller refreshes
     * the title through {@code CirSim.setUnsavedChanges}).
     *
     * @param path null when the document must not be saved over the file it came from
     * @param text the file's text, or null when the document does not hold all of it (Save then asks)
     */
    void setFile(String path, String name, String text) {
        filePath = path;
        fileName = name;
        fileStamp = path == null || text == null ? null : stampOf(text);
    }

    /** The content no longer comes from the file: Save asks for a path. */
    void unlinkFile() {
        filePath = null;
        fileStamp = null;
    }

    /** @return a short fingerprint of a file's text */
    static String stampOf(String text) {
        return text.length() + ":" + text.hashCode();
    }

    /**
     * Asks whether the linked file exists with another text than this document last read or
     * wrote (changed by another program or tab, or a restored older session). The answer comes
     * later ([SP_DSH_02_02]).
     */
    void checkFileChangedOutside(final FileCheck check) {
        final String path = filePath;
        ShellBridge.read(path, MAX_COMPARED_BYTES, (file, error) -> {
            if (path == null || !path.equals(filePath)) {
                // the document was linked to another file meanwhile
                check.done(false);
            } else if (error == null) {
                check.done(!stampOf(file.text).equals(fileStamp));
            } else {
                // a file that exists and cannot be compared counts as changed
                // a path the shell refuses as not absolute names no file, as a missing one
                check.done(!error.is(ShellBridge.NOT_FOUND) && !error.is(ShellBridge.UNAVAILABLE)
                        && !error.is(ShellBridge.INVALID));
            }
        });
    }

    /** Receives the answer of {@link #checkFileChangedOutside}. */
    interface FileCheck {
        void done(boolean changedOutside);
    }

    /** @return true if this document has changes that were not saved/exported yet */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public boolean isModified() {
        return modified;
    }

    /** Sets the modified state of this document (no UI refresh; see CirSim.setUnsavedChanges). */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setModified(boolean modified) {
        this.modified = modified;
        if (modified) {
            // counts every call, also one that restates the flag (a switch back to a modified
            // tab): a Save that waited then leaves the document modified, the safe side
            changeCount++;
        }
    }

    /**
     * @return a number that grows with every change of this document; a save compares it with the
     *         one it took with the content, to see a change made while the write waited
     */
    public int getChangeCount() {
        return changeCount;
    }

    void loadQueryParameters() {
        QueryParameters qp = new QueryParameters();
        try {
            CirSim cirSim = (CirSim) this.cirSim;

            String cct = qp.getValue("cct");
            if (cct != null) {
                startCircuitText = cct.replace("%24", "$");
            }
            if (startCircuitText == null) {
                startCircuitText = CirSim.getElectronStartCircuitText();
            }
            String ctz = qp.getValue("ctz");
            if (ctz != null) {
                startCircuitText = cirSim.decompress(ctz);
                if (startCircuitText == null) {
                    startCircuitText = ""; // damaged: the user is told
                }
            }
            startCircuit = qp.getValue("startCircuit");
            startLabel = qp.getValue("startLabel");
            startCircuitLink = qp.getValue("startCircuitLink");
            euroRes = qp.getBooleanValue("euroResistors", false);
            euroGates = qp.getBooleanValue("IECGates",
                    OptionsManager.getBoolOptionFromStorage("euroGates", cirSim.weAreInGermany()));
            usRes = qp.getBooleanValue("usResistors", false);
            running = qp.getBooleanValue("running", false);
            hideMenu = qp.getBooleanValue("hideMenu", false);
            printable = qp.getBooleanValue("whiteBackground",
                    OptionsManager.getBoolOptionFromStorage("whiteBackground", false));
            convention = qp.getBooleanValue("conventionalCurrent",
                    OptionsManager.getBoolOptionFromStorage("conventionalCurrent", true));
            noEditing = !qp.getBooleanValue("editable", true);
            mouseWheelEdit = qp.getBooleanValue("mouseWheelEdit",
                    OptionsManager.getBoolOptionFromStorage("mouseWheelEdit", true));
            positiveColor = qp.getValue("positiveColor");
            negativeColor = qp.getValue("negativeColor");
            neutralColor = qp.getValue("neutralColor");
            selectColor = qp.getValue("selectColor");
            currentColor = qp.getValue("currentColor");
            mouseModeReq = qp.getValue("mouseMode");
            hideInfoBox = qp.getBooleanValue("hideInfoBox", false);

            euroSetting = false;
            if (euroRes) {
                euroSetting = true;
            } else if (!usRes) {
                euroSetting = OptionsManager.getBoolOptionFromStorage("euroResistors", !cirSim.weAreInUS(true));
            }

        } catch (Exception e) {
            CirSim.console(e.toString());
        }
    }
}
