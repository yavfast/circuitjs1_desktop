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

import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.VerticalPanel;

/**
 * A message of the page with one or two answers. It is a dialog of the page, not of the browser:
 * the page keeps running under it, and a script that drives the page is not held by it.
 * <p>
 * The texts are given translated. Closing the dialog any other way than by its first button —
 * the Escape key, the closing of every dialog — is the second answer, or the first when there
 * is one only.
 */
public class PromptDialog extends Dialog {

    private Runnable whenClosed;

    /**
     * @param first the label of the answer that confirms; {@code onFirst} runs for it
     * @param second the label of the answer that declines, or null for a message with one button
     */
    public PromptDialog(String title, String message, String first, final Runnable onFirst, String second, final Runnable onSecond) {
        super();
        whenClosed = second == null ? onFirst : onSecond;
        setText(title);
        VerticalPanel panel = new VerticalPanel();
        panel.setSpacing(8);
        Label text = new Label(message);
        text.setWidth("360px");
        panel.add(text);
        HorizontalPanel buttons = new HorizontalPanel();
        buttons.setSpacing(4);
        Button firstButton = new Button(first);
        firstButton.addClickHandler(event -> answer(onFirst));
        buttons.add(firstButton);
        if (second != null) {
            Button secondButton = new Button(second);
            secondButton.addClickHandler(event -> answer(onSecond));
            buttons.add(secondButton);
        }
        panel.add(buttons);
        setWidget(panel);
        center();
    }

    /** The Enter key answers nothing: the first answer may discard the user's work. */
    @Override
    public void enterPressed() {
    }

    private void answer(Runnable chosen) {
        whenClosed = chosen;
        closeDialog();
    }

    @Override
    public void closeDialog() {
        Runnable run = whenClosed;
        whenClosed = null; // answered once, however the dialog is closed
        hide();
        if (run != null) {
            run.run();
        }
    }
}
