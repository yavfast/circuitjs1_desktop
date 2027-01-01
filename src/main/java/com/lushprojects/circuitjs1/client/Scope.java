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

import jsinterop.annotations.JsMethod;
import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.lushprojects.circuitjs1.client.dialog.ScopePropertiesDialog;
import com.lushprojects.circuitjs1.client.element.AudioOutputElm;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.LogicOutputElm;
import com.lushprojects.circuitjs1.client.element.OutputElm;
import com.lushprojects.circuitjs1.client.element.ProbeElm;
import com.lushprojects.circuitjs1.client.element.TestPointElm;
import com.lushprojects.circuitjs1.client.element.TransistorElm;
import com.lushprojects.circuitjs1.client.element.WireElm;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;

public class Scope extends BaseCirSimDelegate {
    private static final int FLAG_YELM = 32;

    // bunch of other flags go here, see getFlags()
    private static final int FLAG_IVALUE = 2048; // Flag to indicate if IVALUE is included in dump
    private static final int FLAG_PLOTS = 4096; // new-style dump with multiple plots
    private static final int FLAG_PERPLOTFLAGS = 1 << 18; // new-new style dump with plot flags
    private static final int FLAG_PERPLOT_MAN_SCALE = 1 << 19; // new-new style dump with manual included in each plot
    private static final int FLAG_MAN_SCALE = 16;
    private static final int FLAG_DIVISIONS = 1 << 21; // dump manDivisions
    private static final int FLAG_TRIGGER = 1 << 22; // dump trigger settings
    private static final int FLAG_HISTORY = 1 << 23; // dump history/persistence settings
    private static final int FLAG_SHOW_P2P = 1 << 24;
    private static final int FLAG_SHOW_PHASE = 1 << 25;
    // other flags go here too, see getFlags()

    public static final int TRIG_MODE_AUTO = 0;
    public static final int TRIG_MODE_NORMAL = 1;
    public static final int TRIG_MODE_SINGLE = 2;

    public static final int TRIG_SLOPE_RISING = 0;
    public static final int TRIG_SLOPE_FALLING = 1;

    public static final int HISTORY_CAPTURE_MANUAL = 0;
    public static final int HISTORY_CAPTURE_ON_TRIGGER = 1;

    public static final int VAL_POWER = 7;
    public static final int VAL_POWER_OLD = 1;
    public static final int VAL_VOLTAGE = 0;
    public static final int VAL_CURRENT = 3;
    public static final int VAL_IB = 1;
    public static final int VAL_IC = 2;
    public static final int VAL_IE = 3;
    public static final int VAL_VBE = 4;
    public static final int VAL_VBC = 5;
    public static final int VAL_VCE = 6;
    public static final int VAL_R = 2;
    /** [SP_SCP_02_12] The voltage of pin n is the value VAL_PIN + n. */
    public static final int VAL_PIN = 100;
    public static final int UNITS_V = 0;
    public static final int UNITS_A = 1;
    public static final int UNITS_W = 2;
    public static final int UNITS_OHMS = 3;
    public static final int UNITS_COUNT = 4;
    public static final double[] multa = {2.0, 2.5, 2.0};
    public static final int V_POSITION_STEPS = 200;
    public static final double MIN_MAN_SCALE = 1e-9;

    private int scopePointCount = 128;
    private FFT fft;
    public int position;
    // speed is sim timestep units per pixel
    public int speed;
    int stackCount; // number of scopes in this column
    private String text;
    public Rectangle rect;
    private boolean manualScale;
    public boolean showI, showV, showScale, showMax, showMin, showP2P, showFreq;
    public boolean plot2d;
    public boolean plotXY;
    public boolean maxScale;

    public boolean logSpectrum;
    public boolean showFFT, showNegative, showRMS, showAverage, showDutyCycle, showPhase, showElmInfo;
    public Vector<ScopePlot> plots, visiblePlots;
    private int draw_ox, draw_oy;
    private Canvas imageCanvas;
    private Canvas scratchCanvas; // see rescale2dView
    private Graphics graphics;
    private int alphaCounter = 0;
    // scopeTimeStep to check if sim timestep has changed from previous value when redrawing
    private double scopeTimeStep;
    private final double[] scale; // Max value to scale the display to show - indexed for each value of UNITS - e.g. UNITS_V, UNITS_A etc.
    private final boolean[] reduceRange;
    private final XYScale axes = new XYScale(); // for X-Y plots with an automatic scale
    private double wheelDeltaY;
    int selectedPlot;
    private ScopePropertiesDialog properties;
    private double gridStepX, gridStepY;
    private double maxValue, minValue;
    public int manDivisions; // Number of vertical divisions when in manual mode
    private static final int DEFAULT_DIVISIONS = 8;
    private static final int MAX_DIVISIONS = 1000; // in the stored defaults
    /** The divisions the user chose last, for new scopes. */
    static int lastManDivisions = DEFAULT_DIVISIONS;
    private static final int DEFAULTS_TRACES = 15; // where the traces begin in the stored defaults
    private boolean drawGridLines;
    private boolean somethingSelected;

    private static double cursorTime;
    private static int cursorColumn; // of the screen, where the mouse is
    private static int cursorUnits;
    private static Scope cursorScope;

    // [SP_SCP_02_11] The drag that measures: from the point of the press to the cursor
    private static Scope measuredScope;
    private static ScopePlot measuredPlot;
    /** Where the drag began: the simulated time, with a trigger the time from the trigger. */
    private static double measureStart;
    private static boolean measureFromTrigger;

    /** What the logarithmic spectrum shows below its highest line, in dB. */
    private static final int SPECTRUM_RANGE = 80;
    private double[] spectrum; // the lines drawn last, for the value at the cursor
    private double spectrumPeak;

    // [SP_AGA_02_08] Offscreen draw (agent render, CircuitRenderer.OffscreenImage): while one is drawn,
    // every scope it draws keeps its live state. A scope saves the fields a draw writes when it is
    // first touched and gets them back at the end; its graph is never reset, its time base and
    // trigger capture never advance, and its plot does not fade. The scopes the visible tab shows
    // therefore look the same on the next frame as without the offscreen draw.
    private static java.util.List<Scope> offscreenTouched;
    private DrawState offscreenSaved;
    /** An exported picture is drawn: without the settings wheel, the cursor and marks of the pointer. */
    private static boolean drawingPicture;

    /** The scope fields a draw writes (a draw never writes its plots' sample buffers). */
    private static final class DrawState {
        final Rectangle rect;
        final int alphaCounter, selectedPlot, textY, drawOx, drawOy;
        final double[] scale;
        final boolean[] reduceRange;
        final double gridStepX, gridStepY, maxValue, minValue;
        final boolean drawGridLines, somethingSelected, showNegative;
        /** {@code plotOffset} and {@code gridMult} of every plot (drawPlot writes them). */
        final double[] plotOffset, gridMult;

        DrawState(Scope s) {
            int n = s.plots == null ? 0 : s.plots.size();
            plotOffset = new double[n];
            gridMult = new double[n];
            for (int i = 0; i < plotOffset.length; i++) {
                plotOffset[i] = s.plots.get(i).plotOffset;
                gridMult[i] = s.plots.get(i).gridMult;
            }
            rect = s.rect;
            alphaCounter = s.alphaCounter;
            selectedPlot = s.selectedPlot;
            textY = s.textY;
            drawOx = s.draw_ox;
            drawOy = s.draw_oy;
            scale = java.util.Arrays.copyOf(s.scale, s.scale.length);
            reduceRange = java.util.Arrays.copyOf(s.reduceRange, s.reduceRange.length);
            gridStepX = s.gridStepX;
            gridStepY = s.gridStepY;
            maxValue = s.maxValue;
            minValue = s.minValue;
            drawGridLines = s.drawGridLines;
            somethingSelected = s.somethingSelected;
            showNegative = s.showNegative;
        }

        void restore(Scope s) {
            s.rect = rect;
            s.alphaCounter = alphaCounter;
            s.selectedPlot = selectedPlot;
            s.textY = textY;
            s.draw_ox = drawOx;
            s.draw_oy = drawOy;
            System.arraycopy(scale, 0, s.scale, 0, scale.length);
            System.arraycopy(reduceRange, 0, s.reduceRange, 0, reduceRange.length);
            s.gridStepX = gridStepX;
            s.gridStepY = gridStepY;
            s.maxValue = maxValue;
            s.minValue = minValue;
            s.drawGridLines = drawGridLines;
            s.somethingSelected = somethingSelected;
            s.showNegative = showNegative;
            for (int i = 0; s.plots != null && i < plotOffset.length && i < s.plots.size(); i++) {
                s.plots.get(i).plotOffset = plotOffset[i];
                s.plots.get(i).gridMult = gridMult[i];
            }
        }
    }

    /** Starts an offscreen draw (see {@link #endOffscreenDraw()}); not nested. */
    static void beginOffscreenDraw() {
        offscreenTouched = new java.util.ArrayList<>();
    }

    /** Ends an offscreen draw: every scope it touched gets its live draw state back. */
    static void endOffscreenDraw() {
        java.util.List<Scope> touched = offscreenTouched;
        offscreenTouched = null;
        if (touched != null) {
            for (Scope s : touched) {
                s.offscreenSaved.restore(s);
                s.offscreenSaved = null;
            }
        }
    }

    /** @return true while an offscreen image is drawn; saves this scope's draw state on first use */
    private boolean offscreen() {
        if (offscreenTouched == null) {
            return false;
        }
        if (offscreenSaved == null) {
            offscreenSaved = new DrawState(this);
            offscreenTouched.add(this);
        }
        return true;
    }

    // Trigger/timebase (time-domain only)
    private static final int NO_TRIGGER = Integer.MIN_VALUE;
    private boolean triggerEnabled = false;
    private int triggerMode = TRIG_MODE_AUTO;
    private int triggerSlope = TRIG_SLOPE_RISING;
    private double triggerLevel = 0.0;
    private double triggerHoldoff = 0.0; // seconds
    private double triggerPosition = 0.25; // fraction of screen used as pre-trigger
    private int triggerSource = 0; // index in visiblePlots

    private boolean singleTriggered = false;
    private int singleFrozenStartIndex = 0;
    private double singleFrozenRightEdgeTime = 0.0;
    private double singleFrozenTriggerTime = 0.0;
    private double lastTriggerTime = -1;
    private int lastTriggeredStartIndex = -1;

    // Current draw cycle timebase; null means rolling/free-run
    private Integer timeBaseStartIndexOverride = null;
    private double timeBaseRightEdgeTime = 0.0;
    private double timeBaseTriggerTime = 0.0;

    // Last displayed timebase start index (used to freeze display in NORMAL/SINGLE when no trigger is found)
    private int lastDisplayedStartIndex = 0;

    // History / persistence overlay (time-domain only)
    static class HistoryFrame {
        final int width;
        final double[] minValues;
        final double[] maxValues;
        final String color;

        HistoryFrame(int width, double[] minValues, double[] maxValues, String color) {
            this.width = width;
            this.minValues = minValues;
            this.maxValues = maxValues;
            this.color = color;
        }
    }

    private boolean historyEnabled = false;
    private int historyDepth = 8;
    private int historyCaptureMode = HISTORY_CAPTURE_ON_TRIGGER;
    private int historySource = 0; // index in visiblePlots
    private final Vector<HistoryFrame> historyFrames = new Vector<>();
    private int lastHistoryCapturedStartIndex = -1;

    // Triggered display frame (time-domain only). Used for stable display in NORMAL/SINGLE modes.
    static class TriggerFrame {
        final int width;
        final Map<ScopePlot, ScopePlot.Columns> columns;
        final int startIndex;
        final double rightEdgeTime;
        final double triggerTime;

        TriggerFrame(int width, Map<ScopePlot, ScopePlot.Columns> columns,
                     int startIndex, double rightEdgeTime, double triggerTime) {
            this.width = width;
            this.columns = columns;
            this.startIndex = startIndex;
            this.rightEdgeTime = rightEdgeTime;
            this.triggerTime = triggerTime;
        }
    }

    private TriggerFrame triggerFrame;

    private boolean shouldUseTriggerFrameForDisplay() {
        if (!triggerEnabled || !isTriggerAvailable()) {
            return false;
        }
        if (triggerMode != TRIG_MODE_NORMAL && triggerMode != TRIG_MODE_SINGLE) {
            return false;
        }
        return hasFittingFrame();
    }

    /** The frame held has the width of the scope and all its plots; it may have more, removed since. */
    private boolean hasFittingFrame() {
        return triggerFrame != null && triggerFrame.width == rect.width && triggerFrame.columns.keySet().containsAll(plots);
    }

    private void captureTriggerFrame(int startIndex, double rightEdgeTime, double triggerTime) {
        int width = rect.width;
        if (width < 2 || plots == null || plots.isEmpty()) {
            triggerFrame = null;
            return;
        }

        Map<ScopePlot, ScopePlot.Columns> columns = new HashMap<>();
        for (ScopePlot plot : plots) {
            columns.put(plot, plot.getColumns(startIndex, width));
        }

        triggerFrame = new TriggerFrame(width, columns, startIndex, rightEdgeTime, triggerTime);
    }

