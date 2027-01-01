package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.user.client.Command;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.Widget;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.dialog.SlidersDialog;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;

// values with sliders
public class Adjustable extends BaseCirSimDelegate implements Command {
    CircuitElm elm;
    
    public CircuitElm getElm() {
        return elm;
    }
    
    public double minValue;
    public double maxValue;
    int flags;
    public String sliderText = "";

    /** The slider moves over the logarithm of the value; needs both limits above zero, else it is linear. */
    public boolean logarithmic;
    /** The value goes by steps of this size, counted from minValue; 0 = any value. */
    public double step;

    // null if this Adjustable has its own slider, non-null if it's sharing another one.
    public Adjustable sharedSlider;

    public static final int FLAG_SHARED = 1;
    public static final int FLAG_LOG = 2;

    /** Of more steps than this a rounded value would not differ from the value itself. */
    private static final double MAX_STEPS = 1e9;

    // index of value in getEditInfo() list that this slider controls
    int editItem;
    
    public int getEditItem() {
        return editItem;
    }

    public Label label, valueLabel;
    Scrollbar slider;
    Button editAdjustableButton, editElementButton;
    Widget row;
    boolean settingValue;
    /** The value is the one of the thumb's position, not one set elsewhere. */
    private boolean movedByUser;

    public Adjustable(CirSim cirSim, CircuitElm ce, int item) {
        super(cirSim);
        minValue = 1;
        maxValue = 1000;
        flags = 0;
        elm = ce;
        editItem = item;
        EditInfo ei = ce.getEditInfo(editItem);
        if (ei != null && ei.maxVal != ei.minVal && !Double.isNaN(ei.minVal) && !Double.isNaN(ei.maxVal)) {
            minValue = Math.min(ei.minVal, ei.maxVal);
            maxValue = Math.max(ei.minVal, ei.maxVal);
        }
    }

    // undump
    public Adjustable(StringTokenizer st, CirSim sim) {
        super(sim);
        int e = Integer.parseInt(st.nextToken());
        if (e == -1)
            return;
        try {
            String ei = st.nextToken();

            // forgot to dump a "flags" field in the initial code, so we have to do this to support backward compatibility
            if (ei.startsWith("F")) {
                flags = Integer.parseInt(ei.substring(1));
                ei = st.nextToken();
            }

            editItem = Integer.parseInt(ei);
            minValue = Double.parseDouble(st.nextToken());
            maxValue = Double.parseDouble(st.nextToken());
            if ((flags & FLAG_SHARED) != 0) {
                int ano = Integer.parseInt(st.nextToken());
                sharedSlider = ano == -1 ? null : getActiveDocument().adjustableManager.adjustables.get(ano);
            }
            sliderText = CustomLogicModel.unescape(st.nextToken());
            logarithmic = (flags & FLAG_LOG) != 0;
            if (st.hasMoreTokens()) {
                setStep(Double.parseDouble(st.nextToken()));
            }
        } catch (Exception ex) {
            CirSim.console("Adjustable: incomplete slider line for element " + e + ": " + ex);
        }
        try {
            elm = simulator().getElm(e);
        } catch (Exception ex) {
        }
    }

    boolean createSlider() {
        if (elm == null)
            return false;
        EditInfo ei = elm.getEditInfo(editItem);
        if (ei == null)
            return false;
        if (sharedSlider != null)
            return true;

        // Avoid duplicate sliders if createSliders() is called multiple times.
        // (This can happen on imports, edits, or UI refreshes.)
        deleteSlider();

        if (sliderText == null || sliderText.isEmpty())
            return false;
        double value = ei.value;
        createSlider(value);
        return true;
    }

