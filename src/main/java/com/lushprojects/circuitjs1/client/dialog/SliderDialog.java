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


import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.event.shared.GwtEvent;
import com.google.gwt.i18n.client.NumberFormat;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.Adjustable;
import com.lushprojects.circuitjs1.client.AdjustableManager;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.UndoManager;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.List;

// class EditDialog extends Dialog implements AdjustmentListener, ActionListener, ItemListener {
public class SliderDialog extends Dialog {
    CircuitElm elm;
    CirSim sim;
    Button applyButton, okButton, cancelButton;
    EditInfo einfos[];
    int einfocount;
    final int barmax = 1000;
    VerticalPanel vp;
    HorizontalPanel hp;
    NumberFormat noCommaFormat;

    public SliderDialog(CircuitElm ce, CirSim f) {
        super(); // Do we need this?
        setText(Locale.LS("Add Sliders"));
        sim = f;
        elm = ce;
        vp = new VerticalPanel();
        setWidget(vp);
        // Room for the largest editor (EditOptions has 14 rows); the build loop is bounded by it.
        einfos = new EditInfo[32];
        noCommaFormat = NumberFormat.getFormat("####.##########");
        hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        hp.setStyleName("topSpace");
        vp.add(problemLabel);
        vp.add(hp);
        hp.add(applyButton = new Button(Locale.LS("Apply")));
        applyButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                inDocument(SliderDialog.this::apply);
            }
        });
        hp.add(okButton = new Button(Locale.LS("OK")));
        okButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                enterPressed();
            }
        });
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        hp.add(cancelButton = new Button(Locale.LS("Cancel")));
        cancelButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                closeDialog();
            }
        });
        buildDialog();
        this.center();
    }

    void buildDialog() {
        int i;
        int idx;
        for (i = 0; i < einfos.length; i++) {
            int row = i == 0 ? 0 : elm.getRowAfter(einfos[i - 1].row);
            einfos[i] = elm.getEditInfo(row);
            if (einfos[i] == null)
                break;
            EditInfo ei = einfos[i];
            ei.row = row;
            if (!ei.canCreateAdjustable())
                continue;
            Adjustable adj = findAdjustable(ei.row);
            String name = Locale.LS(ei.name);
            idx = vp.getWidgetIndex(problemLabel);

            // remove HTML
            name = name.replaceAll("<[^>]*>", "");
            ei.checkbox = new Checkbox(name, adj != null);
            vp.insert(ei.checkbox, idx++);
            ei.checkbox.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
                public void onValueChange(ValueChangeEvent<Boolean> e) {
                    itemStateChanged(e);
                }
            });

            if (adj != null) {
                if (!adj.sliderBeingShared()) {
                    // add popup to select which slider to share
                    Choice ch = ei.choice = new Choice();
                    ei.choice.addChangeHandler(new ChangeHandler() {
                        public void onChange(ChangeEvent e) {
                            itemStateChanged(e);
                        }
                    });
                    ch.add("New Slider");
                    AdjustableManager adjustableManager = elm.getCircuitDocument().adjustableManager;
                    for (int j = 0; j != adjustableManager.adjustables.size(); j++) {
                        Adjustable adji = adjustableManager.adjustables.get(j);
                        // don't share with an object sharing with someone else
                        if (adji.sharedSlider != null)
                            break;
                        // don't share with ourselves
                        if (adji == adj)
                            continue;
                        ch.add("Share Slider: " + adji.sliderText);
                        if (adji == adj.sharedSlider)
                            ch.setSelectedIndex(ch.getItemCount() - 1);
                    }
                    vp.insert(ch, idx++);
                }
                vp.insert(new Label(Locale.LS("Min Value")), idx++);
                ei.minBox = new TextBox();
                vp.insert(ei.minBox, idx++);
                vp.insert(new Label(Locale.LS("Max Value")), idx++);
                ei.maxBox = new TextBox();
                vp.insert(ei.maxBox, idx++);
                vp.insert(new Label(Locale.LS("Step (0 = any value)")), idx++);
                ei.stepBox = new TextBox();
                ei.stepBox.setText(EditDialog.unitString(ei, adj.step));
                vp.insert(ei.stepBox, idx++);
                ei.logBox = new Checkbox(Locale.LS("Logarithmic Scale"), adj.logarithmic);
                vp.insert(ei.logBox, idx++);
                if (adj.sharedSlider == null) {
                    // select label if this is a new slider
                    vp.insert(new Label(Locale.LS("Label")), idx++);
                    ei.labelBox = new TextBox();
                    ei.labelBox.setText(adj.sliderText);
                    vp.insert(ei.labelBox, idx++);
                }
                ei.minBox.setText(EditDialog.unitString(ei, adj.minValue));
                ei.maxBox.setText(EditDialog.unitString(ei, adj.maxValue));
            }

        }
        einfocount = i;
    }

    Adjustable findAdjustable(int item) {
        AdjustableManager adjustableManager = elm.getCircuitDocument().adjustableManager;
        return adjustableManager.findAdjustable(elm, item);
    }

    boolean apply() {
        List<String> problems = new ArrayList<>();
        int i;
        for (i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            Adjustable adj = findAdjustable(ei.row);
            if (adj == null)
                continue;
//		    if (ei.labelBox == null)  // haven't created UI yet?
//			continue;
            try {
                adj.sliderText = ei.labelBox == null ? "" : ei.labelBox.getText();
                CirSim.console("slidertext " + adj.sliderText + " " + ei.labelBox);
                if (adj.label != null)
                    adj.label.setText(adj.sliderText);
                Double min = readLimit(ei, ei.minBox, adj.minValue, problems);
                Double max = readLimit(ei, ei.maxBox, adj.maxValue, problems);
                Double step = readLimit(ei, ei.stepBox, adj.step, problems);
                if (min == null || max == null || step == null) {
                    continue;
                }
                if (step < 0 || step > Math.abs(max - min)) {
                    problems.add(ei.getPlainName() + ": \u201c" + ei.stepBox.getText() + "\u201d "
                            + Locale.LS("is not a step between these limits"));
                    continue;
                }
                if (ei.logBox.getState() && !Adjustable.canBeLogarithmic(min, max)) {
                    problems.add(ei.getPlainName() + ": " + Locale.LS("a logarithmic scale needs limits above zero"));
                    continue;
                }
                adj.minValue = min;
                adj.maxValue = max;
                adj.setStep(step);
                adj.logarithmic = ei.logBox.getState();
                adj.setSliderValue(ei.value);
            } catch (Exception e) {
                CirSim.console(e.toString());
            }
        }
        return showProblems(problems);
    }

    /** The limit or the step in the box, the present one when nobody touched it, or null when it is not a number. */
    private static Double readLimit(EditInfo ei, TextBox box, double present, List<String> problems) {
        String text = box.getText();
        if (text.equals(EditDialog.unitString(ei, present))) {
            return present;
        }
        try {
            return EditDialog.parseUnits(ei, text);
        } catch (NumberFormatException e) {
            problems.add(unreadable(ei, text));
            return null;
        }
    }

    @Override
    public void enterPressed() {
        inDocument(super::enterPressed);
    }

    /** What the dialog changes is one history step. */
    private final UndoManager.EditStep step = new UndoManager.EditStep();

    private void inDocument(Runnable edit) {
        CircuitDocument document = elm.getCircuitDocument();
        inDocument(sim, document, () -> document.circuitEditor.edit(step, edit));
    }

    public void itemStateChanged(GwtEvent<?> e) {
        inDocument(() -> changeItem(e.getSource()));
    }

    private void changeItem(Object src) {
        int i;
        boolean changed = false;
        AdjustableManager adjustableManager = elm.getCircuitDocument().adjustableManager;
        for (i = 0; i != einfocount; i++) {
            EditInfo ei = einfos[i];
            if (ei.checkbox == src) {
                apply();
                if (ei.checkbox.getState()) {
                    Adjustable adj = new Adjustable(sim, elm, ei.row);
                    adj.sliderText = ei.name.replaceAll(" \\(.*\\)$", "");
                    adj.createSlider(ei.value);
                    adjustableManager.adjustables.add(adj);
                } else {
                    Adjustable adj = findAdjustable(ei.row);
                    adj.deleteSlider();
                    adjustableManager.adjustables.remove(adj);
                    adjustableManager.unlinkShared(adj, true);
                }
                changed = true;
            }
            if (ei.choice == src) {
                apply();
                Adjustable adj = findAdjustable(ei.row);
                if (ei.choice.getSelectedIndex() == 0) {
                    // new slider
                    adj.sharedSlider = null;
                    if (adj.sliderText == null || adj.sliderText.isEmpty())
                        adj.sliderText = ei.name.replaceAll(" \\(.*\\)$", "");
                    adj.createSlider(ei.value);
                } else {
                    int j;
                    int ct = 0;
                    for (j = 0; j != adjustableManager.adjustables.size(); j++) {
                        Adjustable adji = adjustableManager.adjustables.get(j);
                        if (adji.sharedSlider != null)
                            break;
                        if (adji == adj)
                            continue;
                        if (++ct == ei.choice.getSelectedIndex()) {
                            adj.sharedSlider = adji;
                            adj.deleteSlider();
                        }
                    }
                }
                changed = true;
            }
        }
        if (changed) {
            adjustableManager.reorderAdjustables();
            clearDialog();
            buildDialog();
        }
    }

    public void clearDialog() {
        while (vp.getWidget(0) != problemLabel)
            vp.remove(0);
    }
}

