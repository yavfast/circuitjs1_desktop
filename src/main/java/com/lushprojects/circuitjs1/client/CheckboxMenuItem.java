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
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
import com.google.gwt.user.client.Command;
import com.google.gwt.user.client.ui.MenuItem;

public class CheckboxMenuItem extends MenuItem implements Command {
	private final BaseCirSim cirSim;
	private boolean on=false;
	private String name="";
	private String shortcut="";
	private Command extcmd=null;
	/** The markup last written; no initializer — the superclass constructor writes the first one. */
	private String shownHtml;
	static String checkBoxHtml="<div style=\"display:inline-block;width:15px;\">";

	public String getName() { return name; }
	public String getShortcut() { return shortcut; }
	
	public CheckboxMenuItem(BaseCirSim cirSim, String s){
		super(s, (Command)null);
		this.cirSim = cirSim;
		super.setScheduledCommand(this);
		name=s;
		setState(false);
	}
	
	public CheckboxMenuItem(BaseCirSim cirSim, String s, Command cmd){
		super(s, (Command)null);
		this.cirSim = cirSim;
		super.setScheduledCommand(this);
		extcmd=cmd;
		name=s;
		setState(false);
	}
	
	public CheckboxMenuItem(BaseCirSim cirSim, String s, String c, Command cmd){
		this(cirSim, s, cmd);
		shortcut=c;
	}
	
	public CheckboxMenuItem(BaseCirSim cirSim, String s, String c){
		this(cirSim, s);
		shortcut=c;
	}
	
	public void setShortcut(String s) {
		shortcut=s;
	}
	
	public void execute() {
		setState(!on);
		if (extcmd!=null) {
		    extcmd.execute();
		    if (cirSim != null) {
		        cirSim.repaint();
		    }
		}
      }

	public void setTitle(String s) {
	    	name = s;
	}
	
	@JsMethod // kept on the object for the live tests [SP_PLT_02_07]
	public void setState(boolean newstate) {
		on = newstate;
		// [SP_MEN_02_07] the name may come from a circuit
		String text = SafeHtmlUtils.htmlEscape(name);
		String s;
        if (on)
 //       	super.setHTML("&#10004;&nbsp;"+name);
        	s = checkBoxHtml+"&#10004;</div>"+text;
        else
//        	super.setHTML("&emsp;&nbsp;"+name);
        	s = checkBoxHtml+"&nbsp;</div>"+text;
        String key = KeyNames.displayText(shortcut);
        if (!key.isEmpty())
        	if (key.length()==1) {
        	    s = s + "<div style=\"display:inline-block;width:20px;right:10px;text-align:center;position:absolute;\">"+SafeHtmlUtils.htmlEscape(key)+"</div>";
        	} else {
        	    // add some space so menu text doesn't overlap shortcut
        	    s = s+ "<span style=\"display:inline-block; width: 60px;\"></span>";
        	    s = s + "<div style=\"display:inline-block;right:10px;text-align:right;position:absolute;\">"+SafeHtmlUtils.htmlEscape(key)+"</div>";
        	}
        // [SP_AGA_03_08] the bind of a document writes every option widget; an equal markup is not written again
        if (s.equals(shownHtml))
            return;
        setHTML(s);
	}

	@Override
	public void setHTML(String html) {
	    shownHtml = html;
	    super.setHTML(html);
	}

	@Override
	public void setText(String text) {
	    shownHtml = null;
	    super.setText(text);
	}
	
	@JsMethod // kept on the object for the live tests [SP_PLT_02_07]
	public boolean getState(){
		return on;
	}

}
