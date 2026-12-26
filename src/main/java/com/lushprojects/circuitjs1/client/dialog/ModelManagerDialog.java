package com.lushprojects.circuitjs1.client.dialog;

import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.ScrollPanel;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.CatalogueModel;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.ModelTiers;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.List;

/**
 * [SP_SHM_02_09] The model manager: the user's models of all kinds that the circuit sees, who uses
 * them and how long they live; edits and deletes them.
 */
public class ModelManagerDialog extends Dialog {

    private static final String[] KIND_NAMES = { "Diode", "Transistor", "Custom Logic", "Subcircuit" };

    private final CirSim cirSim;
    private final CircuitDocument document;
    private final ModelTiers tiers;
    private final FlexTable table = new FlexTable();
    private final Label empty = new Label(Locale.LS("There are no models of your own yet."));

    public ModelManagerDialog(CirSim cirSim) {
        this.cirSim = cirSim;
        document = cirSim.getActiveDocument();
        tiers = new ModelTiers(document);
        setText(Locale.LS("Models"));
        setGlassEnabled(true);

        VerticalPanel panel = new VerticalPanel();
        panel.setSpacing(5);
        table.setStyleName("modelTable");
        ScrollPanel scroll = new ScrollPanel(table);
        scroll.setStyleName("modelList");
        panel.add(empty);
        panel.add(scroll);
        panel.add(new Button(Locale.LS("Close"), (com.google.gwt.event.dom.client.ClickHandler) e -> closeDialog()));
        setWidget(panel);
        refresh();
        center();
    }

    @Override
    protected String getOptionPrefix() {
        return "ModelManagerDialog";
    }

    private void refresh() {
        inDocument(cirSim, document, this::fill);
    }

    private void fill() {
        tiers.refresh();
        table.removeAllRows();
        String[] heads = { "Name", "Type", "Used", "Available In" };
        for (int i = 0; i != heads.length; i++) {
            table.setText(0, i, Locale.LS(heads[i]));
        }
        table.getRowFormatter().setStyleName(0, "modelTableHead");
        for (int k = 0; k != ModelSpecCodec.KINDS.length; k++) {
            for (CatalogueModel model : tiers.list(ModelSpecCodec.KINDS[k])) {
                addRow(ModelSpecCodec.KINDS[k], KIND_NAMES[k], model);
            }
        }
        boolean none = table.getRowCount() == 1;
        empty.setVisible(none);
        table.setVisible(!none);
    }

    private void addRow(String kind, String kindName, CatalogueModel model) {
        int row = table.getRowCount();
        int users = tiers.countUsers(model);
        String subcircuit = tiers.subcircuitWith(model);
        table.setText(row, 0, model.getCatalogueName());
        table.setText(row, 1, Locale.LS(kindName));
        table.setText(row, 2, users == 0 ? "" : "" + users);
        table.setWidget(row, 3, placeChoice(kind, model));

        Button edit = new Button(Locale.LS("Edit..."));
        edit.setEnabled(!(model instanceof DiodeModel && ((DiodeModel) model).readOnly));
        edit.addClickHandler(e -> inDocument(cirSim, document,
                () -> document.getDialogManager().editModel(model, document, this::refresh)));
        table.setWidget(row, 4, edit);

        Button delete = new Button(Locale.LS("Delete"));
        delete.setEnabled(users == 0 && subcircuit == null);
        if (users != 0) {
            delete.setTitle(Locale.LS("Elements of this circuit use the model."));
        } else if (subcircuit != null) {
            delete.setTitle(Locale.LS("This model is used in the subcircuit") + " " + subcircuit + ".");
        }
        delete.addClickHandler(e -> inDocument(cirSim, document, () -> {
            if (Window.confirm(Locale.LS("Delete the model") + " " + model.getCatalogueName() + "?")) {
                tiers.delete(kind, model);
                fill();
            }
        }));
        table.setWidget(row, 5, delete);
    }

    private ListBox placeChoice(String kind, CatalogueModel model) {
        ListBox choice = new ListBox();
        choice.addItem(Locale.LS("This circuit only"));
        choice.addItem(Locale.LS("All open circuits"));
        choice.addItem(Locale.LS("All circuits, kept after closing"));
        choice.setSelectedIndex(tiers.placeOf(kind, model).ordinal());
        choice.addChangeHandler(e -> inDocument(cirSim, document, () -> {
            tiers.move(kind, model, ModelTiers.Place.values()[choice.getSelectedIndex()]);
            fill();
        }));
        return choice;
    }
}
