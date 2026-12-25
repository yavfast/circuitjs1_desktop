package com.lushprojects.circuitjs1.client.dialog;

import com.google.gwt.core.client.Scheduler;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Grid;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.util.Locale;

/**
 * [SP_EDI_02_12] Asks how many copies of the selection to make and how far apart. It stays open and says
 * why when they cannot be made. Opened through {@code DialogManager.showDuplicateDialog()}.
 */
public class DuplicateDialog extends Dialog {

    /** Makes the copies. */
    public interface Copier {
        /**
         * @param dx from one copy to the next, in cells of the grid
         * @param dy the same downwards
         * @param countLabels true when the last number in the text of a label goes up by one with each copy
         * @return null when the copies were made, else the reason as a {@code Locale} key
         */
        String copy(int count, int dx, int dy, boolean countLabels);
    }

    private final Copier copier;
    private final TextBox countBox = new TextBox();
    private final TextBox xBox = new TextBox();
    private final TextBox yBox = new TextBox();
    private final CheckBox labelsBox = new CheckBox(Locale.LS("Count up the numbers in labels"));
    private final Label messageLabel = new Label();

    /** @param dy the step downwards to start with, in cells */
    public DuplicateDialog(int dy, Copier copier) {
        super();
        this.copier = copier;
        closeOnEnter = false;
        setText(Locale.LS("Duplicate Multiple"));

        VerticalPanel vp = new VerticalPanel();
        setWidget(vp);
        Grid grid = new Grid(3, 2);
        addRow(grid, 0, "Number of copies", countBox, "duplicateCount", 1);
        addRow(grid, 1, "Step to the right (grid cells)", xBox, "duplicateX", 0);
        addRow(grid, 2, "Step down (grid cells)", yBox, "duplicateY", dy);
        vp.add(grid);
        labelsBox.setValue(true);
        labelsBox.getElement().setId("duplicateLabels");
        vp.add(labelsBox);
        messageLabel.setWordWrap(true);
        messageLabel.setWidth("260px");
        messageLabel.getElement().setId("duplicateMessage");
        vp.add(messageLabel);

        HorizontalPanel hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setStyleName("topSpace");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        Button okButton = new Button(Locale.LS("OK"));
        okButton.addClickHandler(event -> apply());
        hp.add(okButton);
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        Button cancelButton = new Button(Locale.LS("Cancel"));
        cancelButton.addClickHandler(event -> closeDialog());
        hp.add(cancelButton);
        vp.add(hp);
    }

    private static void addRow(Grid grid, int row, String label, TextBox box, String id, int value) {
        grid.setWidget(row, 0, new Label(Locale.LS(label)));
        box.setText(String.valueOf(value));
        box.setVisibleLength(6);
        box.getElement().setId(id);
        grid.setWidget(row, 1, box);
    }

    @Override
    protected String getOptionPrefix() {
        return "duplicate";
    }

    @Override
    public void show() {
        super.show();
        Scheduler.get().scheduleDeferred(() -> {
            countBox.setFocus(true);
            countBox.selectAll();
        });
    }

    @Override
    public void enterPressed() {
        apply();
    }

    @Override
    boolean apply() {
        String message;
        try {
            message = copier.copy(Integer.parseInt(countBox.getText().trim()), Integer.parseInt(xBox.getText().trim()),
                    Integer.parseInt(yBox.getText().trim()), labelsBox.getValue());
        } catch (NumberFormatException e) {
            message = "Enter whole numbers.";
        }
        if (message == null) {
            closeDialog();
        } else {
            messageLabel.setText(Locale.LS(message));
        }
        return message == null;
    }
}
