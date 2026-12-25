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

import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseDownHandler;
import com.google.gwt.event.dom.client.MouseMoveEvent;
import com.google.gwt.event.dom.client.MouseMoveHandler;
import com.google.gwt.event.dom.client.MouseOutEvent;
import com.google.gwt.event.dom.client.MouseOutHandler;
import com.google.gwt.event.dom.client.MouseOverEvent;
import com.google.gwt.event.dom.client.MouseOverHandler;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.dom.client.MouseUpHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.CircuitModels;
import com.lushprojects.circuitjs1.client.CustomCompositeModel;
import com.lushprojects.circuitjs1.client.ExtListEntry;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.ModelNaming;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.UndoManager;
import com.lushprojects.circuitjs1.client.element.ChipElm;
import com.lushprojects.circuitjs1.client.element.ChipElm.Pin;
import com.lushprojects.circuitjs1.client.element.CustomCompositeChipElm;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

public class EditCompositeModelDialog extends Dialog
        implements MouseDownHandler, MouseMoveHandler, MouseUpHandler, MouseOutHandler, MouseOverHandler {

    final CirSim cirSim;
    VerticalPanel vp;
    boolean error;
    CustomCompositeChipElm chip;
    int postCount;
    Context2d context;
    CustomCompositeModel model;

    public void setModel(CustomCompositeModel m) {
        model = m;
    }

    public boolean createModel() {
        model = cirSim.getActiveDocument().simulator.getCircuitAsComposite();
        if (model == null)
            return false;
        // [SP_AGA_01_13] the pin layout is the model's own (shared with the agent's build)
        CustomCompositeModel.BuildProblem problem = model.layoutPins();
        if (problem != null) {
            Window.alert(Locale.LS(problem.alert));
            return false;
        }
        model.modelCircuit = cirSim.actionManager.dumpCircuit();
        return true;
    }

    /** The document the dialog was opened in; another tab may be visible when it is applied. */
    private final CircuitDocument document;

    public EditCompositeModelDialog(CirSim cirSim) {
        super();
        this.cirSim = cirSim;
        document = cirSim.getActiveDocument();
        closeOnEnter = true;
    }

    TextBox modelNameTextBox = null;
    Checkbox saveCheck = null;
    Checkbox labelCheck = null;

    public void createDialog() {
        Button okButton;
        vp = new VerticalPanel();
        setWidget(vp);
        setText(Locale.LS("Edit Subcircuit Pin Layout"));
        vp.add(new Label(Locale.LS("Drag the pins to the desired position")));
        
        Canvas canvas = Canvas.createIfSupported();
        canvas.setWidth("400 px");
        canvas.setHeight("400 px");
        canvas.setCoordinateSpaceWidth(400);
        canvas.setCoordinateSpaceHeight(400);
        vp.add(canvas);
        CirSim.doTouchHandlers(null, canvas.getCanvasElement());
        context = canvas.getContext2d();

        chip = new CustomCompositeChipElm(cirSim.getActiveDocument(), 50, 50);
        chip.setEndpoints(50, 50, 200, 50);
        selectedPin = -1;
        createPinsFromModel();

        if (model.name == null) {
            vp.add(new Label(Locale.LS("Model Name")));
            modelNameTextBox = new TextBox();
            vp.add(modelNameTextBox);
            modelNameTextBox.addValueChangeHandler(new ValueChangeHandler<String>() {
                @Override
                public void onValueChange(ValueChangeEvent<String> event) {
                    drawChip();
                }
            });
            // modelNameTextBox.setText(model.name);
        }

        HorizontalPanel hp = new HorizontalPanel();
        hp.add(new Label(Locale.LS("Width")));
        Button b;
        hp.add(b = new Button("+"));
        b.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                edit(() -> adjustChipSize(1, 0));
            }
        });
        hp.add(b = new Button("-"));
        b.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                edit(() -> adjustChipSize(-1, 0));
            }
        });
        hp.add(new Label(Locale.LS("Height")));
        hp.add(b = new Button("+"));
        b.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                edit(() -> adjustChipSize(0, 1));
            }
        });
        hp.add(b = new Button("-"));
        b.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                edit(() -> adjustChipSize(0, -1));
            }
        });
        vp.add(hp);
        hp.addStyleName("topSpace");
        vp.add(labelCheck = new Checkbox(Locale.LS("Show Label")));
        labelCheck.setState(model.showLabel());
        labelCheck.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                edit(() -> model.setShowLabel(labelCheck.getValue()));
                drawChip();
            }
        });
        vp.add(saveCheck = new Checkbox(Locale.LS("Save Across Sessions")));
        saveCheck.setState(model.isSaved());

        canvas.addMouseDownHandler(this);
        canvas.addMouseUpHandler(this);
        canvas.addMouseMoveHandler(this);
        canvas.addMouseOutHandler(this);
        canvas.addMouseOverHandler(this);

        hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        hp.setStyleName("topSpace");
        vp.add(hp);
        hp.add(okButton = new Button(Locale.LS("OK")));
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        Button cancelButton;
        if (model.name == null) {
            hp.add(cancelButton = new Button(Locale.LS("Cancel")));
            cancelButton.addClickHandler(new ClickHandler() {
                public void onClick(ClickEvent event) {
                    closeDialog();
                }
            });
        }
        okButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                enterPressed();
            }
        });
        this.center();
    }

    void createPinsFromModel() {
        postCount = model.extList.size();
        chip.allocPins(postCount);
        chip.sizeX = model.sizeX;
        chip.sizeY = model.sizeY;
        for (int i = 0; i != postCount; i++) {
            ExtListEntry pin = model.extList.get(i);
            chip.setPin(i, pin.pos, pin.side, pin.name);
            chip.setNodeVoltageDirect(i, 0);
            if (i == selectedPin)
                chip.pins[i].selected = true;
        }
        chip.setPoints();
    }

    public void enterPressed() {
        edit(this::accept);
    }

    /** What the dialog changes is one history step; the layout changes at once, before OK. */
    private final UndoManager.EditStep step = new UndoManager.EditStep();

    private void edit(Runnable change) {
        inDocument(cirSim, document, () -> document.circuitEditor.edit(step, change));
    }

    private void accept() {
        if (modelNameTextBox != null) {
            String name = modelNameTextBox.getText();
            if (name.length() == 0) {
                Window.alert(Locale.LS("Please enter a model name."));
                return;
            }
            if (!shareAs(name))
                return; // the user can type another name
            CustomCompositeElm.lastModelName = name;
        } else if (saveCheck.getState() && !model.isShared() && !shareAs(model.name)) {
            return;
        }
        model.setSaved(saveCheck.getState());
        document.simulator.updateModels();
        cirSim.needAnalyze(); // will get singular matrix if we don't do this
        closeDialog();
    }

    /**
     * [SP_SHM_02_08] Makes the model one of the session's under {@code name}. A model that has the
     * name is replaced only when the user agrees; other open circuits that use it keep it.
     *
     * @return false when the name is a built-in model's or the user keeps the other model
     */
    private boolean shareAs(String name) {
        CircuitModels bound = CircuitModels.bind(document.getModels());
        try {
            return shareInDocument(name);
        } finally {
            CircuitModels.bind(bound);
        }
    }

    private boolean shareInDocument(String name) {
        CustomCompositeModel shared = CustomCompositeModel.sharedEntry(name);
        CustomCompositeModel visible = CustomCompositeModel.findEntry(name);
        if (shared != null && ModelNaming.isReserved(shared)) {
            ModelNaming.refuseBuiltIn(name);
            return false;
        }
        boolean storedCopyGoes = shared != null && shared.isSaved() && !saveCheck.getState();
        if ((shared != null || visible != null && visible != model)
                && !ModelNaming.confirmReplace(name, storedCopyGoes)) {
            return false;
        }
        if (storedCopyGoes)
            shared.setSaved(false);
        document.keepModelInOtherCircuits(ModelSpecCodec.SUBCIRCUIT, name);
        model.share(name);
        return true;
    }

    double scale;

    void drawChip() {
        Graphics g = new Graphics(context);
        Rectangle bbox = chip.getBoundingBox();
        double scalew = context.getCanvas().getWidth() / (double) (bbox.width + bbox.x * 2);
        double scaleh = context.getCanvas().getHeight() / (double) (bbox.height + bbox.y * 2);
        scale = 1 / Math.min(scalew, scaleh);
        context.setFillStyle(cirSim.getBackgroundColor().getHexValue());
        context.setTransform(1, 0, 0, 1, 0, 0);
        context.fillRect(0, 0, context.getCanvas().getWidth(), context.getCanvas().getHeight());
        context.setTransform(1 / scale, 0, 0, 1 / scale, 0, 0);
        chip.setLabel(
                !labelCheck.getValue() ? null : (modelNameTextBox != null) ? modelNameTextBox.getText() : model.name);
        chip.draw(g);
    }

    void adjustChipSize(int dx, int dy) {
        if (dx < 0 || dy < 0) {
            for (int i = 0; i != postCount; i++) {
                Pin p = chip.pins[i];
                if (dx < 0 && (p.side == ChipElm.SIDE_N || p.side == ChipElm.SIDE_S) && p.pos >= chip.sizeX + dx)
                    return;
                if (dy < 0 && (p.side == ChipElm.SIDE_E || p.side == ChipElm.SIDE_W) && p.pos >= chip.sizeY + dy)
                    return;
            }
        }
        if (chip.sizeX + dx < 1 || chip.sizeY + dy < 1)
            return;
        model.sizeX += dx;
        model.sizeY += dy;
        createPinsFromModel();
        drawChip();
    }

    boolean dragging;

    public void onMouseOver(MouseOverEvent event) {
        // TODO Auto-generated method stub

    }

    public void onMouseOut(MouseOutEvent event) {
        // TODO Auto-generated method stub

    }

    public void onMouseUp(MouseUpEvent event) {
        dragging = false;
    }

    int selectedPin;

    public void onMouseMove(MouseMoveEvent event) {
        mouseMoved(event.getX(), event.getY());
    }

    void mouseMoved(int x, int y) {
        if (dragging) {
            if (selectedPin < 0)
                return;
            int pos[] = new int[2];
            if (!chip.getPinPos((int) (x * scale), (int) (y * scale), selectedPin, pos))
                return;
            ExtListEntry p = model.extList.get(selectedPin);
            if (p.pos == pos[0] && p.side == pos[1])
                return;
            edit(() -> {
                int pn = chip.getOverlappingPin(pos[0], pos[1], selectedPin);
                if (pn != -1) {
                    // swap positions with overlapping pin
                    ExtListEntry p2 = model.extList.get(pn);
                    p2.pos = p.pos;
                    p2.side = p.side;
                }
                p.pos = pos[0];
                p.side = pos[1];
            });
            createPinsFromModel();
            drawChip();
        } else {
            int i;
            double bestdist = 20;
            selectedPin = -1;
            for (i = 0; i != postCount; i++) {
                Pin p = chip.pins[i];
                int dx = (int) (x * scale) - p.textloc.x;
                int dy = (int) (y * scale) - p.textloc.y;
                double dist = Math.hypot(dx, dy);
                if (dist < bestdist) {
                    bestdist = dist;
                    selectedPin = i;
                }
                p.selected = false;
            }
            if (selectedPin >= 0)
                chip.pins[selectedPin].selected = true;
            drawChip();
        }
    }

    public void onMouseDown(MouseDownEvent event) {
        mouseMoved(event.getX(), event.getY());
        dragging = true;
    }

    public void show() {
        super.show();
        drawChip();
    }
}
