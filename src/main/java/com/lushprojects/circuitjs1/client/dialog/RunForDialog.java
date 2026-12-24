package com.lushprojects.circuitjs1.client.dialog;

import com.google.gwt.core.client.Scheduler;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.UnitValues;

/**
 * [SP_APC_02_09] Asks for the simulated time of a "Run for" and starts it. The dialog closes when
 * the run started; otherwise it stays open and says why. Opened through
 * {@code DialogManager.showRunForDialog()}.
 */
public class RunForDialog extends Dialog {

    /** Starts the run. */
    public interface Starter {
        /**
         * @param text the accepted text, to offer it again next time
         * @param span the simulated time it means (s), greater than 0
         * @return null when the run started, else the reason as a {@code Locale} key
         */
        String start(String text, double span);
    }

    private final Starter starter;
    private final TextBox spanBox = new TextBox();
    private final Label messageLabel = new Label();
    /** True while the keyboard focus is in the text field (Enter on a focused button is a click). */
    private boolean spanFocused;

    /** @param lastSpan the text to start with */
    public RunForDialog(String lastSpan, Starter starter) {
        super();
        this.starter = starter;
        closeOnEnter = false;
        setText(Locale.LS("Run for"));

        VerticalPanel vp = new VerticalPanel();
        setWidget(vp);
        vp.add(new Label(Locale.LS("Simulated time (e.g. 100 ms):")));
        spanBox.setText(lastSpan);
        spanBox.setVisibleLength(20);
        spanBox.getElement().setId("runForSpan");
        spanBox.addFocusHandler(event -> spanFocused = true);
        spanBox.addBlurHandler(event -> spanFocused = false);
        vp.add(spanBox);
        messageLabel.setWordWrap(true);
        messageLabel.setWidth("260px");
        messageLabel.getElement().setId("runForMessage");
        vp.add(messageLabel);

        HorizontalPanel hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setStyleName("topSpace");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        Button runButton = new Button(Locale.LS("Run"));
        runButton.addClickHandler(event -> apply());
        hp.add(runButton);
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        Button cancelButton = new Button(Locale.LS("Cancel"));
        cancelButton.addClickHandler(event -> closeDialog());
        hp.add(cancelButton);
        vp.add(hp);
    }

    @Override
    protected String getOptionPrefix() {
        return "run.for";
    }

    @Override
    public void show() {
        super.show();
        Scheduler.get().scheduleDeferred(() -> {
            spanBox.setFocus(true);
            spanBox.selectAll();
        });
    }

    @Override
    public void enterPressed() {
        if (spanFocused) {
            apply();
        }
    }

    @Override
    boolean apply() {
        String text = spanBox.getText().trim();
        Double span = UnitValues.parse(text, "s");
        String message = span == null || span <= 0 ? "Enter a time greater than 0, e.g. 100 ms." : starter.start(text, span);
        if (message == null) {
            closeDialog();
        } else {
            messageLabel.setText(Locale.LS(message));
        }
        return message == null;
    }
}
