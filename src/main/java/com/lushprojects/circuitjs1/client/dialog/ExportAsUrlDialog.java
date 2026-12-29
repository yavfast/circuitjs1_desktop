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

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextArea;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.util.Locale;

public class ExportAsUrlDialog extends Dialog {

    VerticalPanel vp;
    static TextArea textArea;

    native String compress(String dump) /*-{
	    return $wnd.LZString.compressToEncodedURIComponent(dump);
	}-*/;

    /**
     * [SP_IEU_02_01] A link that opens the circuit in this program.
     *
     * @param address   what the link starts with, up to its query
     * @param maxLength the longest link the program takes, or 0 when only browsers set a limit
     */
    public ExportAsUrlDialog(String dump, String address, int maxLength) {
        super();
        closeOnEnter = false;
        String link = address + "?ctz=" + compress(dump);
        Button okButton, copyButton;

        Label la1;
        vp = new VerticalPanel();
        setWidget(vp);
        setText(Locale.LS("Export as URL"));
        vp.add(new Label(Locale.LS("URL for this circuit is...")));
        String warning = null;
        if (maxLength == 0 && link.length() > 2000) {
            warning = "Warning: this URL is longer than 2000 characters and may not work in some browsers.";
        } else if (maxLength > 0 && link.length() > maxLength) {
            warning = "Warning: this link is too long, the program will not open it. Save the circuit to a file.";
        }
        if (warning != null) {
            vp.add(la1 = new Label(Locale.LS(warning), true));
            la1.setWidth("300px");
        }
        vp.add(textArea = new TextArea());
        textArea.setWidth("400px");
        textArea.setHeight("300px");
        textArea.setText(link);
//		tb.setMaxLength(s.length());
//		tb.setVisibleLength(s.length());
//		vp.add(la2 = new Label(CirSim.LS("To save this URL select it all (eg click in text and type control-A) and copy to your clipboard (eg control-C) before pasting to a suitable place."), true));
//		la2.setWidth("300px");

        HorizontalPanel hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setStyleName("topSpace");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        hp.add(okButton = new Button(Locale.LS("OK")));
        hp.add(copyButton = new Button(Locale.LS("Copy to Clipboard")));
        vp.add(hp);
        okButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                closeDialog();
            }
        });
        copyButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                textArea.setFocus(true);
                textArea.selectAll();
                copyToClipboard();
                textArea.setSelectionRange(0, 0);
            }
        });
        this.center();
    }

    private static native boolean copyToClipboard() /*-{
	    return $doc.execCommand('copy');
	}-*/;

}