    public void createSlider(double value) {
        label = new Label(Locale.LS(sliderText));
        label.addStyleName("topSpace");
        valueLabel = new Label();
        valueLabel.addStyleName("topSpace");
        int intValue = toSliderPosition(value);
        slider = new Scrollbar(cirSim, Scrollbar.HORIZONTAL, intValue, 1, 0, 100, this, elm);
        slider.setSteps(this::nextPosition);
        movedByUser = false;

        editAdjustableButton = new Button("\u2699"); // Gear icon
        editAdjustableButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                circuitEditor().doSliders(elm);
            }
        });

        editElementButton = new Button("\u270E"); // Pencil icon
        editElementButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                circuitEditor().doEditElementOptions(elm);
            }
        });
        
        updateValueLabel();

        row = addSliderToDialog(label, valueLabel, slider, editAdjustableButton, editElementButton);
    }

    public Widget addSliderToDialog(Label titleLabel, Label valueLabel, Scrollbar slider, Button btn1, Button btn2) {
        CirSim cirSim = (CirSim) this.cirSim;
        SlidersDialog slidersDialog = cirSim.slidersDialog;
        if (slidersDialog == null) return null;
        Widget row = slidersDialog.addSlider(titleLabel, valueLabel, slider, btn1, btn2);
        if (!slidersDialog.isShowing()) {
            slidersDialog.show();
            cirSim.updateSlidersDialogPosition();
            cirSim.setSlidersDialogHeight();
        }
        return row;
    }

    public void removeSliderFromDialog(Widget row) {
        CirSim cirSim = (CirSim) this.cirSim;
        SlidersDialog slidersDialog = cirSim.slidersDialog;
        if (slidersDialog == null) return;
        slidersDialog.removeSlider(row);
        if (slidersDialog.isEmpty()) {
            slidersDialog.hide();
        }
    }

    public void setSliderValue(double value) {
        setPosition(toSliderPosition(value));
    }

    // a shared slider shows the place of the value between the limits of this adjustable, not of its owner
    private void setPosition(int position) {
        if (sharedSlider != null) {
            sharedSlider.setPosition(position);
            return;
        }
        if (slider == null)
            return;
        settingValue = true; // don't recursively set value again in execute()
        slider.setValue(position);
        movedByUser = false;
        updateValueLabel();
        settingValue = false;
    }

    public void execute() {
        if (settingValue) {
            return;
        }
        // [SP_AGA_04_02] a user slider change of a document an agent run owns ends the run first
        getActiveDocument().cancelAgentRun();
        movedByUser = true;
        barStep.run(circuitEditor(), slider, () -> {
            ArrayList<Adjustable> adjustables = getActiveDocument().adjustableManager.adjustables;
            for (int i = 0; i != adjustables.size(); i++) {
                Adjustable adj = adjustables.get(i);
                if (adj == this || adj.sharedSlider == this) {
                    adj.executeSlider();
                }
            }
        });
    }

    private final BarStep barStep = new BarStep();

    void executeSlider() {
        EditInfo ei = elm.getEditInfo(editItem);
        if (ei == null) {
            // the element has this value with another of its options only
            return;
        }
        renderer().needsAnalysis();
        double before = ei.value;
        ei.value = getSliderValue();
        ei.fromSlider = true;
        elm.setEditValue(editItem, ei);
        updateValueLabel();
        // a click on the thumb runs the command without a change, and an element may keep a
        // rounded or limited value
        ei = elm.getEditInfo(editItem);
        if (ei == null || ei.value != before) {
            cirSim.setUnsavedChanges(true);
        }
        cirSim.repaint();
    }

    void updateValueLabel() {
        if (valueLabel == null) return;
        EditInfo ei = elm.getEditInfo(editItem);
        String valueString;
        if (ei != null && ei.unit != null) {
            valueString = CircuitElm.getUnitText(ei.value, ei.unit);
        } else {
            // format to 2 decimal places
            valueString = String.valueOf(Math.round(getSliderValue() * 100) / 100.0);
        }
        valueLabel.setText(valueString);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public double getSliderValue() {
        Scrollbar source = sharedSlider == null ? slider : sharedSlider.slider;
        if (source == null)
            return minValue;
        return valueAt(source.getValue());
    }

    /** Whether a slider between these limits can be logarithmic. */
    public static boolean canBeLogarithmic(double min, double max) {
        return min > 0 && max > 0;
    }

    private boolean isLogarithmic() {
        return logarithmic && canBeLogarithmic(minValue, maxValue);
    }

    /** Takes the size of the steps; what is no size means any value. */
    public void setStep(double size) {
        step = size > 0 && !Double.isInfinite(size) ? size : 0;
    }

    /** The value of a slider position (0..100). */
    private double valueAt(int position) {
        double value;
        if (isLogarithmic() && position > 0 && position < 100) {
            value = minValue * Math.exp(Math.log(maxValue / minValue) * position / 100);
        } else {
            value = minValue + (maxValue - minValue) * position / 100;
        }
        if (step == 0 || Math.abs(maxValue - minValue) / step > MAX_STEPS) {
            return value;
        }
        // the last step that fits ends the range when the limits are not a whole number of steps apart
        double last = Math.floor(Math.abs(maxValue - minValue) / step + 1e-9);
        double steps = Math.min(Math.round(Math.abs(value - minValue) / step), last);
        return minValue + (maxValue < minValue ? -steps : steps) * step;
    }

    /** How far this slider goes in the given direction from one value to another; not above 0 = not at all. */
    private double ahead(double from, double to, int direction) {
        return (to - from) * (maxValue < minValue ? -direction : direction);
    }

    /**
     * Where an arrow or the wheel moves the thumb: to the next position that changes a value of this
     * slider, so that steps wider than a position do not stop it.
     */
    private int nextPosition(int position, int direction) {
        ArrayList<Adjustable> driven = new ArrayList<>();
        // a value that came from elsewhere may lie between two steps: the next step can be the one of this position
        boolean between = !movedByUser;
        for (Adjustable adj : getActiveDocument().adjustableManager.adjustables) {
            if (adj == this || adj.sharedSlider == this) {
                driven.add(adj);
                between &= adj.step > 0;
            }
        }
        for (int next = between ? position : position + direction; next >= 0 && next <= 100; next += direction) {
            for (Adjustable adj : driven) {
                EditInfo ei = between ? adj.elm.getEditInfo(adj.editItem) : null;
                double from = ei == null ? adj.valueAt(position) : ei.value;
                if (adj.ahead(from, adj.valueAt(next), direction) > adj.step * 1e-6) {
                    return next;
                }
            }
        }
        return position;
    }

    // Slider position (0..100) for a value; a zero-width range (min == max) maps to 0.
    private int toSliderPosition(double value) {
        double range = maxValue - minValue;
        if (range == 0 || Double.isNaN(range))
            return 0;
        double position = isLogarithmic()
                ? (value <= 0 ? 0 : Math.log(value / minValue) * 100 / Math.log(maxValue / minValue))
                : (value - minValue) * 100 / range;
        // round, not truncate: truncation shows (and on the next touch applies) one step less
        return (int) Math.round(Math.max(0, Math.min(100, position)));
    }

    public void deleteSlider() {
        if (row == null) {
            return;
        }
        removeSliderFromDialog(row);

        // Clear references so future createSlider() calls rebuild cleanly.
        row = null;
        slider = null;
        label = null;
        valueLabel = null;
        editAdjustableButton = null;
        editElementButton = null;
    }

    // Mouse wheel over the element moves its slider (or the slider it shares).
    void onMouseWheel(MouseWheelEvent e) {
        Scrollbar source = sharedSlider == null ? slider : sharedSlider.slider;
        if (source != null)
            source.onMouseWheel(e);
    }

    void setMouseElm(CircuitElm e) {
        if (slider != null)
            slider.draw();
    }

    public boolean sliderBeingShared() {
        ArrayList<Adjustable> adjustables = getActiveDocument().adjustableManager.adjustables;
        for (int i = 0; i != adjustables.size(); i++) {
            Adjustable adj = adjustables.get(i);
            if (adj.sharedSlider == this)
                return true;
        }
        return false;
    }

    String dump() {
        int ano = -1;
        if (sharedSlider != null) {
            ano = getActiveDocument().adjustableManager.adjustables.indexOf(sharedSlider);
        }

        return simulator().locateElmForDump(elm) + " F" + (logarithmic ? FLAG_SHARED | FLAG_LOG : FLAG_SHARED) + " " + editItem + " " + minValue + " " + maxValue + " " + ano + " " +
                CustomLogicModel.escape(sliderText) + (step > 0 ? " " + step : "");
    }

}