    public Scope(BaseCirSim s, CircuitDocument circuitDocument) {
        super(s, circuitDocument);
        scale = new double[UNITS_COUNT];
        reduceRange = new boolean[UNITS_COUNT];
        manDivisions = lastManDivisions;

        rect = new Rectangle(0, 0, 1, 1);
        imageCanvas = Canvas.createIfSupported();
        graphics = new Graphics(imageCanvas.getContext2d());
        allocImage();
        initialize();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void showCurrent(boolean b) {
        showI = b;
        if (b && !showingVoltageAndMaybeCurrent()) {
            setValue(0);
        }
        calcVisiblePlots();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void showVoltage(boolean b) {
        showV = b;
        if (b && !showingVoltageAndMaybeCurrent()) {
            setValue(0);
        }
        calcVisiblePlots();
    }

    void showMax(boolean b) {
        showMax = b;
    }

    void showScale(boolean b) {
        showScale = b;
    }

    void showMin(boolean b) {
        showMin = b;
    }

    void showFreq(boolean b) {
        showFreq = b;
    }

    void showFFT(boolean b) {
        showFFT = b;
        if (!showFFT) {
            fft = null;
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setManualScale(boolean value, boolean roundup) {
        if (value != manualScale) {
            clear2dView();
        }
        manualScale = value;
        for (ScopePlot p : plots) {
            if (!p.manScaleSet) {
                p.manScale = getManScaleFromMaxScale(p.units, roundup);
                p.manVPosition = 0;
                p.manScaleSet = true;
            }
        }
    }

    public void resetGraph() {
        resetGraph(false);
    }

    public void resetGraph(boolean full) {
        // before the first layout the scope has no width: room for the columns of a run without a frame
        scopePointCount = rect.width > 1 ? 1 : 512;
        while (scopePointCount <= rect.width) {
            scopePointCount *= 2;
        }
        if (plots == null) {
            plots = new Vector<>();
        }
        showNegative = false;
        axes.restart();
        for (ScopePlot plot : plots) {
            plot.reset(scopePointCount, speed, full);
        }
        clearHistory();
        triggerFrame = null;
        timeBaseStartIndexOverride = null;
        rearmSingleTrigger();
        lastDisplayedStartIndex = 0;
        calcVisiblePlots();
        scopeTimeStep = simulator().maxTimeStep;
        allocImage();
    }

    public boolean isTriggerAvailable() {
        return !(showFFT || plot2d || plotXY);
    }

    public boolean isHistoryAvailable() {
        return !(showFFT || plot2d || plotXY);
    }

    public boolean isTriggerEnabled() {
        return triggerEnabled;
    }

    public void setTriggerEnabled(boolean enabled) {
        triggerEnabled = enabled;
        if (!enabled) {
            timeBaseStartIndexOverride = null;
            timeBaseRightEdgeTime = simulator().t;
            triggerFrame = null;
            rearmSingleTrigger();
        }
    }

    public int getTriggerMode() {
        return triggerMode;
    }

    public void setTriggerMode(int mode) {
        triggerMode = mode;
        if (triggerMode != TRIG_MODE_NORMAL && triggerMode != TRIG_MODE_SINGLE) {
            triggerFrame = null;
        }
        rearmSingleTrigger();
    }

    public int getTriggerSlope() {
        return triggerSlope;
    }

    public void setTriggerSlope(int slope) {
        triggerSlope = slope;
    }

    public double getTriggerLevel() {
        return triggerLevel;
    }

    public void setTriggerLevel(double level) {
        triggerLevel = level;
    }

    public double getTriggerHoldoff() {
        return triggerHoldoff;
    }

    public void setTriggerHoldoff(double holdoffSeconds) {
        triggerHoldoff = Math.max(0, holdoffSeconds);
    }

    public double getTriggerPosition() {
        return triggerPosition;
    }

    public void setTriggerPosition(double posFraction) {
        triggerPosition = Math.max(0, Math.min(1, posFraction));
    }

    public int getTriggerSource() {
        return triggerSource;
    }

    public void setTriggerSource(int idx) {
        triggerSource = idx;
    }

    public void rearmSingleTrigger() {
        singleTriggered = false;
        singleFrozenStartIndex = 0;
        singleFrozenRightEdgeTime = 0.0;
        singleFrozenTriggerTime = 0.0;
        lastTriggeredStartIndex = -1;
        lastTriggerTime = -1;
        if (triggerMode == TRIG_MODE_SINGLE) {
            triggerFrame = null;
        }
    }

    public boolean isHistoryEnabled() {
        return historyEnabled;
    }

    public void setHistoryEnabled(boolean enabled) {
        historyEnabled = enabled;
        if (!enabled) {
            clearHistory();
        }
    }

    public int getHistoryDepth() {
        return historyDepth;
    }

    public void setHistoryDepth(int depth) {
        historyDepth = Math.max(1, Math.min(64, depth));
        trimHistoryToDepth();
    }

    public int getHistoryCaptureMode() {
        return historyCaptureMode;
    }

    public void setHistoryCaptureMode(int mode) {
        historyCaptureMode = mode;
    }

    public int getHistorySource() {
        return historySource;
    }

    public void setHistorySource(int idx) {
        historySource = idx;
    }

    public void clearHistory() {
        historyFrames.clear();
        lastHistoryCapturedStartIndex = -1;
    }

    public void captureHistoryNow() {
        if (!historyEnabled || !isHistoryAvailable()) {
            return;
        }
        ScopePlot p = getHistorySourcePlot();
        if (p == null) {
            return;
        }
        captureHistoryFrame(p, getPlotStartIndex(p));
    }

    private void trimHistoryToDepth() {
        while (historyFrames.size() > historyDepth) {
            historyFrames.remove(0);
        }
    }

    private ScopePlot getTriggerSourcePlot() {
        if (visiblePlots.isEmpty()) {
            return null;
        }
        int idx = triggerSource;
        if (idx < 0 || idx >= visiblePlots.size()) {
            idx = 0;
        }
        return visiblePlots.get(idx);
    }

    private ScopePlot getHistorySourcePlot() {
        if (visiblePlots.isEmpty()) {
            return null;
        }
        int idx = historySource;
        if (idx < 0 || idx >= visiblePlots.size()) {
            idx = 0;
        }
        return visiblePlots.get(idx);
    }

    /** The time base is set by a trigger or held, not rolling. An X/Y picture or a spectrum has none. */
    private boolean hasTriggerTimeBase() {
        return triggerEnabled && isTriggerAvailable() && timeBaseStartIndexOverride != null;
    }

    /** @return the number of the first column shown ({@link ScopePlot#head}) */
    private int getPlotStartIndex(ScopePlot plot) {
        if (hasTriggerTimeBase()) {
            return timeBaseStartIndexOverride;
        }
        return plot.startIndex(rect.width);
    }

    private double getTimeBaseRightEdgeTime() {
        if (hasTriggerTimeBase()) {
            return timeBaseRightEdgeTime;
        }
        return simulator().t;
    }

    private int getTriggerPixelX() {
        int width = rect.width;
        if (width <= 0) {
            return 0;
        }
        int pre = (int) Math.round(width * triggerPosition);
        if (pre < 0) pre = 0;
        if (pre > width - 1) pre = width - 1;
        return pre;
    }

    private double getTimeBaseTriggerTime() {
        return timeBaseTriggerTime;
    }

    /** @return the number of the column the trigger found, or {@link #NO_TRIGGER} */
    private int findTriggerIndex(ScopePlot plot, int pre, int post) {
        if (plot == null || plot.sampleValues == null) {
            return NO_TRIGGER;
        }
        int width = rect.width;
        if (width < 4) {
            return NO_TRIGGER;
        }
        int mask = scopePointCount - 1;
        int ptr = plot.ptr;
        int maxSearch = Math.min(scopePointCount - 2, Math.max(width * 4, width + post + 2));

        double dt = simulator().maxTimeStep * speed;
        for (int stepsBack = post; stepsBack < maxSearch; stepsBack++) {
            int cur = (ptr - stepsBack) & mask;
            int prev = (cur - 1) & mask;
            double a = plot.sampleValues[prev];
            double b = plot.sampleValues[cur];
            boolean crossed;
            if (triggerSlope == TRIG_SLOPE_FALLING) {
                crossed = (a > triggerLevel && b <= triggerLevel);
            } else {
                crossed = (a < triggerLevel && b >= triggerLevel);
            }
            if (!crossed) {
                continue;
            }
            double triggerTime = simulator().t - stepsBack * dt;
            if (triggerHoldoff > 0 && lastTriggerTime >= 0 && (triggerTime - lastTriggerTime) < triggerHoldoff) {
                continue;
            }
            lastTriggerTime = triggerTime;
            return plot.head - stepsBack;
        }
        return NO_TRIGGER;
    }

    private void updateTimeBaseForDraw() {
        // If trigger mode is NORMAL (waiting) or SINGLE (armed), and no trigger is found,
        // we should keep displaying the previous frame rather than rolling/free-running.
        final Integer prevStartIndexOverride = timeBaseStartIndexOverride;
        final double prevRightEdgeTime = timeBaseRightEdgeTime;
        final double prevTriggerTime = timeBaseTriggerTime;
        final int prevDisplayedStartIndex = lastDisplayedStartIndex;

        timeBaseStartIndexOverride = null;
        timeBaseRightEdgeTime = simulator().t;
        timeBaseTriggerTime = simulator().t;

        ScopePlot plot = null;
        if (triggerEnabled && isTriggerAvailable() && !visiblePlots.isEmpty()) {
            plot = getTriggerSourcePlot();
        }

        int width = rect.width;

        if (plot != null) {
            int pre = getTriggerPixelX();
            int post = width - pre;

            double dt = simulator().maxTimeStep * speed;

            if (triggerMode == TRIG_MODE_SINGLE && singleTriggered) {
                // Freeze the timebase as captured at the trigger moment.
                if (triggerFrame != null) {
                    timeBaseStartIndexOverride = triggerFrame.startIndex;
                    timeBaseRightEdgeTime = triggerFrame.rightEdgeTime;
                    timeBaseTriggerTime = triggerFrame.triggerTime;
                } else {
                    timeBaseStartIndexOverride = singleFrozenStartIndex;
                    timeBaseRightEdgeTime = singleFrozenRightEdgeTime;
                    timeBaseTriggerTime = singleFrozenTriggerTime;
                }
            } else {
                int triggerIndex = findTriggerIndex(plot, pre, post);
                if (triggerIndex != NO_TRIGGER) {
                    int startIndex = triggerIndex - pre;
                    timeBaseStartIndexOverride = startIndex;
                    lastTriggeredStartIndex = startIndex;

                    int stepsBackEnd = plot.head - (startIndex + width - 1);
                    timeBaseRightEdgeTime = simulator().t - stepsBackEnd * dt;
                    timeBaseTriggerTime = timeBaseRightEdgeTime - post * dt;

                    boolean overwritten = plot.head - startIndex >= scopePointCount;
                    if ((triggerMode == TRIG_MODE_NORMAL || triggerMode == TRIG_MODE_SINGLE)
                            && !(overwritten && hasFittingFrame() && triggerFrame.startIndex == startIndex)) {
                        // Capture a stable display frame so the ring buffer overwrites don't change the display.
                        captureTriggerFrame(startIndex, timeBaseRightEdgeTime, timeBaseTriggerTime);
                    }

                    if (historyEnabled && historyCaptureMode == HISTORY_CAPTURE_ON_TRIGGER) {
                        if (lastHistoryCapturedStartIndex != startIndex) {
                            captureHistoryFrame(getHistorySourcePlot(), startIndex);
                            lastHistoryCapturedStartIndex = startIndex;
                        }
                    }

                    if (triggerMode == TRIG_MODE_SINGLE) {
                        singleTriggered = true;
                        singleFrozenStartIndex = startIndex;
                        singleFrozenRightEdgeTime = timeBaseRightEdgeTime;
                        singleFrozenTriggerTime = timeBaseTriggerTime;
                    }
                } else if (triggerMode == TRIG_MODE_NORMAL || triggerMode == TRIG_MODE_SINGLE) {
                    // no trigger found
                    // NORMAL: hold the last displayed frame until a trigger is found.
                    // SINGLE (armed): also hold the last displayed frame until the first trigger.
                    if (!hasFittingFrame()) {
                        // Initialize a stable frame from the current rolling window.
                        int startIndex = plot.startIndex(width);
                        double rightEdgeTime = simulator().t;
                        double triggerTime = rightEdgeTime - post * dt;
                        captureTriggerFrame(startIndex, rightEdgeTime, triggerTime);
                    }

                    if (triggerFrame != null) {
                        timeBaseStartIndexOverride = triggerFrame.startIndex;
                        timeBaseRightEdgeTime = triggerFrame.rightEdgeTime;
                        timeBaseTriggerTime = triggerFrame.triggerTime;
                    } else {
                        timeBaseStartIndexOverride = (prevStartIndexOverride != null) ? prevStartIndexOverride : prevDisplayedStartIndex;
                        timeBaseRightEdgeTime = prevRightEdgeTime;
                        timeBaseTriggerTime = prevTriggerTime;
                    }
                }
                // AUTO: fall back to rolling (null override)
            }
        }

        // Record the displayed start index so we can freeze from a rolling state next draw.
        ScopePlot recordPlot = (plot != null) ? plot : (!plots.isEmpty() ? plots.get(0) : null);
        if (recordPlot != null && width > 0) {
            lastDisplayedStartIndex = (timeBaseStartIndexOverride != null) ? timeBaseStartIndexOverride : recordPlot.startIndex(width);
        }
    }

    private void captureHistoryFrame(ScopePlot plot, int startIndex) {
        if (plot == null || plot.elm == null || rect.width < 2) {
            return;
        }
        int width = rect.width;
        if (plot.minValues == null || plot.maxValues == null) {
            return;
        }
        int mask = scopePointCount - 1;
        double[] min = new double[width];
        double[] max = new double[width];
        for (int i = 0; i < width; i++) {
            int ip = (startIndex + i) & mask;
            min[i] = plot.minValues[ip];
            max[i] = plot.maxValues[ip];
        }
        historyFrames.add(new HistoryFrame(width, min, max, plot.color));
        trimHistoryToDepth();
    }

    public void setManualScaleValue(int plotId, double d) {
        if (plotId >= visiblePlots.size()) {
            return; // Shouldn't happen, but just in case...
        }
        clear2dView();
        visiblePlots.get(plotId).manScale = d;
        visiblePlots.get(plotId).manScaleSet = true;
    }

    public double getScaleValue() {
        if (visiblePlots.isEmpty()) {
            return 0;
        }
        ScopePlot p = visiblePlots.get(0);
        return scale[p.units];
    }

    public String getScaleUnitsText() {
        if (visiblePlots.isEmpty()) {
            return "V";
        }
        ScopePlot p = visiblePlots.get(0);
        return getScaleUnitsText(p.units);
    }

    public static String getScaleUnitsText(int units) {
        switch (units) {
            case UNITS_A:
                return "A";
            case UNITS_OHMS:
                return Locale.ohmString;
            case UNITS_W:
                return "W";
            default:
                return "V";
        }
    }

    public void setManDivisions(int d) {
        manDivisions = lastManDivisions = d;
    }

    boolean active() {
        return !plots.isEmpty() && plots.get(0).elm != null;
    }

    void initialize() {
        initialize(true);
    }

    /** @param userDefaults false for a scope that is read from a file: it must not depend on what the user saved as default */
    private void initialize(boolean userDefaults) {
        resetGraph();
        scale[UNITS_W] = scale[UNITS_OHMS] = scale[UNITS_V] = 5;
        scale[UNITS_A] = .1;
        axes.set(XYScale.DEFAULT_X, XYScale.DEFAULT_Y);
        speed = 64;
        showMax = true;
        showV = showI = false;
        showScale = showFreq = manualScale = showMin = showP2P = showElmInfo = false;
        showFFT = false;
        plot2d = plotXY = false;
        showRMS = showAverage = showDutyCycle = showPhase = maxScale = logSpectrum = false;
        manDivisions = userDefaults ? lastManDivisions : DEFAULT_DIVISIONS;
        triggerEnabled = false;
        triggerMode = TRIG_MODE_AUTO;
        triggerSlope = TRIG_SLOPE_RISING;
        triggerLevel = triggerHoldoff = 0;
        triggerPosition = .25;
        triggerSource = 0;
        historyEnabled = false;
        historyDepth = 8;
        historyCaptureMode = HISTORY_CAPTURE_ON_TRIGGER;
        historySource = 0;
        if (!userDefaults || !loadDefaults()) {
            // set showV and showI appropriately depending on what plots are present
            for (ScopePlot plot : plots) {
                if (plot.units == UNITS_V) {
                    showV = true;
                }
                if (plot.units == UNITS_A) {
                    showI = true;
                }
            }
        }
        resetGraph(); // with the speed set above
    }

    void calcVisiblePlots() {
        visiblePlots = new Vector<>();
        int vc = 0, ac = 0, oc = 0;
        if (!plot2d) {
            for (ScopePlot plot : plots) {
                if (plot.units == UNITS_V) {
                    if (showV) {
                        visiblePlots.add(plot);
                        plot.assignColor(vc++);
                    }
                } else if (plot.units == UNITS_A) {
                    if (showI) {
                        visiblePlots.add(plot);
                        plot.assignColor(ac++);
                    }
                } else {
                    visiblePlots.add(plot);
                    plot.assignColor(oc++);
                }
            }
        } else { // In 2D mode the visible plots are the first two plots
            for (int i = 0; (i < 2) && (i < plots.size()); i++) {
                visiblePlots.add(plots.get(i));
            }
        }
    }

    public void setRect(Rectangle r) {
        if (offscreen()) {
            // an offscreen draw places the scope in the image only: no graph reset, rect restored
            this.rect = r;
            return;
        }
        int w = this.rect.width, h = this.rect.height;
        this.rect = r;
        if (this.rect.width != w) {
            resetGraph();
        } else if (this.rect.height != h) {
            allocImage();
        }
    }

    int getWidth() {
        return rect.width;
    }

    int rightEdge() {
        return rect.x + rect.width;
    }

    public void setElm(CircuitElm ce) {
        setElm(ce, true);
    }

    /** @param userDefaults see {@link #initialize(boolean)} */
    public void setElm(CircuitElm ce, boolean userDefaults) {
        plots = new Vector<>();
        if (ce instanceof TransistorElm) {
            setValue(VAL_VCE, ce);
        } else {
            setValue(0, ce);
        }
        initialize(userDefaults);
    }

    void addElm(CircuitElm ce) {
        if (ce instanceof TransistorElm) {
            addValue(VAL_VCE, ce);
        } else {
            addValue(0, ce);
        }
    }

    void setValue(int val) {
        if (plots.size() > 2 || plots.isEmpty()) {
            return;
        }
        CircuitElm ce = plots.firstElement().elm;
        if (plots.size() == 2 && plots.get(1).elm != ce) {
            return;
        }
        plot2d = plotXY = false;
        setValue(val, ce);
    }

    void addValue(int val, CircuitElm ce) {
        if (val == 0) {
            plots.add(new ScopePlot(cirSim, circuitDocument, ce, UNITS_V, VAL_VOLTAGE, getManScaleFromMaxScale(UNITS_V, false)));

            // create plot for current if applicable
            if (ce != null &&
                    cirSim.menuManager.dotsCheckItem.getState() &&
                    !(ce instanceof OutputElm ||
                            ce instanceof LogicOutputElm ||
                            ce instanceof AudioOutputElm ||
                            ce instanceof TestPointElm ||
                            ce instanceof ProbeElm)) {
                plots.add(new ScopePlot(cirSim, circuitDocument, ce, UNITS_A, VAL_CURRENT, getManScaleFromMaxScale(UNITS_A, false)));
            }
        } else {
            int u = ce.getScopeUnits(val);
            plots.add(new ScopePlot(cirSim, circuitDocument, ce, u, val, getManScaleFromMaxScale(u, false)));
            if (u == UNITS_V) {
                showV = true;
            }
            if (u == UNITS_A) {
                showI = true;
            }
        }
        calcVisiblePlots();
        resetGraph();
    }

    void setValue(int val, CircuitElm ce) {
        plots = new Vector<>();
        addValue(val, ce);
    }

    void setValues(int val, int ival, CircuitElm ce, CircuitElm yelm) {
        if (ival > 0) {
            plots = new Vector<>();
            plots.add(new ScopePlot(cirSim, circuitDocument, ce, ce.getScopeUnits(val), val, getManScaleFromMaxScale(ce.getScopeUnits(val), false)));
            plots.add(new ScopePlot(cirSim, circuitDocument, ce, ce.getScopeUnits(ival), ival, getManScaleFromMaxScale(ce.getScopeUnits(ival), false)));
            return;
        }
        if (yelm != null) {
            plots = new Vector<>();
            plots.add(new ScopePlot(cirSim, circuitDocument, ce, ce.getScopeUnits(val), 0, getManScaleFromMaxScale(ce.getScopeUnits(val), false)));
            plots.add(new ScopePlot(cirSim, circuitDocument, yelm, ce.getScopeUnits(ival), 0, getManScaleFromMaxScale(ce.getScopeUnits(val), false)));
            return;
        }
        setValue(val);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setText(String s) {
        text = s;
    }

    public String getText() {
        return text;
    }

    public boolean showingValue(int v) {
        for (ScopePlot sp : plots) {
            if (sp.value != v) {
                return false;
            }
        }
        return true;
    }

    // returns true if we have a plot of voltage and nothing else (except current).
    // The default case is a plot of voltage and current, so we're basically checking if that case is true.
    boolean showingVoltageAndMaybeCurrent() {
        boolean gotv = false;
        for (ScopePlot sp : plots) {
            if (sp.value == VAL_VOLTAGE || sp.value >= VAL_PIN) {
                gotv = true;
            } else if (sp.value != VAL_CURRENT) {
                return false;
            }
        }
        return gotv;
    }


    void combine(Scope s) {
        plots = visiblePlots;
        plots.addAll(s.visiblePlots);
        s.plots.removeAllElements();
        calcVisiblePlots();
    }

    /** Settings the flags do not hold, for a scope that shows some traces of {@code from}. */
    private void takeSettings(Scope from) {
        manDivisions = from.manDivisions;
        triggerEnabled = from.triggerEnabled;
        triggerMode = from.triggerMode;
        triggerSlope = from.triggerSlope;
        triggerLevel = from.triggerLevel;
        triggerHoldoff = from.triggerHoldoff;
        triggerPosition = from.triggerPosition;
        triggerSource = historySource = 0; // the traces have other numbers here
        historyEnabled = from.historyEnabled;
        historyDepth = from.historyDepth;
        historyCaptureMode = from.historyCaptureMode;
        for (ScopePlot p : plots) {
            for (ScopePlot q : from.plots) {
                if (p.elm == q.elm && p.value == q.value) {
                    p.manScaleSet = q.manScaleSet;
                    p.manScale = q.manScale;
                    p.manVPosition = q.manVPosition;
                    p.setAcCoupled(q.isAcCoupled());
                }
            }
        }
    }

    // separate this scope's plots into separate scopes and return them in arr[pos], arr[pos+1], etc.  return new length of array.
    int separate(Scope[] arr, int pos) {
        ScopePlot lastPlot = null;
        for (ScopePlot sp : visiblePlots) {
            if (pos >= arr.length) {
                return pos;
            }
            Scope s = new Scope(cirSim, getActiveDocument());
            if (lastPlot != null && lastPlot.elm == sp.elm && lastPlot.value == VAL_VOLTAGE && sp.value == VAL_CURRENT) {
                continue;
            }
            s.setValue(sp.value, sp.elm);
            s.takeSettings(this);
            s.position = pos;
            arr[pos++] = s;
            lastPlot = sp;
            s.setFlags(getFlags());
            s.setSpeed(speed);
        }
        return pos;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void removePlot(int plot) {
        if (plot < visiblePlots.size()) {
            ScopePlot p = visiblePlots.get(plot);
            plots.remove(p);
            calcVisiblePlots();
        }
    }

    /**
     * Calculates the grid size in pixels for 2D plots
     * @param width width of the plot area
     * @param height height of the plot area
     * @param manDivisions number of manual divisions
     * @return grid size in pixels
     */
    public static double calc2dGridPx(int width, int height, int manDivisions) {
        int m = Math.min(width, height);
        return ((double) (m) / 2) / ((double) (manDivisions) / 2 + 0.05);
    }

    // called for each timestep
    public void timeStep() {
        for (ScopePlot plot : plots) {
            plot.timeStep();
        }

        // For 2d plots we draw here rather than in the drawing routine
        if (plot2d && graphics != null && plots.size() >= 2) {
            double v = plots.get(0).lastValue;
            double yval = plots.get(1).lastValue;
            int x, y;
            if (!isManualScale()) {
                double oldX = axes.getX(), oldY = axes.getY();
                if (axes.add(simulator().t, simulator().maxTimeStep * speed * rect.width, v, yval)) {
                    rescale2dView(oldX / axes.getX(), oldY / axes.getY());
                }
                double xa = v / axes.getX();
                double ya = yval / axes.getY();
                x = (int) (rect.width * (1 + xa) * .499);
                y = (int) (rect.height * (1 - ya) * .499);
            } else {
                double gridPx = calc2dGridPx(rect.width, rect.height, manDivisions);
                x = (int) (rect.width * .499 + (v / plots.get(0).manScale) * gridPx + gridPx * manDivisions * (double) (plots.get(0).manVPosition) / (double) (V_POSITION_STEPS));
                y = (int) (rect.height * .499 - (yval / plots.get(1).manScale) * gridPx - gridPx * manDivisions * (double) (plots.get(1).manVPosition) / (double) (V_POSITION_STEPS));

            }
            drawTo(x, y);
        }
    }

    void drawTo(int x2, int y2) {
        if (draw_ox == -1) {
            draw_ox = x2;
            draw_oy = y2;
        }
        graphics.setStrokeStyle(ColorSettings.get().getForegroundColor().getHexValue());
        graphics.drawLine(draw_ox, draw_oy, x2, y2);
        draw_ox = x2;
        draw_oy = y2;
    }

    void clear2dView() {
        if (graphics != null) {
            // Use slightly different color from background for scope area
            if (ColorSettings.get().isPrintable()) {
                graphics.setColor("#eee");
            } else {
                graphics.setColor("#111");
            }
            graphics.fillRect(0, 0, rect.width - 1, rect.height - 1);
        }
        draw_ox = draw_oy = -1;
    }

    /** Draws the picture anew larger or smaller by these factors around the origin, after a change of the scale. */
    private void rescale2dView(double fx, double fy) {
        Context2d context = graphics.getContext();
        if (Math.min(fx, fy) < 1. / 16 || Math.max(fx, fy) > 4 || context == null || rect.width <= 0 || rect.height <= 0) {
            clear2dView(); // nothing of it could be recognised, or a flat scope has no picture
            return;
        }
        if (scratchCanvas == null) {
            scratchCanvas = Canvas.createIfSupported();
        }
        scratchCanvas.setCoordinateSpaceWidth(rect.width); // clears it
        scratchCanvas.setCoordinateSpaceHeight(rect.height);
        scratchCanvas.getContext2d().drawImage(context.getCanvas(), 0, 0);
        int ox = draw_ox, oy = draw_oy;
        clear2dView();
        double cx = rect.width * .499, cy = rect.height * .499;
        context.save();
        context.translate(cx - fx * cx, cy - fy * cy);
        context.scale(fx, fy);
        context.drawImage(scratchCanvas.getCanvasElement(), 0, 0);
        context.restore();
        if (ox != -1) {
            draw_ox = (int) (cx + fx * (ox - cx));
            draw_oy = (int) (cy + fy * (oy - cy));
        }
    }

    public void setMaxScale(boolean s) {
        // This procedure is added to set maxscale to an explicit value instead of just having a toggle
        // We call the toggle procedure first because it has useful side-effects and then set the value explicitly.
        maxScale();
        maxScale = s;
    }

    void maxScale() {
        if (plot2d) {
            double x = 1e-8;
            scale[UNITS_V] *= x;
            scale[UNITS_A] *= x;
            scale[UNITS_OHMS] *= x;
            scale[UNITS_W] *= x;
            axes.set(axes.getX() * x, axes.getY() * x);
            return;
        }
        // toggle max scale.  This isn't on by default because, for the examples, we sometimes want two plots
        // matched to the same scale so we can show one is larger.  Also, for some fast-moving scopes
        // (like for AM detector), the amplitude varies over time but you can't see that if the scale is
        // constantly adjusting.  It's also nice to set the default scale to hide noise and to avoid
        // having the scale moving around a lot when a circuit starts up.
        maxScale = !maxScale;
        showNegative = false;
    }

    void drawFFTVerticalGridLines(Graphics g) {
        // Draw x-grid lines and label the frequencies in the FFT that they point to.
        int prevEnd = 0;
        int divs = 20;
        double maxFrequency = 1 / (simulator().maxTimeStep * speed * divs * 2);
        for (int i = 0; i < divs; i++) {
            int x = rect.width * i / divs;
            if (x < prevEnd) {
                continue;
            }
            String s = ((int) Math.round(i * maxFrequency)) + "Hz";
            int sWidth = (int) Math.ceil(g.measureWidth(s));
            prevEnd = x + sWidth + 4;
            if (i > 0) {
                g.setColor("#880000");
                g.drawLine(x, 0, x, rect.height);
            }
            g.setColor("#FF0000");
            g.drawString(s, x + 2, rect.height);
        }
    }

    void drawFFT(Graphics g) {
        if (fft == null || fft.getSize() != scopePointCount) {
            fft = new FFT(scopePointCount);
        }
        double[] real = new double[scopePointCount];
        double[] imag = new double[scopePointCount];
        ScopePlot plot = (visiblePlots.size() == 0) ? plots.firstElement() : visiblePlots.firstElement();
        int ptr = plot.ptr;
        for (int i = 0; i < scopePointCount; i++) {
            int ii = (ptr - i + scopePointCount) & (scopePointCount - 1);
            // the average over the column: half of max and min would let a frequency above the range of the
            // spectrum through at full strength, as a false low one
            real[i] = plot.meanValues[ii];
            imag[i] = 0;
        }
        fft.fft(real, imag, true);
        // a floor for the noise of the solver, far below the currents of a high resistance
        double maxM = plot.units == UNITS_V ? 1e-8 : 1e-15;
        spectrum = new double[scopePointCount / 2];
        for (int i = 0; i < spectrum.length; i++) {
            spectrum[i] = fft.magnitude(real[i], imag[i]);
            maxM = Math.max(maxM, spectrum[i]);
        }
        spectrumPeak = maxM;
        int prevX = 0;
        g.setColor("#FF0000");
        if (!logSpectrum) {
            int prevHeight = 0;
            int y = (rect.height - 1) - 12;
            for (int i = 0; i < spectrum.length; i++) {
                int x = 2 * i * rect.width / scopePointCount;
                // rect.width may be greater than or less than scopePointCount/2,
                // so x may be greater than or equal to prevX.
                int height = (int) ((spectrum[i] * y) / maxM);
                if (x != prevX) {
                    g.drawLine(prevX, y - prevHeight, x, y - height);
                }
                prevHeight = height;
                prevX = x;
            }
        } else {
            // the frequencies stand below the lowest line
            int top = 5;
            double pixelsPerDb = Math.max(1, rect.height - top - 12) / (double) SPECTRUM_RANGE;
            int step = 20;
            while (step < SPECTRUM_RANGE && step * pixelsPerDb < 15) {
                step *= 2;
            }
            for (int db = 0; db <= SPECTRUM_RANGE; db += step) {
                int y = top + (int) (db * pixelsPerDb);
                String s = -db + " dB";
                g.setColor("#880000");
                g.drawLine(0, y, rect.width, y);
                g.setColor("#FF0000");
                if (db < SPECTRUM_RANGE) {
                    g.drawString(s, rect.width - (int) Math.ceil(g.measureWidth(s)) - 2, y + 11);
                }
            }
            int prevY = 0;
            for (int i = 0; i < spectrum.length; i++) {
                int x = 2 * i * rect.width / scopePointCount;
                // rect.width may be greater than or less than scopePointCount/2,
                // so x may be greater than or equal to prevX.
                int y = top + (int) (-Math.max(-SPECTRUM_RANGE, toDecibels(spectrum[i])) * pixelsPerDb);
                if (i == 0) {
                    prevY = y;
                }
                if (x != prevX) {
                    g.drawLine(prevX, prevY, x, y);
                }
                prevY = y;
                prevX = x;
            }
        }
    }

    /** @return the level of a line of the spectrum below its highest one */
    private double toDecibels(double magnitude) {
        return 20 * Math.log10(magnitude / spectrumPeak);
    }

    void drawSettingsWheel(Graphics graphics) {
        final int outR = 8;
        final int inR = 5;
        final int inR45 = 4;
        final int outR45 = 6;
        if (showSettingsWheel() && !drawingPicture) {
            graphics.save();
            if (cursorInSettingsWheel()) {
                graphics.setColor(ColorSettings.get().getSelectColor());
            } else {
                graphics.setColor(Color.dark_gray);
            }
            graphics.translate(rect.x + 18, rect.y + rect.height - 18);
            CircuitElm.drawThickCircle(graphics, 0, 0, inR);
            CircuitElm.drawThickLine(graphics, -outR, 0, -inR, 0);
            CircuitElm.drawThickLine(graphics, outR, 0, inR, 0);
            CircuitElm.drawThickLine(graphics, 0, -outR, 0, -inR);
            CircuitElm.drawThickLine(graphics, 0, outR, 0, inR);
            CircuitElm.drawThickLine(graphics, -outR45, -outR45, -inR45, -inR45);
            CircuitElm.drawThickLine(graphics, outR45, -outR45, inR45, -inR45);
            CircuitElm.drawThickLine(graphics, -outR45, outR45, -inR45, inR45);
            CircuitElm.drawThickLine(graphics, outR45, outR45, inR45, inR45);
            graphics.restore();
        }
    }

    void draw2d(Graphics graphics) {
        Context2d imageContext = this.graphics.getContext();
        if (imageContext == null) {
            return;
        }
        graphics.save();
        graphics.translate(rect.x, rect.y);
        graphics.clipRect(0, 0, rect.width, rect.height);

        // an offscreen draw does not fade the live plot image
        boolean offscreen = offscreen();
        if (!offscreen) {
            alphaCounter++;
        }

        if (alphaCounter > 2 && !offscreen) {
            // fade out plot
            alphaCounter = 0;
            imageContext.setGlobalAlpha(0.01);
            imageContext.setFillStyle(ColorSettings.get().getBackgroundColor().getHexValue());
            imageContext.fillRect(0, 0, rect.width, rect.height);
            imageContext.setGlobalAlpha(1.0);
        }

        graphics.drawImage(imageContext.getCanvas(), 0.0, 0.0);
        graphics.setColor(ColorSettings.get().getBackgroundColor());
        graphics.fillOval(draw_ox - 2, draw_oy - 2, 5, 5);
        // Axis
        graphics.setColor(ColorSettings.get().getPositiveColor());
        graphics.drawLine(0, rect.height / 2, rect.width - 1, rect.height / 2);
        if (!plotXY) {
            graphics.setColor(Color.yellow);
        }
        graphics.drawLine(rect.width / 2, 0, rect.width / 2, rect.height - 1);
        if (isManualScale()) {
            double gridPx = calc2dGridPx(rect.width, rect.height, manDivisions);
            graphics.setColor("#404040");
            for (int i = -manDivisions; i <= manDivisions; i++) {
                if (i != 0) {
                    graphics.drawLine((int) (gridPx * i) + rect.width / 2, 0, (int) (gridPx * i) + rect.width / 2, rect.height);
                }
                graphics.drawLine(0, (int) (gridPx * i) + rect.height / 2, rect.width, (int) (gridPx * i) + rect.height / 2);
            }
        }
        textY = 10;
        graphics.setColor(ColorSettings.get().getBackgroundColor());
        if (text != null) {
            drawInfoText(graphics, text);
        }
        if (showScale && plots.size() >= 2 && isManualScale()) {
            ScopePlot px = plots.get(0);
            String sx = px.getUnitText(px.manScale);
            ScopePlot py = plots.get(1);
            String sy = py.getUnitText(py.manScale);
            drawInfoText(graphics, "X=" + sx + "/div, Y=" + sy + "/div");
        }
        graphics.restore();
        drawSettingsWheel(graphics);
        CircuitEditor circuitEditor = circuitEditor();
        if (!drawingPicture && !cirSim.dialogIsShowing() && rect.contains(circuitEditor().mouseCursorX, circuitEditor().mouseCursorY) && plots.size() >= 2) {
            double gridPx = calc2dGridPx(rect.width, rect.height, manDivisions);
            String[] info = new String[2];
            ScopePlot px = plots.get(0);
            ScopePlot py = plots.get(1);
            double xValue;
            double yValue;
            if (isManualScale()) {
                xValue = px.manScale * ((double) (circuitEditor().mouseCursorX - rect.x - rect.width / 2) / gridPx - manDivisions * px.manVPosition / (double) (V_POSITION_STEPS));
                yValue = py.manScale * ((double) (-circuitEditor.mouseCursorY + rect.y + rect.height / 2) / gridPx - manDivisions * py.manVPosition / (double) (V_POSITION_STEPS));
            } else {
                xValue = ((double) (circuitEditor().mouseCursorX - rect.x) / (0.499 * (double) (rect.width)) - 1.0) * axes.getX();
                yValue = -((double) (circuitEditor().mouseCursorY - rect.y) / (0.499 * (double) (rect.height)) - 1.0) * axes.getY();
            }
            info[0] = px.getUnitText(xValue);
            info[1] = py.getUnitText(yValue);

            drawCursorInfo(graphics, info, 2, circuitEditor().mouseCursorX, true);

        }
    }


    boolean showSettingsWheel() {
        return rect.height > 100 && rect.width > 100;
    }

    boolean cursorInSettingsWheel() {
        CircuitEditor circuitEditor = circuitEditor();
        return showSettingsWheel() &&
                circuitEditor.mouseCursorX >= rect.x &&
                circuitEditor.mouseCursorX <= rect.x + 36 &&
                circuitEditor.mouseCursorY >= rect.y + rect.height - 36 &&
                circuitEditor.mouseCursorY <= rect.y + rect.height;
    }

    // does another scope have something selected?
    void checkForSelectionElsewhere() {
        // if mouse is here, then selection is already set by checkForSelection()
        if (cursorScope == this) {
            return;
        }

        if (cursorScope == null || visiblePlots.isEmpty()) {
            selectedPlot = -1;
            return;
        }

        // find a plot with same units as selected plot
        for (int i = 0; i != visiblePlots.size(); i++) {
            ScopePlot p = visiblePlots.get(i);
            if (p.units == cursorUnits) {
                selectedPlot = i;
                return;
            }
        }

        // default if we can't find anything with matching units
        selectedPlot = 0;
    }

    public void draw(Graphics graphics) {
        if (plots.isEmpty()) {
            return;
        }
        boolean offscreen = offscreen();

        // reset if timestep changed (the next live draw does it; an offscreen draw never resets)
        if (!offscreen && scopeTimeStep != simulator().maxTimeStep) {
            scopeTimeStep = simulator().maxTimeStep;
            resetGraph();
        }


        if (plot2d) {
            draw2d(graphics);
            return;
        }

        drawSettingsWheel(graphics);
        graphics.save();
        graphics.setColor(Color.red);
        graphics.translate(rect.x, rect.y);
        graphics.clipRect(0, 0, rect.width, rect.height);

        if (!offscreen) {
            // an offscreen draw shows the time base of the last live draw (no trigger capture)
            updateTimeBaseForDraw();
        }

        if (showFFT) {
            drawFFTVerticalGridLines(graphics);
            drawFFT(graphics);
        }

        for (int i = 0; i != UNITS_COUNT; i++) {
            reduceRange[i] = false;
            if (maxScale && !manualScale) {
                scale[i] = 1e-4;
            }
        }

        somethingSelected = false;  // is one of our plots selected?

        ScopeManager scopeManager = scopeManager();

        for (ScopePlot plot : visiblePlots) {
            calcPlotScale(plot);
            if (isUnderPointer(plot)) {
                somethingSelected = true;
            }
            reduceRange[plot.units] = true;
        }

        boolean sel = !drawingPicture && scopeManager.scopeMenuIsSelected(this);

        checkForSelectionElsewhere();
        if (selectedPlot >= 0) {
            somethingSelected = true;
        }

        drawGridLines = true;
        boolean allPlotsSameUnits = true;
        for (int i = 1; i < visiblePlots.size(); i++) {
            if (visiblePlots.get(i).units != visiblePlots.get(0).units) {
                allPlotsSameUnits = false; // Don't draw horizontal grid lines unless all plots are in same units
            }
        }

        if (allPlotsSameUnits && !visiblePlots.isEmpty()) {
            calcMaxAndMin(visiblePlots.firstElement().units);
        }

        // draw volt plots on top (last), then current plots underneath, then everything else
        for (int i = 0; i != visiblePlots.size(); i++) {
            if (visiblePlots.get(i).units > UNITS_A && i != selectedPlot) {
                drawPlot(graphics, visiblePlots.get(i), allPlotsSameUnits, false, sel);
            }
        }
        for (int i = 0; i != visiblePlots.size(); i++) {
            if (visiblePlots.get(i).units == UNITS_A && i != selectedPlot) {
                drawPlot(graphics, visiblePlots.get(i), allPlotsSameUnits, false, sel);
            }
        }
        for (int i = 0; i != visiblePlots.size(); i++) {
            if (visiblePlots.get(i).units == UNITS_V && i != selectedPlot) {
                drawPlot(graphics, visiblePlots.get(i), allPlotsSameUnits, false, sel);
            }
        }
        // draw selection on top.  only works if selection chosen from scope
        if (selectedPlot >= 0 && selectedPlot < visiblePlots.size()) {
            drawPlot(graphics, visiblePlots.get(selectedPlot), allPlotsSameUnits, true, sel);
        }

        drawInfoTexts(graphics);

        graphics.restore();

        drawCursor(graphics);

        if (offscreen) {
            return;
        }

        if (plots.get(0).ptr > 5 && !manualScale) {
            for (int i = 0; i != UNITS_COUNT; i++) {
                if (scale[i] > 1e-4 && reduceRange[i]) {
                    scale[i] /= 2;
                }
            }
        }

        if ((properties != null) && properties.isShowing()) {
            properties.refreshDraw();
        }

    }


    /** The pointer is on the element of the plot in the circuit. */
    private boolean isUnderPointer(ScopePlot plot) {
        return !drawingPicture && scopeManager().scopeSelected == -1 && plot.elm != null && plot.elm.isMouseElm();
    }

    /** [SP_SCP_02_10] The picture of the scope as it looks now, in the colours of the screen, with its corner at 0, 0. */
    private void drawPicture(Context2d context) {
        Graphics g = new Graphics(context);
        g.setColor(ColorSettings.get().isPrintable() ? Color.white : Color.black);
        g.fillRect(0, 0, rect.width, rect.height);
        g.setFont(renderer().getUnitsFont());
        g.setLineCap(Context2d.LineCap.ROUND);
        g.translate(-rect.x, -rect.y);
        Scope pointedAt = cursorScope;
        beginOffscreenDraw();
        drawingPicture = true;
        cursorScope = null; // no trace is selected
        try {
            draw(g);
        } finally {
            cursorScope = pointedAt;
            drawingPicture = false;
            endOffscreenDraw();
        }
    }

    /** @return the picture at twice its size, as Export As Image makes that of the circuit */
    Canvas getPicture() {
        Canvas canvas = Canvas.createIfSupported();
        canvas.setCoordinateSpaceWidth(2 * rect.width);
        canvas.setCoordinateSpaceHeight(2 * rect.height);
        canvas.getContext2d().scale(2, 2);
        drawPicture(canvas.getContext2d());
        return canvas;
    }

    /** @return the picture as SVG; canvas2svg must be loaded */
    String getPictureAsSvg() {
        Context2d context = CirSim.createSVGContext(rect.width, rect.height);
        drawPicture(context);
        return CirSim.getSerializedSVG(context);
    }

    /** [SP_SCP_02_10] The visible traces as a table; all of them when the scope shows none, only the spectrum. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    String getTracesAsCsv() {
        ScopeExport export = new ScopeExport();
        Vector<ScopePlot> traces = visiblePlots.isEmpty() ? plots : visiblePlots;
        for (ScopePlot plot : traces) {
            if (plot.elm != null) {
                // the label of the scope names its only trace
                String name = text != null && traces.size() == 1 ? text : plot.getText();
                export.add(name + " (" + getScaleUnitsText(plot.units) + ")", getDisplayedColumns(plot));
            }
        }
        return export.toCsv();
    }

    /** What the scope shows of a plot: the frame held by the trigger, or the ring. */
    private ScopePlot.Columns getDisplayedColumns(ScopePlot plot) {
        if (shouldUseTriggerFrameForDisplay()) {
            return triggerFrame.columns.get(plot);
        }
        return plot.getColumns(getPlotStartIndex(plot), rect.width);
    }

    // calculate maximum and minimum values for all plots of given units: the range of the grid
    void calcMaxAndMin(int units) {
        maxValue = -1e8;
        minValue = 1e8;
        for (ScopePlot plot : visiblePlots) {
            if (plot.units != units) {
                continue;
            }
            ScopePlot.Columns c = getDisplayedColumns(plot);
            for (int i = c.first; i < rect.width; i++) {
                maxValue = Math.max(maxValue, c.max[i]);
                minValue = Math.min(minValue, c.min[i]);
            }
        }
        if (maxValue < minValue) {
            maxValue = minValue = 0; // no samples yet
        }
    }

    // adjust scale of a plot
    void calcPlotScale(ScopePlot plot) {
        if (manualScale) {
            return;
        }
        boolean useFrame = shouldUseTriggerFrameForDisplay();
        int ipa = 0;
        double[] maxV;
        double[] minV;
        if (useFrame) {
            maxV = triggerFrame.columns.get(plot).max;
            minV = triggerFrame.columns.get(plot).min;
        } else {
            ipa = getPlotStartIndex(plot);
            maxV = plot.maxValues;
            minV = plot.minValues;
        }
        double max = 0;
        double gridMax = scale[plot.units];
        if (!(gridMax > 0)) {
            gridMax = 1e-4; // a damaged file: doubling zero would never end
        }
        for (int i = useFrame ? 0 : plot.firstFilled(ipa, rect.width); i < rect.width; i++) {
            if (useFrame) {
                if (maxV[i] > max) {
                    max = maxV[i];
                }
                if (minV[i] < -max) {
                    max = -minV[i];
                }
            } else {
                int ip = (i + ipa) & (scopePointCount - 1);
                if (maxV[ip] > max) {
                    max = maxV[ip];
                }
                if (minV[ip] < -max) {
                    max = -minV[ip];
                }
            }
        }
        // scale fixed at maximum?
        if (maxScale) {
            gridMax = Math.max(max, gridMax);
        } else {
            // adjust in powers of two
            while (max > gridMax) {
                gridMax *= 2;
            }
        }
        scale[plot.units] = gridMax;
    }

    /**
     * Calculates the time step for the scope grid X axis
     * @return grid step in seconds
     */
    public double calcGridStepX() {
        int multptr = 0;
        double gsx = 1e-15;

        double ts = simulator().maxTimeStep * speed;
        while (gsx < ts * 20) {
            gsx *= multa[(multptr++) % 3];
        }
        return gsx;
    }

    /**
     * Calculates the maximum value of the grid from the manual scale settings
     * @param manDivisions number of manual divisions
     * @param manScale manual scale value
     * @return max value
     */
    public static double getGridMaxFromManScale(int manDivisions, double manScale) {
        return ((double) (manDivisions) / 2 + 0.05) * manScale;
    }

    /** The nearest pixel; Math.round is slow in GWT. */
    private static int toPixels(double y) {
        return (int) Math.floor(y + .5);
    }

    void drawPlot(Graphics g, ScopePlot plot, boolean allPlotsSameUnits, boolean selected, boolean allSelected) {
        if (plot.elm == null) {
            return;
        }
        int multptr = 0;
        int x = 0;
        final int maxy = (rect.height - 1) / 2;

        String color = (somethingSelected) ? "#A0A0A0" : plot.color;
        if (allSelected || isUnderPointer(plot)) {
            color = ColorSettings.get().getSelectColor().getHexValue();
        } else if (selected) {
            color = plot.color;
        }
        boolean useFrame = shouldUseTriggerFrameForDisplay();
        int ipa = 0;
        double[] maxV;
        double[] minV;
        if (useFrame) {
            maxV = triggerFrame.columns.get(plot).max;
            minV = triggerFrame.columns.get(plot).min;
        } else {
            ipa = getPlotStartIndex(plot);
            maxV = plot.maxValues;
            minV = plot.minValues;
        }
        // nothing is drawn where there were no samples yet
        int first = useFrame ? triggerFrame.columns.get(plot).first : plot.firstFilled(ipa, rect.width);
        double gridMax;
        double gridMid;
        double positionOffset;


        // Calculate the max value (positive) to show and the value at the mid point of the grid
        if (!isManualScale()) {
            gridMax = scale[plot.units];
            gridMid = 0;
            positionOffset = 0;
            if (allPlotsSameUnits) {
                // if we don't have overlapping scopes of different units, we can move zero around.
                // Put it at the bottom if the scope is never negative.
                double mx = gridMax;
                double mn = 0;
                if (maxScale) {
                    // scale is maxed out, so fix boundaries of scope at maximum and minimum.
                    mx = maxValue;
                    mn = minValue;
                } else if (showNegative || minValue < (mx + mn) * .5 - (mx - mn) * .55) {
                    mn = -gridMax;
                    showNegative = true;
                }
                gridMid = (mx + mn) * .5;
                gridMax = (mx - mn) * .55;  // leave space at top and bottom
            }
        } else {
            gridMid = 0;
            gridMax = getGridMaxFromManScale(manDivisions, plot.manScale);
            positionOffset = gridMax * 2.0 * (double) (plot.manVPosition) / (double) (V_POSITION_STEPS);
        }
        plot.plotOffset = -gridMid + positionOffset;

        plot.gridMult = maxy / gridMax;

        int minRangeLo = -10 - (int) (gridMid * plot.gridMult);
        int minRangeHi = 10 - (int) (gridMid * plot.gridMult);

        if (!isManualScale()) {
            gridStepY = 1e-8;
            while (gridStepY < 20 * gridMax / maxy) {
                gridStepY *= multa[(multptr++) % 3];
            }
        } else {
            gridStepY = plot.manScale;
        }

        String minorDiv = "#404040";
        String majorDiv = "#A0A0A0";
        if (ColorSettings.get().isPrintable()) {
            minorDiv = "#D0D0D0";
            majorDiv = "#808080";
        }
        if (allSelected) {
            majorDiv = ColorSettings.get().getSelectColor().getHexValue();
        }

        // Vertical (T) gridlines
        double ts = simulator().maxTimeStep * speed;
        gridStepX = calcGridStepX();

        boolean highlightCenter = !isManualScale();

        if (drawGridLines) {
            // horizontal gridlines

            // don't show hgridlines if lines are too close together (except for center line)
            boolean showHGridLines = (gridStepY != 0) && (isManualScale() || allPlotsSameUnits); // Will only show center line if we have mixed units
            for (int ll = -100; ll <= 100; ll++) {
                if (ll != 0 && !showHGridLines) {
                    continue;
                }
                int yl = maxy - toPixels((ll * gridStepY - gridMid) * plot.gridMult);
                if (yl < 0 || yl >= rect.height - 1) {
                    continue;
                }
                String col = ll == 0 && highlightCenter ? majorDiv : minorDiv;
                g.setColor(col);
                g.drawLine(0, yl, rect.width - 1, yl);
            }

            // vertical gridlines
            double rightEdgeTime = getTimeBaseRightEdgeTime();
            double tstart = rightEdgeTime - simulator().maxTimeStep * speed * rect.width;
            double tx = rightEdgeTime - (rightEdgeTime % gridStepX);

            for (int ll = 0; ; ll++) {
                double tl = tx - gridStepX * ll;
                int gx = (int) ((tl - tstart) / ts);
                if (gx < 0) {
                    break;
                }
                if (gx >= rect.width) {
                    continue;
                }
                if (tl < 0) {
                    continue;
                }
                String col = minorDiv;
                // first = 0;
                if (((tl + gridStepX / 4) % (gridStepX * 10)) < gridStepX) {
                    col = majorDiv;
                }
                g.setColor(col);
                g.drawLine(gx, 0, gx, rect.height - 1);
            }

            // Trigger marker (time-domain only)
            if (hasTriggerTimeBase()) {
                int trigX = getTriggerPixelX();
                g.save();
                g.setAlpha(0.6);
                g.setColor(majorDiv);
                g.drawLine(trigX, 0, trigX, rect.height - 1);
                g.restore();
            }
        }

        // only need gridlines drawn once
        drawGridLines = false;

        // History overlay (draw behind live trace)
        if (historyEnabled && isHistoryAvailable() && plot == getHistorySourcePlot() && !historyFrames.isEmpty()) {
            int frameCount = historyFrames.size();
            for (int fi = 0; fi < frameCount; fi++) {
                HistoryFrame f = historyFrames.get(fi);
                if (f == null || f.width != rect.width) {
                    continue;
                }
                double alpha = 0.08 + 0.32 * ((double) (fi + 1) / (double) (frameCount + 1));
                g.save();
                g.setAlpha(alpha);
                g.setColor(f.color);
                for (int i = 0; i != rect.width; i++) {
                    int minvy = toPixels(plot.gridMult * (f.minValues[i] + plot.plotOffset));
                    int maxvy = toPixels(plot.gridMult * (f.maxValues[i] + plot.plotOffset));
                    if (minvy <= maxy && minvy != maxvy) {
                        g.drawLine(x + i, maxy - minvy, x + i, maxy - maxvy);
                    }
                }
                g.restore();
            }
            g.setAlpha(1.0);
        }

        g.setColor(color);

        if (isManualScale()) {
            // draw zero point
            int y0 = maxy - toPixels(plot.gridMult * plot.plotOffset);
            g.drawLine(0, y0, 8, y0);
            g.drawString("0", 0, y0 - 2);
        }

        int ox = -1, oy = -1;
        for (int i = first; i < rect.width; i++) {
            double vmin;
            double vmax;
            if (useFrame) {
                vmin = minV[i];
                vmax = maxV[i];
            } else {
                int ip = (i + ipa) & (scopePointCount - 1);
                vmin = minV[ip];
                vmax = maxV[ip];
            }
            int minvy = toPixels(plot.gridMult * (vmin + plot.plotOffset));
            int maxvy = toPixels(plot.gridMult * (vmax + plot.plotOffset));
            if (minvy <= maxy) {
                if (minvy < minRangeLo || maxvy > minRangeHi) {
                    // we got a value outside min range, so we don't need to rescale later
                    reduceRange[plot.units] = false;
                    minRangeLo = -1000;
                    minRangeHi = 1000; // avoid triggering this test again
                }
                if (ox != -1) {
                    if (minvy == oy && maxvy == oy) {
                        continue;
                    }
                    g.drawLine(ox, maxy - oy, x + i, maxy - oy);
                    ox = oy = -1;
                }
                if (minvy == maxvy) {
                    ox = x + i;
                    oy = minvy;
                    continue;
                }
                g.drawLine(x + i, maxy - minvy, x + i, maxy - maxvy);
            }
        } // for (i=0...)
        if (ox != -1) {
            g.drawLine(ox, maxy - oy, x + rect.width - 1, maxy - oy); // Horizontal
        }

    }

    static void clearCursorInfo() {
        cursorScope = null;
        cursorTime = -1;
    }

    public void selectScope(int mouseX, int mouseY) {
        if (measuredScope == null) {
            if (!rect.contains(mouseX, mouseY)) {
                return;
            }
        } else if (measuredScope != this) {
            return;
        } else {
            // the drag may leave the scope: it measures to its edge, on the same trace. Outside the canvas
            // the place of the mouse is not known (-1): the last column stays
            mouseX = mouseX < 0 ? cursorColumn : mouseX;
            mouseX = Math.max(rect.x, Math.min(rect.x + rect.width - 1, mouseX));
        }
        if (plot2d || visiblePlots.isEmpty()) {
            cursorTime = -1;
        } else {
            cursorTime = getTimeAt(mouseX);
            cursorColumn = mouseX;
        }
        if (measuredScope == this) {
            selectedPlot = visiblePlots.indexOf(measuredPlot);
            cursorUnits = measuredPlot.units;
        } else {
            checkForSelection(mouseX, mouseY);
        }
        cursorScope = this;
    }

    /** @return the simulated time at a pixel column of the screen */
    private double getTimeAt(int screenX) {
        return getTimeBaseRightEdgeTime() - simulator().maxTimeStep * speed * (rect.x + rect.width - screenX);
    }

    private int getPixelAt(double time) {
        return (int) Math.round(rect.x + rect.width - (getTimeBaseRightEdgeTime() - time) / (simulator().maxTimeStep * speed));
    }

    /** [SP_SCP_02_11] A press in the scope: a drag from here measures. An X/Y picture and a spectrum have no time axis. */
    void startMeasuring(int mouseX, int mouseY) {
        if (plot2d || showFFT || visiblePlots.isEmpty() || !rect.contains(mouseX, mouseY)) {
            return;
        }
        checkForSelection(mouseX, mouseY);
        measuredPlot = getReadingsPlot();
        measureFromTrigger = hasTriggerTimeBase();
        measureStart = getTimeAt(mouseX) - (measureFromTrigger ? getTimeBaseTriggerTime() : 0);
        measuredScope = this;
        cursorColumn = mouseX;
    }

    static void stopMeasuring() {
        measuredScope = null;
        measuredPlot = null;
    }

    static boolean isMeasuring() {
        return measuredScope != null;
    }

    // find selected plot
    void checkForSelection(int mouseX, int mouseY) {
        if (cirSim.dialogIsShowing()) {
            return;
        }
        if (!rect.contains(mouseX, mouseY)) {
            selectedPlot = -1;
            return;
        }
        if (plots.isEmpty()) {
            selectedPlot = -1;
            return;
        }
        int column = mouseX - rect.x;
        int maxy = (rect.height - 1) / 2;
        int y = maxy;
        int bestdist = 10000;
        int best = -1;
        for (int i = 0; i != visiblePlots.size(); i++) {
            ScopePlot plot = visiblePlots.get(i);
            ScopePlot.Columns c = getDisplayedColumns(plot);
            if (column >= c.max.length) {
                continue;
            }
            int maxvy = toPixels(plot.gridMult * (c.max[column] + plot.plotOffset));
            int dist = Math.abs(mouseY - (rect.y + y - maxvy));
            if (dist < bestdist) {
                bestdist = dist;
                best = i;
            }
        }
        selectedPlot = best;
        if (selectedPlot >= 0) {
            cursorUnits = visiblePlots.get(selectedPlot).units;
        }
    }

    void drawCursor(Graphics g) {
        if (cirSim.dialogIsShowing()) {
            return;
        }
        if (cursorScope == null) {
            return;
        }
        String[] info = new String[6];
        int cursorX = -1;
        int ct = 0;
        if (cursorTime >= 0) {
            if (cursorScope == this) {
                cursorTime = getTimeAt(cursorColumn); // the trigger may have found another frame since
            }
            cursorX = getPixelAt(cursorTime);
            ScopePlot plot = visiblePlots.isEmpty() ? null : getReadingsPlot();
            double value = plot == null ? Double.NaN : drawValueDot(g, plot, cursorX);
            if (plot != null && measuredScope == this && measureFromTrigger == hasTriggerTimeBase()) {
                double start = measureStart + (measureFromTrigger ? getTimeBaseTriggerTime() : 0);
                double dt = cursorTime - start;
                int startX = getPixelAt(start);
                double startValue = Double.NaN;
                if (startX >= rect.x && startX < rect.x + rect.width && startX != cursorX) {
                    g.setColor(ColorSettings.get().getSelectColor());
                    g.drawLine(startX, rect.y, startX, rect.y + rect.height);
                    startValue = drawValueDot(g, plot, startX);
                }
                if (startX != cursorX) {
                    info[ct++] = "\u0394t=" + CircuitElm.getTimeText(Math.abs(dt)) + " (" + CircuitElm.getUnitText(1 / Math.abs(dt), "Hz") + ")";
                }
                if (!Double.isNaN(value) && !Double.isNaN(startValue)) {
                    // from the earlier point to the later one, whichever way the drag went
                    info[ct++] = "\u0394=" + plot.getUnitText(dt < 0 ? startValue - value : value - startValue);
                }
            }
            if (!Double.isNaN(value)) {
                info[ct++] = plot.getUnitText(value);
            }
        }

        // show FFT even if there's no plots (in which case cursorTime/cursorX will be invalid)
        if (showFFT && cursorScope == this) {
            double maxFrequency = 1 / (simulator().maxTimeStep * speed * 2);
            if (cursorX < 0) {
                cursorX = circuitEditor().mouseCursorX;
            }
            info[ct++] = CircuitElm.getUnitText(maxFrequency * (circuitEditor().mouseCursorX - rect.x) / rect.width, "Hz");
            int line = (circuitEditor().mouseCursorX - rect.x) * scopePointCount / (2 * rect.width);
            if (spectrum != null && line >= 0 && line < spectrum.length) {
                double db = toDecibels(spectrum[line]);
                info[ct++] = db < -SPECTRUM_RANGE ? "< -" + SPECTRUM_RANGE + " dB" : Math.round(db * 10) / 10. + " dB";
            }
        } else if (cursorX < rect.x) {
            return;
        }

        if (!visiblePlots.isEmpty()) {
            if (hasTriggerTimeBase() && cursorScope == this) {
                double dt = cursorTime - getTimeBaseTriggerTime();
                info[ct++] = "dt=" + CircuitElm.getTimeText(dt);
            } else {
                info[ct++] = CircuitElm.getTimeText(cursorTime);
            }
        }

        if (cursorScope != this) {
            // don't show cursor info if not enough room, or stacked with selected one
            // (position == -1 for embedded scopes)
            if (rect.height < 40 || (position >= 0 && cursorScope.position == position)) {
                drawCursorInfo(g, null, 0, cursorX, false);
                return;
            }
        }
        drawCursorInfo(g, info, ct, cursorX, false);
    }

    /** Marks the value a trace has at a pixel column. @return the value, or NaN where the trace is empty or not shown */
    private double drawValueDot(Graphics g, ScopePlot plot, int screenX) {
        int column = screenX - rect.x;
        ScopePlot.Columns c = getDisplayedColumns(plot);
        if (column < c.first || column < 0 || column >= c.max.length) {
            return Double.NaN;
        }
        double value = c.max[column];
        int dotY = rect.y + (rect.height - 1) / 2 - toPixels(plot.gridMult * (value + plot.plotOffset));
        if (dotY >= rect.y && dotY < rect.y + rect.height) { // a manual scale may not show the value
            g.setColor(plot.color);
            g.fillOval(screenX - 2, dotY - 2, 5, 5);
        }
        return value;
    }

    void drawCursorInfo(Graphics graphics, String[] info, int ct, int x, Boolean drawY) {
        int szw = 0, szh = 15 * ct;
        for (int i = 0; i != ct; i++) {
            int w = (int) graphics.measureWidth(info[i]);
            if (w > szw) {
                szw = w;
            }
        }

        // Draw cursor lines using a visible highlight color (not background),
        // so they are visible on both dark and light themes.
        graphics.setColor(ColorSettings.get().getSelectColor());
        graphics.drawLine(x, rect.y, x, rect.y + rect.height);
        if (drawY) {
            graphics.drawLine(rect.x, circuitEditor().mouseCursorY, rect.x + rect.width, circuitEditor().mouseCursorY);
        }
        graphics.setColor(ColorSettings.get().getBackgroundColor());
        int bx = Math.max(szw / 2, Math.min(renderer().canvasWidth - szw / 2, x));
        graphics.fillRect(bx - szw / 2, rect.y - szh, szw, szh);
        graphics.setColor(ColorSettings.get().getForegroundColor());
        for (int i = 0; i != ct; i++) {
            int w = (int) graphics.measureWidth(info[i]);
            graphics.drawString(info[i], bx - w / 2, rect.y - 2 - (ct - 1 - i) * 15);
        }

    }

    public boolean canShowRMS() {
        if (visiblePlots.isEmpty()) {
            return false;
        }
        ScopePlot plot = visiblePlots.firstElement();
        return (plot.units == Scope.UNITS_V || plot.units == Scope.UNITS_A);
    }

    void drawScale(ScopePlot plot, Graphics g) {
        if (!isManualScale()) {
            if (gridStepY != 0) {
                // traces of different units have no common grid
                boolean sameUnits = true;
                for (ScopePlot p : visiblePlots) {
                    sameUnits &= p.units == plot.units;
                }
                String vScaleText = sameUnits ? " V=" + plot.getUnitText(gridStepY) + "/div" : "";
                String h = "H=" + CircuitElm.getUnitText(gridStepX, "s") + "/div";
                if (hasTriggerTimeBase()) {
                    double dt = simulator().maxTimeStep * speed;
                    int pre = getTriggerPixelX();
                    double preT = pre * dt;
                    double postT = (rect.width - pre) * dt;
                    h += "  T=0:[-" + CircuitElm.getUnitText(preT, "s") + ",+" + CircuitElm.getUnitText(postT, "s") + "]";
                }
                drawInfoText(g, h + vScaleText);
            }
        } else {
            if (rect.y + rect.height <= textY + 5) {
                return;
            }
            double x = 0;
            String hs = "H=" + CircuitElm.getUnitText(gridStepX, "s") + "/div";
            g.drawString(hs, 0, textY);
            x += g.measureWidth(hs);
            final double bulletWidth = 17;
            for (int i = 0; i < visiblePlots.size(); i++) {
                ScopePlot p = visiblePlots.get(i);
                if (p != null) {
                    String s = p.getUnitText(p.manScale);
                    String vScaleText = "=" + s + "/div";
                    double vScaleWidth = g.measureWidth(vScaleText);
                    if (x + bulletWidth + vScaleWidth > rect.width) {
                        x = 0;
                        textY += 15;
                        if (rect.y + rect.height <= textY + 5) {
                            return;
                        }
                    }
                    g.setColor(p.color);
                    g.fillOval((int) x + 7, textY - 9, 8, 8);
                    x += bulletWidth;
                    g.setColor(ColorSettings.get().getBackgroundColor());
                    g.drawString(vScaleText, (int) x, textY);
                    x += vScaleWidth;
                }
            }
            textY += 15;
        }


    }

    /** The plot the readings are of: the selected one, else the first. */
    private ScopePlot getReadingsPlot() {
        return visiblePlots.get(selectedPlot >= 0 && selectedPlot < visiblePlots.size() ? selectedPlot : 0);
    }

    /** Draws a reading of {@code plot}, with a square in its colour when the scope has other plots too. */
    private void drawReading(Graphics g, ScopePlot plot, String text, int y) {
        int x = 0;
        if (visiblePlots.size() > 1) {
            g.setColor(plot.color);
            g.fillRect(0, y - 9, 9, 9);
            g.setColor(ColorSettings.get().getForegroundColor());
            x = 13;
        }
        g.drawString(text, x, y);
    }

    private void drawReading(Graphics g, ScopePlot plot, String text) {
        if (rect.y + rect.height <= textY + 5) {
            return;
        }
        drawReading(g, plot, text, textY);
        textY += 15;
    }

    void drawElmInfo(Graphics g) {
        String[] info = new String[1];
        ScopePlot plot = getMainPlot();
        if (plot.getPath() != null) {
            info[0] = plot.getText();
        } else {
            plot.elm.getInfo(info);
        }
        for (String s : info) {
            drawInfoText(g, s);
        }
    }

    int textY;

    void drawInfoText(Graphics g, String text) {
        if (rect.y + rect.height <= textY + 5) {
            return;
        }
        g.drawString(text, 0, textY);
        textY += 15;
    }

    void drawInfoTexts(Graphics g) {
        g.setColor(ColorSettings.get().getForegroundColor());
        textY = 10;

        if (visiblePlots.isEmpty()) {
            if (showElmInfo) {
                drawElmInfo(g);
            }
            return;
        }
        if (showScale) {
            drawScale(visiblePlots.firstElement(), g);
        }
        if (showRMS && !canShowRMS()) {
            // needed for backward compatibility
            showRMS = false;
            showAverage = true;
        }
        ScopePlot plot = getReadingsPlot();
        ScopeReadings readings = new ScopeReadings(getDisplayedColumns(plot), simulator().maxTimeStep * speed);
        if (showMax && readings.hasData) {
            drawReading(g, plot, "Max=" + plot.getUnitText(readings.max));
        }
        if (showMin && readings.hasData) {
            drawReading(g, plot, "Min=" + plot.getUnitText(readings.min), rect.height - 5);
        }
        if (showP2P && readings.hasData) {
            drawReading(g, plot, "P-P=" + plot.getUnitText(readings.max - readings.min));
        }
        if (readings.hasPeriods) {
            if (showRMS && (plot.units == UNITS_V || plot.units == UNITS_A)) {
                drawReading(g, plot, plot.getUnitText(readings.rms) + "rms");
            }
            if (showAverage) {
                drawReading(g, plot, plot.getUnitText(readings.average) + Locale.LS(" average"));
            }
            if (showDutyCycle) {
                drawReading(g, plot, Locale.LS("Duty cycle ") + Math.round(100 * readings.dutyCycle) + "%");
            }
        }
        if (showPhase) {
            double phase = getPhase();
            if (!Double.isNaN(phase)) {
                drawInfoText(g, Locale.LS("Phase angle: ") + CircuitElm.showFormat(phase) + "\u00b0");
            }
        }
        String t = getScopeLabelOrText(true);
        if (t != null && t != "") {
            drawInfoText(g, t);
        }
        if (showFreq) {
            if (readings.frequency != 0) {
                drawReading(g, plot, CircuitElm.getUnitText(readings.frequency, "Hz"));
            }
        }
        if (showElmInfo) {
            drawElmInfo(g);
        }
    }

    /**
     * [SP_SCP_02_04] The phase between the two visible traces, in degrees: a voltage against a current, or of two
     * traces with one unit the second against the first. NaN when there is none.
     */
    private double getPhase() {
        if (visiblePlots.size() != 2) {
            return Double.NaN;
        }
        ScopePlot of = visiblePlots.get(1), against = visiblePlots.get(0);
        if (of.units == UNITS_A && against.units == UNITS_V) {
            of = against;
            against = visiblePlots.get(1);
        } else if (of.units != against.units && !(of.units == UNITS_V && against.units == UNITS_A)) {
            return Double.NaN;
        }
        double columnTime = simulator().maxTimeStep * speed;
        double phase = ScopeReadings.phase(new ScopeReadings(getDisplayedColumns(of), columnTime),
                new ScopeReadings(getDisplayedColumns(against), columnTime));
        phase = Double.isNaN(phase) ? phase : Math.round(phase * 10) / 10.;
        return phase == -180 ? 180 : phase;
    }

    String getScopeText() {
        // stacked scopes?  don't show text
        if (stackCount != 1) {
            return null;
        }

        // multiple elms?  don't show text (unless one is selected)
        if (selectedPlot < 0 && getSingleElm() == null) {
            return null;
        }

        // no visible plots?
        if (visiblePlots.isEmpty()) {
            return null;
        }

        ScopePlot plot = visiblePlots.firstElement();
        if (selectedPlot >= 0 && visiblePlots.size() > selectedPlot) {
            plot = visiblePlots.get(selectedPlot);
        }
        if (plot.elm == null) {
            return "";
        } else {
            return plot.getText();
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    String getScopeLabelOrText() {
        return getScopeLabelOrText(false);
    }

    String getScopeLabelOrText(boolean forInfo) {
        String t = text;
        if (t == null) {
            // if we're drawing the info and showElmInfo is true, return null so we don't print redundant info.
            // But don't do that if we're getting the scope label to generate "Add to Existing Scope" menu.
            if (forInfo && showElmInfo) {
                return null;
            }
            t = getScopeText();
            if (t == null) {
                return "";
            }
            return t;
        } else {
            return t;
        }
    }

    public void setSpeed(int sp) {
        if (sp < 1) {
            sp = 1;
        }
        if (sp > 1024) {
            sp = 1024;
        }
        speed = sp;
        resetGraph();
    }

    /**
     * Get scale value for the given units type.
     * @param units UNITS_V, UNITS_A, UNITS_OHMS, or UNITS_W
     * @return current scale value
     */
    public double getScale(int units) {
        if (units >= 0 && units < scale.length) {
            return scale[units];
        }
        return 1.0;
    }

    /**
     * Set scale value for the given units type.
     * @param units UNITS_V, UNITS_A, UNITS_OHMS, or UNITS_W
     * @param value new scale value
     */
    public void setScale(int units, double value) {
        if (units >= 0 && units < scale.length && value > 0) {
            scale[units] = value;
            // the X/Y scales of files without their own
            if (units == UNITS_V) {
                axes.set(value, axes.getY());
            } else if (units == UNITS_A) {
                axes.set(axes.getX(), value);
            }
        }
    }

    /** The automatic scale of X or Y of an X/Y scope. */
    public double getAxisScale(boolean y) {
        return y ? axes.getY() : axes.getX();
    }

    public void setAxisScales(double x, double y) {
        axes.set(x, y);
    }

    /** The scope becomes an X/Y one: it starts with the scales its traces had. */
    private void startAxes() {
        if (plots.size() >= 2) {
            axes.set(scale[plots.get(0).units], scale[plots.get(1).units]);
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void properties() {
        properties = cirSim.dialogManager.showScopePropertiesDialog(this);
    }

    void speedUp() {
        if (speed > 1) {
            speed /= 2;
            resetGraph();
        }
    }

    void slowDown() {
        if (speed < 1024) {
            speed *= 2;
        }
        resetGraph();
    }

    public void setPlotPosition(int plot, int v) {
        visiblePlots.get(plot).manVPosition = v;
    }

    // get scope element, returning null if there's more than one
    public CircuitElm getSingleElm() {
        CircuitElm elm = plots.get(0).elm;
        for (int i = 1; i < plots.size(); i++) {
            if (plots.get(i).elm != elm) {
                return null;
            }
        }
        return elm;
    }

    boolean canMenu() {
        return !plots.isEmpty() && (plots.get(0).elm != null);
    }

    public boolean canShowResistance() {
        CircuitElm elm = getSingleElm();
        return elm != null && elm.canShowValueInScope(VAL_R);
    }

    public boolean isShowingVceAndIc() {
        return plot2d && plots.size() == 2 && plots.get(0).value == VAL_VCE && plots.get(1).value == VAL_IC;
    }

    int getFlags() {
        int flags = (showI ? 1 : 0) | (showV ? 2 : 0) |
                (showMax ? 0 : 4) |   // showMax used to be always on
                (showFreq ? 8 : 0) |
                // In this version we always dump manual settings using the PERPLOT format
                (isManualScale() ? (FLAG_MAN_SCALE | FLAG_PERPLOT_MAN_SCALE) : 0) |
                (plot2d ? 64 : 0) |
                (plotXY ? 128 : 0) | (showMin ? 256 : 0) | (showScale ? 512 : 0) |
                (showFFT ? 1024 : 0) | (maxScale ? 8192 : 0) | (showRMS ? 16384 : 0) |
                (showDutyCycle ? 32768 : 0) | (logSpectrum ? 65536 : 0) |
                (showAverage ? (1 << 17) : 0) | (showElmInfo ? (1 << 20) : 0) |
                (showP2P ? FLAG_SHOW_P2P : 0) | (showPhase ? FLAG_SHOW_PHASE : 0);

        if (shouldDumpTriggerSettings()) {
            flags |= FLAG_TRIGGER;
        }
        if (shouldDumpHistorySettings()) {
            flags |= FLAG_HISTORY;
        }
        flags |= FLAG_PLOTS; // 4096
        int allPlotFlags = 0;
        for (ScopePlot p : plots) {
            allPlotFlags |= p.getPlotFlags();

        }
        // If none of our plots has a flag set we will use the old format with no plot flags, or
        // else we will set FLAG_PLOTFLAGS and include flags in all plots
        flags |= (allPlotFlags != 0) ? FLAG_PERPLOTFLAGS : 0; // (1<<18)

        if (isManualScale()) {
            flags |= FLAG_DIVISIONS;
        }
        return flags;
    }

    private boolean shouldDumpTriggerSettings() {
        return triggerEnabled ||
                triggerMode != TRIG_MODE_AUTO ||
                triggerSlope != TRIG_SLOPE_RISING ||
                triggerLevel != 0.0 ||
                triggerHoldoff != 0.0 ||
                triggerPosition != 0.25 ||
                triggerSource != 0;
    }

    /** Follows -1 in a line that names parts of subcircuits: programs that do not know them leave the scope out. */
    private static final String PARTS_MARK = "p";

    private boolean shouldDumpHistorySettings() {
        return historyEnabled ||
                historyDepth != 8 ||
                historyCaptureMode != HISTORY_CAPTURE_ON_TRIGGER ||
                historySource != 0;
    }


    /**
     * Whether {@link #dump()} produces a line: the first plot targets an element of the circuit that
     * is itself saved. Uses the plain index (no locateElmForDump) so a ScopeElm asking this never recurses.
     */
    public boolean hasDumpTarget() {
        if (plots.isEmpty()) {
            return false;
        }
        ScopePlot plot = plots.get(0);
        return plot.elm != null && plot.getCircuitElm().hasDumpLine() && plot.findElm();
    }

    public String dump() {
        // A scope element placed without a target has no plots yet; nothing to save
        if (!hasDumpTarget()) {
            return null;
        }
        ScopePlot vPlot = plots.get(0);

        CircuitSimulator simulator = simulator();
        int flags = getFlags();
        // extra plots on an element without a dump line cannot be bound on reload: leave them out
        Vector<ScopePlot> dumpPlots = new Vector<ScopePlot>();
        Vector<String> dumpIndices = new Vector<String>();
        boolean hasParts = false;
        for (ScopePlot plot : plots) {
            int pe = plot.findElm() ? simulator.locateElmForDump(plot.getCircuitElm()) : -1;
            if (pe >= 0) {
                dumpPlots.add(plot);
                dumpIndices.add(plot.getPath() == null ? "" + pe : plot.getPath().toText(pe));
                hasParts |= plot.getPath() != null;
            }
        }
        String x = CircuitElm.dumpValues(hasParts ? "o -1 " + PARTS_MARK : "o", dumpIndices.get(0),
                vPlot.scopePlotSpeed, vPlot.value,
                exportAsDecOrHex(flags, FLAG_PERPLOTFLAGS),
                plot2d ? axes.getX() : scale[UNITS_V], plot2d ? axes.getY() : scale[UNITS_A], position,
                dumpPlots.size());
        if ((flags & FLAG_DIVISIONS) != 0) {
            x += " " + CircuitElm.dumpValue(manDivisions);
        }
        for (int i = 0; i < dumpPlots.size(); i++) {
            ScopePlot p = dumpPlots.get(i);
            if ((flags & FLAG_PERPLOTFLAGS) != 0) {
                x += " " + Integer.toHexString(p.getPlotFlags()); // NB always export in Hex (no prefix)
            }
            if (i > 0) {
                x += " " + dumpIndices.get(i) + " " + CircuitElm.dumpValue(p.value);
            }
            // dump scale if units are not V or A
            if (p.units > UNITS_A) {
                x += " " + CircuitElm.dumpValue(scale[p.units]);
            }
            if (isManualScale()) {// In this version we always dump manual settings using the PERPLOT format
                x += " " + CircuitElm.dumpValue(p.manScale) + " " + CircuitElm.dumpValue(p.manVPosition);
            }
        }

        if ((flags & FLAG_TRIGGER) != 0) {
            x += " " + (triggerEnabled ? 1 : 0);
            x += " " + triggerMode;
            x += " " + triggerSlope;
            x += " " + CircuitElm.dumpValue(triggerLevel);
            x += " " + CircuitElm.dumpValue(triggerHoldoff);
            x += " " + CircuitElm.dumpValue(triggerPosition);
            x += " " + triggerSource;
        }
        if ((flags & FLAG_HISTORY) != 0) {
            x += " " + (historyEnabled ? 1 : 0);
            x += " " + historyDepth;
            x += " " + historyCaptureMode;
            x += " " + historySource;
        }

        if (text != null) {
            x += " " + CustomLogicModel.escape(text);
        }
        return x;
    }

    /** [SP_SCP_02_12] A line names a part or a pin that is not there: the rest of it cannot be read. */
    private static class MissingPartException extends IllegalArgumentException {
        MissingPartException(String name) {
            super("no part or pin " + name);
        }
    }

    /** [SP_SCP_02_12] The element of a text line: its number, or the place of a part ({@code 5.3.1}). */
    private CircuitElm findElm(String name) {
        if (name.indexOf('.') < 0) {
            return simulator().getElm(CircuitElm.parseInt(name));
        }
        List<Integer> numbers = PartPath.parse(name);
        CircuitElm element = simulator().getElm(numbers.get(0));
        CircuitElm part = PartPath.find(element, numbers.subList(1, numbers.size()));
        if (part == null) {
            throw new MissingPartException(name);
        }
        return part;
    }

    private static void requirePin(CircuitElm elm, int value) {
        if (!ScopePlot.hasValue(elm, value)) {
            throw new MissingPartException("" + value);
        }
    }

    public void undump(StringTokenizer st) {
        initialize(false);
        String name = st.nextToken();
        if (name.equals("-1")) {
            if (!st.hasMoreTokens() || !st.nextToken().equals(PARTS_MARK)) {
                return;
            }
            name = st.nextToken();
        }
        CircuitElm ce = findElm(name);
        setElm(ce, false);
        speed = CircuitElm.parseInt(st.nextToken());
        int value = CircuitElm.parseInt(st.nextToken());

        // fix old value for VAL_POWER which doesn't work for transistors (because it's the same as VAL_IB)
        if (!(ce instanceof TransistorElm) && value == VAL_POWER_OLD) {
            value = VAL_POWER;
        }

        requirePin(ce, value);

        int flags = importDecOrHex(st.nextToken());
        scale[UNITS_V] = CircuitElm.parseDouble(st.nextToken());
        scale[UNITS_A] = CircuitElm.parseDouble(st.nextToken());
        if (scale[UNITS_V] == 0) {
            scale[UNITS_V] = .5;
        }
        if (scale[UNITS_A] == 0) {
            scale[UNITS_A] = 1;
        }
        axes.set(scale[UNITS_V], scale[UNITS_A]);
        scale[UNITS_OHMS] = scale[UNITS_W] = scale[UNITS_V];
        text = null;
        boolean plot2dFlag = (flags & 64) != 0;
        boolean hasPlotFlags = (flags & FLAG_PERPLOTFLAGS) != 0;
        if ((flags & FLAG_PLOTS) != 0) {
            // new-style dump
            try {
                position = CircuitElm.parseInt(st.nextToken());
                int sz = CircuitElm.parseInt(st.nextToken());
                manDivisions = 8;
                if ((flags & FLAG_DIVISIONS) != 0) {
                    manDivisions = lastManDivisions = CircuitElm.parseInt(st.nextToken());
                }
                int i;
                int u = ce.getScopeUnits(value);
                if (u > UNITS_A && !hasPlotFlags) {
                    scale[u] = CircuitElm.parseDouble(st.nextToken());
                }
                setValue(value);
                // setValue(0) creates an extra plot for current, so remove that
                while (plots.size() > 1) {
                    plots.removeElementAt(1);
                }

                int plotFlags = 0;
                for (i = 0; i != sz; i++) {
                    if (hasPlotFlags) {
                        plotFlags = CircuitElm.parseInt(st.nextToken(), 16); // Import in hex (no prefix)
                        if (i == 0 && u > UNITS_A) {
                            // dump() writes the flags of the first plot before its scale
                            scale[u] = CircuitElm.parseDouble(st.nextToken());
                        }
                    }
                    if (i != 0) {
                        CircuitElm elm = findElm(st.nextToken());
                        int val = CircuitElm.parseInt(st.nextToken());
                        requirePin(elm, val);
                        u = elm.getScopeUnits(val);
                        if (u > UNITS_A) {
                            scale[u] = CircuitElm.parseDouble(st.nextToken());
                        }
                        plots.add(new ScopePlot(cirSim, circuitDocument, elm, u, val, getManScaleFromMaxScale(u, false)));
                    }
                    ScopePlot p = plots.get(i);
                    p.acCoupled = (plotFlags & ScopePlot.FLAG_AC) != 0;
                    if ((flags & FLAG_PERPLOT_MAN_SCALE) != 0) {
                        p.manScaleSet = true;
                        p.manScale = CircuitElm.parseDouble(st.nextToken());
                        p.manVPosition = CircuitElm.parseInt(st.nextToken());
                    }
                }

                // Optional extensions (must come before optional custom label text)
                try {
                    if ((flags & FLAG_TRIGGER) != 0 && st.hasMoreTokens()) {
                        triggerEnabled = CircuitElm.parseInt(st.nextToken()) != 0;
                        triggerMode = CircuitElm.parseInt(st.nextToken());
                        triggerSlope = CircuitElm.parseInt(st.nextToken());
                        triggerLevel = CircuitElm.parseDouble(st.nextToken());
                        triggerHoldoff = CircuitElm.parseDouble(st.nextToken());
                        triggerPosition = CircuitElm.parseDouble(st.nextToken());
                        triggerSource = CircuitElm.parseInt(st.nextToken());
                        rearmSingleTrigger();
                    }
                    if ((flags & FLAG_HISTORY) != 0 && st.hasMoreTokens()) {
                        historyEnabled = CircuitElm.parseInt(st.nextToken()) != 0;
                        historyDepth = CircuitElm.parseInt(st.nextToken());
                        historyCaptureMode = CircuitElm.parseInt(st.nextToken());
                        historySource = CircuitElm.parseInt(st.nextToken());
                        trimHistoryToDepth();
                    }
                } catch (Exception ignored) {
                }

                while (st.hasMoreTokens()) {
                    if (text == null) {
                        text = st.nextToken();
                    } else {
                        text += " " + st.nextToken();
                    }
                }
            } catch (MissingPartException e) {
                throw e;
            } catch (Exception ee) {
            }
        } else {
            // old-style dump
            CircuitElm yElm = null;
            int ivalue = 0;
            manDivisions = 8;
            try {
                position = CircuitElm.parseInt(st.nextToken());
                int ye = -1;
                if ((flags & FLAG_YELM) != 0) {
                    ye = CircuitElm.parseInt(st.nextToken());
                    if (ye != -1) {
                        yElm = simulator().getElm(ye);
                    }
                    // sinediode.txt has yElm set to something even though there's no xy plot...?
                    if (!plot2dFlag) {
                        yElm = null;
                    }
                }
                if ((flags & FLAG_IVALUE) != 0) {
                    ivalue = CircuitElm.parseInt(st.nextToken());
                }

                // Optional extensions (must come before optional custom label text)
                try {
                    if ((flags & FLAG_TRIGGER) != 0 && st.hasMoreTokens()) {
                        triggerEnabled = CircuitElm.parseInt(st.nextToken()) != 0;
                        triggerMode = CircuitElm.parseInt(st.nextToken());
                        triggerSlope = CircuitElm.parseInt(st.nextToken());
                        triggerLevel = CircuitElm.parseDouble(st.nextToken());
                        triggerHoldoff = CircuitElm.parseDouble(st.nextToken());
                        triggerPosition = CircuitElm.parseDouble(st.nextToken());
                        triggerSource = CircuitElm.parseInt(st.nextToken());
                        rearmSingleTrigger();
                    }
                    if ((flags & FLAG_HISTORY) != 0 && st.hasMoreTokens()) {
                        historyEnabled = CircuitElm.parseInt(st.nextToken()) != 0;
                        historyDepth = CircuitElm.parseInt(st.nextToken());
                        historyCaptureMode = CircuitElm.parseInt(st.nextToken());
                        historySource = CircuitElm.parseInt(st.nextToken());
                        trimHistoryToDepth();
                    }
                } catch (Exception ignored) {
                }

                while (st.hasMoreTokens()) {
                    if (text == null) {
                        text = st.nextToken();
                    } else {
                        text += " " + st.nextToken();
                    }
                }
            } catch (Exception ee) {
            }
            setValues(value, ivalue, ce, yElm);
        }
        if (text != null) {
            text = CustomLogicModel.unescape(text);
        }
        plot2d = plot2dFlag;
        setFlags(flags);
        // the plots read above have no buffers yet, and a run may start before the next frame
        resetGraph();
    }

    void setFlags(int flags) {
        showI = (flags & 1) != 0;
        showV = (flags & 2) != 0;
        showMax = (flags & 4) == 0;
        showFreq = (flags & 8) != 0;
        manualScale = (flags & FLAG_MAN_SCALE) != 0;
        plotXY = (flags & 128) != 0;
        showMin = (flags & 256) != 0;
        showScale = (flags & 512) != 0;
        showFFT((flags & 1024) != 0);
        maxScale = (flags & 8192) != 0;
        showRMS = (flags & 16384) != 0;
        showDutyCycle = (flags & 32768) != 0;
        logSpectrum = (flags & 65536) != 0;
        showAverage = (flags & (1 << 17)) != 0;
        showElmInfo = (flags & (1 << 20)) != 0;
        showP2P = (flags & FLAG_SHOW_P2P) != 0;
        showPhase = (flags & FLAG_SHOW_PHASE) != 0;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void saveAsDefault() {
        if (!OptionsManager.hasLocalStorage()) {
            return;
        }
        if (plots.isEmpty()) {
            return;
        }
        // store current scope settings as default.  2 is a version code; version 1 ends after the speed
        StringBuilder sb = new StringBuilder("2 " + getFlags() + " " + clamp(plots.get(0).scopePlotSpeed, 1, 1024));
        // a file may have values out of the range readDefaults() takes
        sb.append(' ').append(clamp(manDivisions, 1, MAX_DIVISIONS));
        sb.append(' ').append(triggerEnabled ? 1 : 0).append(' ').append(triggerMode).append(' ').append(triggerSlope);
        sb.append(' ').append(triggerLevel).append(' ').append(Math.max(0, triggerHoldoff));
        sb.append(' ').append(clamp(triggerPosition, 0, 1));
        sb.append(' ').append(triggerSource);
        sb.append(' ').append(historyEnabled ? 1 : 0).append(' ').append(clamp(historyDepth, 1, 64));
        sb.append(' ').append(historyCaptureMode).append(' ').append(historySource);
        // the first trace of each unit stands for all of them
        for (int u = 0; u != UNITS_COUNT; u++) {
            for (ScopePlot p : plots) {
                if (p.units == u && p.manScale > 0 && p.manScale < Double.MAX_VALUE) {
                    sb.append(' ').append(u).append(' ').append(p.getPlotFlags());
                    sb.append(' ').append(p.manScale).append(' ').append(clamp(p.manVPosition, -V_POSITION_STEPS, V_POSITION_STEPS));
                    break;
                }
            }
        }
        OptionsManager.setOptionInStorage("scopeDefaults", sb.toString());
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    /** The stored defaults as numbers (SP_SCP_02_09), or null when there are none or one of them makes no sense. */
    private static double[] readDefaults() {
        String str = OptionsManager.getOptionFromStorage("scopeDefaults", null);
        if (str == null) {
            return null;
        }
        String[] arr = str.split(" ");
        double[] d = new double[arr.length];
        try {
            for (int i = 0; i != d.length; i++) {
                d[i] = Double.parseDouble(arr[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        boolean ok = d.length >= 3 && d[1] >= 0 && d[2] >= 1 && d[2] <= 1024;
        if (ok && d.length > 3) {
            ok = d.length >= DEFAULTS_TRACES && d[3] >= 1 && d[3] <= MAX_DIVISIONS
                    && d[5] >= TRIG_MODE_AUTO && d[5] <= TRIG_MODE_SINGLE && d[6] >= TRIG_SLOPE_RISING && d[6] <= TRIG_SLOPE_FALLING
                    && Math.abs(d[7]) < Double.MAX_VALUE && d[8] >= 0 && d[9] >= 0 && d[9] <= 1 && d[10] >= 0
                    && d[12] >= 1 && d[12] <= 64 && d[13] >= HISTORY_CAPTURE_MANUAL && d[13] <= HISTORY_CAPTURE_ON_TRIGGER && d[14] >= 0;
            for (int i = DEFAULTS_TRACES; ok && i < d.length; i += 4) {
                ok = i + 3 < d.length && d[i + 2] > 0 && d[i + 2] < Double.MAX_VALUE && Math.abs(d[i + 3]) <= V_POSITION_STEPS;
            }
        }
        return ok ? d : null;
    }

    boolean loadDefaults() {
        double[] d = readDefaults();
        if (d == null) {
            return false;
        }
        setFlags((int) d[1]);
        plotXY = false; // a new scope shows traces, also when the default was an X/Y one
        speed = (int) d[2];
        if (d.length < DEFAULTS_TRACES) {
            return true; // version 1
        }
        manDivisions = (int) d[3];
        triggerEnabled = d[4] == 1;
        triggerMode = (int) d[5];
        triggerSlope = (int) d[6];
        triggerLevel = d[7];
        triggerHoldoff = d[8];
        triggerPosition = d[9];
        triggerSource = (int) d[10];
        historyEnabled = d[11] == 1;
        historyDepth = (int) d[12];
        historyCaptureMode = (int) d[13];
        historySource = (int) d[14];
        applyTraceDefaults();
        return true;
    }

    /** Gives the traces of a new scope the coupling, and with a manual scale the scale and position, stored as default. */
    void applyTraceDefaults() {
        double[] d = readDefaults();
        if (d == null || d.length < DEFAULTS_TRACES) {
            return;
        }
        for (ScopePlot p : plots) {
            if (manualScale) {
                p.manScale = getManScaleFromMaxScale(p.units, false); // the divisions may be others now
            }
            for (int i = DEFAULTS_TRACES; i < d.length; i += 4) {
                if (p.units == (int) d[i]) {
                    p.setAcCoupled(((int) d[i + 1] & ScopePlot.FLAG_AC) != 0);
                    if (manualScale) {
                        p.applyManualScale(d[i + 2], (int) d[i + 3]);
                    }
                }
            }
        }
    }

    void allocImage() {
        if (imageCanvas != null) {
            imageCanvas.setWidth(rect.width + "PX");
            imageCanvas.setHeight(rect.height + "PX");
            imageCanvas.setCoordinateSpaceWidth(rect.width);
            imageCanvas.setCoordinateSpaceHeight(rect.height);
            clear2dView();
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void handleMenu(String mi, boolean state) {
        if (mi == "maxscale") {
            maxScale();
        }
        if (mi == "showvoltage") {
            showVoltage(state);
        }
        if (mi == "showcurrent") {
            showCurrent(state);
        }
        if (mi == "showscale") {
            showScale(state);
        }
        if (mi == "showpeak") {
            showMax(state);
        }
        if (mi == "shownegpeak") {
            showMin(state);
        }
        if (mi == "showp2p") {
            showP2P = state;
        }
        if (mi == "showphaseangle") {
            showPhase = state;
        }
        if (mi == "showfreq") {
            showFreq(state);
        }
        if (mi == "showfft") {
            showFFT(state);
        }
        if (mi == "logspectrum") {
            logSpectrum = state;
        }
        if (mi == "showrms") {
            showRMS = state;
        }
        if (mi == "showaverage") {
            showAverage = state;
        }
        if (mi == "showduty") {
            showDutyCycle = state;
        }
        if (mi == "showelminfo") {
            showElmInfo = state;
        }
        if (mi == "showpower") {
            setValue(VAL_POWER);
        }
        if (mi == "showib") {
            setValue(VAL_IB);
        }
        if (mi == "showic") {
            setValue(VAL_IC);
        }
        if (mi == "showie") {
            setValue(VAL_IE);
        }
        if (mi == "showvbe") {
            setValue(VAL_VBE);
        }
        if (mi == "showvbc") {
            setValue(VAL_VBC);
        }
        if (mi == "showvce") {
            setValue(VAL_VCE);
        }
        if (mi == "showvcevsic") {
            plot2d = true;
            plotXY = false;
            setValues(VAL_VCE, VAL_IC, getElm(), null);
            startAxes();
            resetGraph();
        }

        if (mi == "showvvsi") {
            plot2d = state;
            plotXY = false;
            startAxes();
            resetGraph();
        }
        if (mi == "manualscale") {
            setManualScale(state, true);
        }
        if (mi == "plotxy") {
            plotXY = plot2d = state;
            if (plot2d) {
                plots = visiblePlots;
            }
            if (plot2d && plots.size() == 1) {
                selectY();
            }
            startAxes();
            resetGraph();
        }
        if (mi == "showresistance") {
            setValue(VAL_R);
        }
    }

//    void select() {
//    	sim.setMouseElm(elm);
//    	if (plotXY) {
//    		sim.plotXElm = elm;
//    		sim.plotYElm = yElm;
//    	}
//    }

    void selectY() {
        CircuitElm yElm = (plots.size() == 2) ? plots.get(1).elm : null;
        int e = (yElm == null) ? -1 : simulator().locateElm(yElm);
        int firstE = e;
        while (true) {
            for (e++; e < simulator().elmList.size(); e++) {
                CircuitElm ce = simulator().elmList.get(e);
                if ((ce instanceof OutputElm || ce instanceof ProbeElm) &&
                        ce != plots.get(0).elm) {
                    yElm = ce;
                    if (plots.size() == 1) {
                        plots.add(new ScopePlot(cirSim, circuitDocument, yElm, UNITS_V));
                    } else {
                        plots.get(1).setElm(yElm);
                        plots.get(1).units = UNITS_V;
                    }
                    return;
                }
            }
            if (firstE == -1) {
                return;
            }
            e = firstE = -1;
        }
        // not reached
    }

    void onMouseWheel(MouseWheelEvent e) {
        wheelDeltaY += CirSim.wheelUnits(e.getNativeEvent()) * circuitEditor().wheelSensitivity;
        if (wheelDeltaY > 5) {
            slowDown();
            wheelDeltaY = 0;
        }
        if (wheelDeltaY < -5) {
            speedUp();
            wheelDeltaY = 0;
        }
    }

    /** @return the chosen trace, or the first one */
    private ScopePlot getMainPlot() {
        if (selectedPlot >= 0 && visiblePlots.size() > selectedPlot) {
            return visiblePlots.get(selectedPlot);
        }
        return visiblePlots.size() > 0 ? visiblePlots.get(0) : plots.get(0);
    }

    public CircuitElm getElm() {
        return getMainPlot().elm;
    }

    /** @return the element of the circuit that {@link #getElm()} is, or is a part of ([SP_SCP_02_12]) */
    public CircuitElm getCircuitElm() {
        return getMainPlot().getCircuitElm();
    }

    boolean viewingWire() {
        for (ScopePlot plot : plots) {
            if (plot.elm instanceof WireElm) {
                return true;
            }
        }
        return false;
    }

    CircuitElm getXElm() {
        return getElm();
    }

    CircuitElm getYElm() {
        if (plots.size() == 2) {
            return plots.get(1).elm;
        }
        return null;
    }

    boolean needToRemove() {
        boolean ret = true;
        boolean removed = false;
        for (int i = 0; i != plots.size(); i++) {
            if (!plots.get(i).findElm() && !plots.get(i).isWaiting()) {
                plots.remove(i--);
                removed = true;
            } else {
                ret = false;
            }
        }
        if (removed) {
            calcVisiblePlots();
        }
        return ret;
    }

    public boolean isManualScale() {
        return manualScale;
    }

    public double getManScaleFromMaxScale(int units, boolean roundUp) {
        // When the user manually switches to manual scale (and we don't already have a setting) then
        // call with "roundUp=true" to get a "sensible" suggestion for the scale. When importing from
        // a legacy file then call with "roundUp=false" to stay as close as possible to the old presentation
        double s = scale[units];
        if (units > UNITS_A) {
            s = 0.5 * s;
        }
        if (roundUp) {
            return ScopePropertiesDialog.nextHighestScale((2 * s) / (double) (manDivisions));
        } else {
            return (2 * s) / (double) (manDivisions);
        }
    }

    static String exportAsDecOrHex(int v, int thresh) {
        // If v>=thresh then export as hex value prefixed by "x", else export as decimal
        // Allows flags to be exported as dec if in an old value (for compatibility) or in hex if new value
        if (v >= thresh) {
            return "x" + Integer.toHexString(v);
        } else {
            return Integer.toString(v);
        }
    }

    static int importDecOrHex(String s) {
        if (s.charAt(0) == 'x') {
            return Integer.parseInt(s.substring(1), 16);
        } else {
            return Integer.parseInt(s);
        }
    }
}
