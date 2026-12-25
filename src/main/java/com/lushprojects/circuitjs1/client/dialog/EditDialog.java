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

package com.lushprojects.circuitjs1.client.dialog;


import com.google.gwt.dom.client.Style.Unit;
import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.event.shared.GwtEvent;
import com.google.gwt.i18n.client.NumberFormat;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.Adjustable;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.SimulationContextAware;
import com.lushprojects.circuitjs1.client.UndoManager;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.UnitValues;

import java.util.ArrayList;
import java.util.List;

public class EditDialog extends Dialog {
    Editable elm;
    CirSim cframe;
    Button applyButton, okButton, cancelButton;
    EditInfo einfos[];
    int einfocount;
    final int barmax = 1000;
    VerticalPanel mainPanel;
    HorizontalPanel bottomButtonPanel;
    static NumberFormat noCommaFormat = NumberFormat.getFormat("####.##########");
    /** The document the dialog was opened in; another tab may be visible when it is applied. */
    private final CircuitDocument document;
    /** What the dialog changes is one history step. */
    private final UndoManager.EditStep step = new UndoManager.EditStep();

    public EditDialog(Editable ce, CirSim f) {
//		super(f, "Edit Component", false);
        super(); // Do we need this?
        setText(Locale.LS("Edit Component"));
        cframe = f;
        document = f.getActiveDocument();
        elm = ce;
        if (elm instanceof SimulationContextAware) {
            ((SimulationContextAware) elm).setSimulationContext(cframe.getActiveDocument());
        }
//		setLayout(new EditDialogLayout());
        mainPanel = new VerticalPanel();
        setWidget(mainPanel);
        // Room for the largest editor (EditOptions has 14 rows); the build loop is bounded by it.
        einfos = new EditInfo[32];
//		noCommaFormat = DecimalFormat.getInstance();
//		noCommaFormat.setMaximumFractionDigits(10);
//		noCommaFormat.setGroupingUsed(false);
        bottomButtonPanel = new HorizontalPanel();
        bottomButtonPanel.setWidth("100%");
        bottomButtonPanel.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        bottomButtonPanel.setStyleName("topSpace");
        mainPanel.add(problemLabel);
        mainPanel.add(bottomButtonPanel);
        applyButton = new Button(Locale.LS("Apply"));
        bottomButtonPanel.add(applyButton);
        applyButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                inDocument(EditDialog.this::apply);
            }
        });
        bottomButtonPanel.add(okButton = new Button(Locale.LS("OK")));
        okButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                inDocument(() -> {
                    if (apply())
                        closeDialog();
                });
            }
        });
        bottomButtonPanel.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        bottomButtonPanel.add(cancelButton = new Button(Locale.LS("Cancel")));
        cancelButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                closeDialog();
            }
        });
        buildDialog();
        this.center();
    }

    @Override
    public void closeDialog() {
        super.closeDialog();
        resetDialog();
    }

    void buildDialog() {
        int i;
        HorizontalPanel hp = new HorizontalPanel();
        VerticalPanel vp = new VerticalPanel();
        mainPanel.insert(hp, mainPanel.getWidgetIndex(problemLabel));
        hp.add(vp);
        for (i = 0; i < einfos.length; i++) {
            Label l = null;
            int row = i == 0 ? 0 : elm.getRowAfter(einfos[i - 1].row);
            einfos[i] = elm.getEditInfo(row);
            if (einfos[i] == null)
                break;
            final EditInfo ei = einfos[i];
            ei.row = row;
            String name = Locale.LS(ei.name);
            if (ei.name.startsWith("<"))
                vp.add(l = new HTML(name));
            else
                vp.add(l = new Label(name));
            if (i != 0 && l != null)
                l.setStyleName("topSpace");
            if (ei.choice != null) {
                vp.add(ei.choice);
                ei.shownChoice = ei.choice.getSelectedIndex();
                ei.choice.addChangeHandler(new ChangeHandler() {
                    public void onChange(ChangeEvent e) {
                        itemStateChanged(e);
                    }
                });
            } else if (ei.checkbox != null) {
                vp.add(ei.checkbox);
                ei.checkbox.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
                    public void onValueChange(ValueChangeEvent<Boolean> e) {
                        itemStateChanged(e);
                    }
                });
            } else if (ei.button != null) {
                vp.add(ei.button);
                if (ei.loadFile != null) {
                    //Open file dialog
                    vp.add(ei.loadFile);
                    ei.button.addClickHandler(new ClickHandler() {
                        public void onClick(ClickEvent event) {
                            ei.loadFile.open();
                        }
                    });
                } else {
                    //Normal button press
                    ei.button.addClickHandler(new ClickHandler() {
                        public void onClick(ClickEvent event) {
                            itemStateChanged(event);
                        }
                    });
                }
            } else if (ei.textArea != null) {
                vp.add(ei.textArea);
                closeOnEnter = false;
            } else if (ei.widget != null) {
                vp.add(ei.widget);
            } else {
                vp.add(ei.textf = new TextBox());
                if (ei.text != null) {
                    ei.textf.setText(ei.text);
                    ei.textf.setVisibleLength(50);
                }
                if (ei.text == null) {
                    showValue(ei);
                }
                if (ei.isColor) {
                    ei.textf.getElement().setAttribute("type", "color");
                    ei.textf.getElement().setAttribute("style", "width:178px;padding:0");
                }
            }
            if (vp.getWidgetCount() > 15) {
                // start a new column
                vp = new VerticalPanel();
                hp.add(vp);
                vp.getElement().getStyle().setPaddingLeft(10, Unit.PX);
            }
        }
        einfocount = i;
    }

    double diffFromInteger(double x) {
        return Math.abs(x - Math.round(x));
    }

    String unitString(EditInfo ei) {
        // express the amplitude of a wave in rms if that would be shorter
        double rms = ei.value * ei.rmsFactor;
        if (Math.abs(rms) > 1e-4 && diffFromInteger(rms * 1e4) < 1e-2 && diffFromInteger(ei.value * 1e4) > 1e-2)
            return unitString(ei, rms) + "rms";
        return unitString(ei, ei.value);
    }

    private void showValue(EditInfo ei) {
        ei.shownText = unitString(ei);
        ei.textf.setText(ei.shownText);
    }

    static String unitString(EditInfo ei, double v) {
        double va = Math.abs(v);
        if (ei != null && ei.dimensionless)
            return noCommaFormat.format(v);
        if (Double.isInfinite(va))
            return noCommaFormat.format(v);
        if (v == 0) return "0";
        if (va < 1e-12)
            return noCommaFormat.format(v * 1e15) + "f";
        if (va < 1e-9)
            return noCommaFormat.format(v * 1e12) + "p";
        if (va < 1e-6)
            return noCommaFormat.format(v * 1e9) + "n";
        if (va < 1e-3)
            return noCommaFormat.format(v * 1e6) + "u";
        if (va < 1 /*&& !ei.forceLargeM*/)
            return noCommaFormat.format(v * 1e3) + "m";
        if (va < 1e3)
            return noCommaFormat.format(v);
        if (va < 1e6)
            return noCommaFormat.format(v * 1e-3) + "k";
        if (va < 1e9)
            return noCommaFormat.format(v * 1e-6) + "M";
        return noCommaFormat.format(v * 1e-9) + "G";
    }

    /**
     * [SP_EIC_02_04] The value typed for a row.
     *
     * @throws NumberFormatException when the text is not a number
     */
    static double parseUnits(EditInfo ei, String text) {
        text = text.trim();
        if (ei.canBeInfinite && text.equals(noCommaFormat.format(Double.POSITIVE_INFINITY)))
            return Double.POSITIVE_INFINITY;
        if (ei.rmsFactor != 0 && text.endsWith("rms"))
            return parseUnits(text.substring(0, text.length() - 3), ei.getUnit()) / ei.rmsFactor;
        return parseUnits(text, ei.getUnit());
    }

    static double parseUnits(String text) {
        return parseUnits(text, null);
    }

    private static double parseUnits(String text, String unit) {
        Double value = UnitValues.parseTyped(text, unit);
        if (value == null)
            throw new NumberFormatException(text);
        return value;
    }

    @Override
    boolean apply() {
        return showProblems(applyRows(null));
    }

    /**
     * [SP_EIC_02_02] Hands the rows over to the element: all of them, or none when a number cannot
     * be read.
     *
     * @param changed a choice or checkbox that has been handed over and changed the rows of the
     *                element, or null. The rows are built anew then, so what can be read is handed
     *                over, but not to a row that is another one now
     * @return what was not taken over as it was typed
     */
    private List<String> applyRows(EditInfo changed) {
        List<String> problems = new ArrayList<>();
        // a number nobody touched is not read again and gives no message
        Double typed[] = new Double[einfocount];
        boolean skipped[] = new boolean[einfocount];
        for (int i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            if (ei.isNumber() && !ei.textf.getText().equals(ei.shownText)) {
                try {
                    typed[i] = parseUnits(ei, ei.textf.getText());
                } catch (NumberFormatException ex) {
                    problems.add(unreadable(ei, ei.textf.getText()));
                    skipped[i] = true;
                }
            }
        }
        if (changed == null && !problems.isEmpty())
            return problems;

        for (int i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            if (ei.button != null || ei == changed || (ei.choice != null && ei.choice.getSelectedIndex() == ei.shownChoice)
                    || (changed != null && !isSameRow(ei, elm.getEditInfo(ei.row)))
                    // the change may have brought new values: a number nobody touched must not put the old one back
                    || (changed != null && ei.isNumber() && typed[i] == null))
                skipped[i] = true;
            if (skipped[i])
                continue;
            if (typed[i] != null)
                ei.value = typed[i];
            ei.unreadable = null;
            elm.setEditValue(ei.row, ei);
            if (ei.unreadable != null)
                problems.add(unreadable(ei, ei.unreadable));
        }

        // the values in force: only now, a row can depend on a later one
        for (int i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            if (skipped[i])
                continue;
            EditInfo now = ei.isNumber() ? elm.getEditInfo(ei.row) : null;
            if (now != null && now.isNumber()) {
                // an element that writes another value back into ei.value needs no message; nor does rounding
                if (typed[i] != null && ei.value == typed[i] && Math.abs(now.value - ei.value) > 1e-3 * Math.abs(ei.value))
                    problems.add(ei.getPlainName() + ": \u201c" + ei.textf.getText() + "\u201d "
                            + Locale.LS("is not possible here, the value is") + " " + unitString(now));
                ei.value = now.value;
                ei.rmsFactor = now.rmsFactor;
                showValue(ei);
            }

            updateSlider(ei);
        }
        cframe.needAnalyze();
        return problems;
    }

    /** Whether a row of the changed element is still the one the dialog shows at this place. */
    private static boolean isSameRow(EditInfo shown, EditInfo now) {
        if (now == null || shown.isNumber() != now.isNumber() || (shown.checkbox == null) != (now.checkbox == null)
                || (shown.choice == null) != (now.choice == null))
            return false;
        return shown.checkbox == null || shown.checkbox.getText().equals(now.checkbox.getText());
    }

    @Override
    public void enterPressed() {
        inDocument(super::enterPressed);
    }

    private void inDocument(Runnable edit) {
        inDocument(cframe, document, () -> document.circuitEditor.edit(step, edit));
    }

    public void itemStateChanged(GwtEvent<?> e) {
        inDocument(() -> changeItem(e.getSource()));
    }

    private void changeItem(Object src) {
        int i;
        EditInfo changed = null;
        boolean applied = false;
        for (i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            if (ei.choice == src || ei.checkbox == src || ei.button == src) {

                // if we're pressing a button, make sure to apply changes first
                if (ei.button == src && !ei.newDialog) {
                    if (!apply())
                        return;
                    applied = true;
                }

                elm.setEditValue(ei.row, ei);
                if (ei.choice != null)
                    ei.shownChoice = ei.choice.getSelectedIndex();
                if (ei.newDialog)
                    changed = ei;
                if (!ei.noAnalyze)
                    cframe.needAnalyze();
            }
        }
        if (changed != null) {
            // apply changes before we reset everything
            // (need to check if we already applied changes; otherwise Diode create simple model button doesn't work)
            if (!applied)
                showProblems(applyRows(changed));

            clearDialog();
            buildDialog();
            for (i = 0; i != einfocount; i++) {
                if (einfos[i].isNumber())
                    updateSlider(einfos[i]);
            }
        }
    }

    private void updateSlider(EditInfo ei) {
        if (elm instanceof CircuitElm) {
            Adjustable adj = cframe.getActiveDocument().adjustableManager.findAdjustable((CircuitElm) elm, ei.row);
            if (adj != null)
                adj.setSliderValue(ei.value);
        }
    }

    public void resetDialog() {
        clearDialog();
        buildDialog();
    }

    public void clearDialog() {
        while (mainPanel.getWidget(0) != problemLabel)
            mainPanel.remove(0);
    }

}

