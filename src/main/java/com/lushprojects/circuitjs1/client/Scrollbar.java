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
import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.canvas.dom.client.Context2d;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Touch;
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
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.google.gwt.event.dom.client.TouchCancelEvent;
import com.google.gwt.event.dom.client.TouchCancelHandler;
import com.google.gwt.event.dom.client.TouchEndEvent;
import com.google.gwt.event.dom.client.TouchEndHandler;
import com.google.gwt.event.dom.client.TouchMoveEvent;
import com.google.gwt.event.dom.client.TouchMoveHandler;
import com.google.gwt.event.dom.client.TouchStartEvent;
import com.google.gwt.event.dom.client.TouchStartHandler;
import com.google.gwt.user.client.Command;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.element.CircuitElm;


public class Scrollbar extends Composite implements
        ClickHandler, MouseDownHandler, MouseMoveHandler, MouseUpHandler, MouseOutHandler, MouseOverHandler,
        MouseWheelHandler, TouchStartHandler, TouchCancelHandler, TouchEndHandler, TouchMoveHandler {

    public static int HORIZONTAL = 1;
    public static int HMARGIN = 2;
    public static int SCROLLHEIGHT = 14;
    public static int BARWIDTH = 3;
    public static int BARMARGIN = 3;

    private final BaseCirSim cirSim;
    Canvas can;
    VerticalPanel pan;
    Context2d g;
    int min;
    int max;
    int val;
    boolean dragging = false;
    /** Counts the drags of the thumb: tells a drag from the one before. */
    int dragCount;
    boolean enabled = true;
    Command command = null;
    CircuitElm attachedElm = null;
    private Steps stepping = (position, direction) -> position + direction;

    /** Tells where an arrow or a notch of the wheel moves the thumb. */
    interface Steps {
        /** @param direction 1 or -1 */
        int next(int position, int direction);
    }

    void setSteps(Steps steps) {
        stepping = steps;
    }

    public Scrollbar(BaseCirSim cirSim, int orientation, int value, int visible, int minimum, int maximum) {
        this.cirSim = cirSim;
        min = minimum;
        max = maximum;
        val = value;
        pan = new VerticalPanel();
        can = Canvas.createIfSupported();
        can.setHeight("40 px");
        can.setCoordinateSpaceWidth(150);
        can.setCoordinateSpaceHeight(SCROLLHEIGHT);
        pan.add(can);
        g = can.getContext2d();
        can.addClickHandler(this);
        can.addMouseDownHandler(this);
        can.addMouseUpHandler(this);
        can.addMouseMoveHandler(this);
        can.addMouseOutHandler(this);
        can.addMouseOverHandler(this);
        can.addMouseWheelHandler(this);

        // our hack from CirSim doesn't work here so we have to handle touch events explicitly
        can.addTouchStartHandler(this);
        can.addTouchMoveHandler(this);
        can.addTouchEndHandler(this);
        can.addTouchCancelHandler(this);

        this.draw();
        initWidget(pan);
    }

    public Scrollbar(BaseCirSim cirSim, int orientation, int value, int visible, int minimum, int maximum,
                     Command cmd, CircuitElm e) {
        this(cirSim, orientation, value, visible, minimum, maximum);
        this.command = cmd;
        attachedElm = e;
    }

    public Scrollbar(BaseCirSim cirSim, int orientation, int value, int visible, int minimum, int maximum, Command cmd) {
        this(cirSim, orientation, value, visible, minimum, maximum);
        this.command = cmd;
    }

    public void draw() {
        g.clearRect(0, 0, 150, SCROLLHEIGHT); // Clear background for transparency

        if (enabled)
            g.setStrokeStyle("#000000");
        else
            g.setStrokeStyle("lightgrey");
        g.setLineWidth(1.0);

        // Draw triangles for arrows
        g.beginPath();
        g.moveTo(HMARGIN, SCROLLHEIGHT / 2);
        g.lineTo(HMARGIN + 8, 2);
        g.lineTo(HMARGIN + 8, SCROLLHEIGHT - 2);
        g.closePath();
        g.fill();

        g.beginPath();
        g.moveTo(150 - HMARGIN, SCROLLHEIGHT / 2);
        g.lineTo(150 - HMARGIN - 8, 2);
        g.lineTo(150 - HMARGIN - 8, SCROLLHEIGHT - 2);
        g.closePath();
        g.fill();

        if (enabled)
            g.setStrokeStyle("grey");
        g.beginPath();
        g.setLineWidth(5.0);
        g.moveTo(HMARGIN + SCROLLHEIGHT + BARMARGIN, SCROLLHEIGHT / 2);
        g.lineTo(150 - HMARGIN - SCROLLHEIGHT - BARMARGIN, SCROLLHEIGHT / 2);
        g.stroke();
        double p = HMARGIN + SCROLLHEIGHT + BARMARGIN + ((150 - 2 * (HMARGIN + SCROLLHEIGHT + BARMARGIN)) * ((double) (val - min))) / (max - min);
        if (enabled) {
            if (attachedElm != null && attachedElm.needsHighlight())
                g.setStrokeStyle(ColorSettings.get().getSelectColor().getHexValue());
            else
                g.setStrokeStyle("red");
            g.beginPath();
            g.moveTo(HMARGIN + SCROLLHEIGHT + BARMARGIN, SCROLLHEIGHT / 2);
            g.lineTo(p, SCROLLHEIGHT / 2);
            g.stroke();
            g.setStrokeStyle("#000000");
//			g.beginPath();
//			g.moveTo(p, 0);
//			g.lineTo(p, SCROLLHEIGHT);
            g.setLineWidth(2.0);
            g.fillRect(p - 2, 2, 5, SCROLLHEIGHT - 4);
            g.strokeRect(p - 2, 2, 5, SCROLLHEIGHT - 4);
//			g.stroke();
        }


    }

    int calcValueFromPos(int x) {
        int v;
        v = min + (max - min) * (x - HMARGIN - SCROLLHEIGHT - BARMARGIN) / (150 - 2 * (HMARGIN + SCROLLHEIGHT + BARMARGIN));
        if (v < min)
            v = min;
        if (v > max)
            v = max;
        return v;
    }

    public void onMouseDown(MouseDownEvent e) {
//		GWT.log("Down");
        dragging = false;
        e.preventDefault();
        doMouseDown(e.getX(), true);
    }

    void doMouseDown(int x, boolean mouse) {
        if (enabled) {
            if (x < HMARGIN + SCROLLHEIGHT) {
                if (val > min)
                    val = stepping.next(val, -1);
            } else {
                if (x > 150 - HMARGIN - SCROLLHEIGHT) {
                    if (val < max)
                        val = stepping.next(val, 1);
                } else {
                    val = calcValueFromPos(x);
                    dragging = true;
                    dragCount++;

                    // setCapture doesn't work on touch for some reason; touchend/touchmoved events
                    // don't get sent
                    if (mouse)
                        Event.setCapture(can.getElement());
                }
            }
            draw();
            if (command != null)
                command.execute();
        }
    }

    native boolean noButtonsDown(NativeEvent e) /*-{
	    return e.buttons == 0;
	}-*/;

    public void onMouseMove(MouseMoveEvent e) {
//		GWT.log("Move");
        e.preventDefault();

        // we don't always get the mouse up event so make sure the button is still down
        if (dragging && noButtonsDown(e.getNativeEvent())) {
            Event.releaseCapture(can.getElement());
            dragging = false;
            return;
        }
        doMouseMove(e.getX());
    }

    void doMouseMove(int x) {
        if (enabled) {
            if (dragging) {
                val = calcValueFromPos(x);
                draw();
                if (command != null)
                    command.execute();
            }
        }
    }

    public void onMouseUp(MouseUpEvent e) {
//		GWT.log("Up");
        e.preventDefault();
        Event.releaseCapture(can.getElement());
        if (enabled && dragging) {
            val = calcValueFromPos(e.getX());
            dragging = false;
            draw();
            if (command != null)
                command.execute();
        }
    }

    public void onMouseOut(MouseOutEvent e) {
//		GWT.log("Out");
//		e.preventDefault();
        if (dragging)
            return;
        if (enabled && attachedElm != null && attachedElm.isMouseElm())
            cirSim.setMouseElm(null);
    }

    public void onMouseOver(MouseOverEvent e) {

        if (enabled && attachedElm != null)
            cirSim.setMouseElm(attachedElm);
    }

    public void onMouseWheel(MouseWheelEvent e) {
        e.preventDefault();
        if (!enabled) {
            return;
        }
        double steps = CirSim.wheelUnits(e.getNativeEvent()) / 3; // one step for a notch
        wheelRest = steps * wheelRest < 0 ? steps : wheelRest + steps;
        int whole = (int) (wheelRest + Math.copySign(1e-9, wheelRest));
        if (whole != 0) {
            wheelRest -= whole;
            int position = val;
            for (int i = 0; i < Math.abs(whole) && position >= min && position <= max; i++) {
                position = stepping.next(position, whole > 0 ? 1 : -1);
            }
            setValue(position);
        }
    }

    /** The part of a step the wheel was turned by so far (a touchpad). */
    private double wheelRest;

    public void onClick(ClickEvent e) {
//		GWT.log("Click");
        e.preventDefault();
//		if (e.getX()<HMARGIN+SCROLLHEIGHT ) {
//			if (val>min)
//				val--;
//		}
//		else {
//			if (e.getX()>CirSim.VERTICALPANELWIDTH-HMARGIN-SCROLLHEIGHT ) {
//				if (val<max)
//					val++;
//			}
//			else {
//				val=calcValueFromPos(e.getX());			}
//		}
//		draw();

    }

    public int getValue() {
        return val;
    }

    /** Moves the thumb like {@link #setValue} but does not run the bar's command. */
    public void setValueWithoutCommand(int i) {
        if (i < min) {
            i = min;
        } else if (i > max) {
            i = max;
        }
        val = i;
        draw();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setValue(int i) {
        if (i < min) {
            i = min;
        } else if (i > max) {
            i = max;
        }
        val = i;
        draw();
        if (command != null) {
            command.execute();
        }
    }

    public void enable() {
        enabled = true;
        draw();
    }

    public void disable() {
        enabled = false;
        dragging = false;
        draw();
    }

    public void onTouchMove(TouchMoveEvent e) {
//	    GWT.log("touchmove");
        e.preventDefault();
        Touch t = e.getTouches().get(0);
        doMouseMove(t.getRelativeX(getElement()));
    }

    public void onTouchEnd(TouchEndEvent event) {
//	    GWT.log("touchend");;
        event.preventDefault();
        if (enabled && dragging) {
            dragging = false;
            draw();
            if (command != null)
                command.execute();
        }
    }

    public void onTouchCancel(TouchCancelEvent event) {
//	    GWT.log("touchcancel");;
        event.preventDefault();
        dragging = false;
    }

    public void onTouchStart(TouchStartEvent event) {
//	    GWT.log("touchstart");
        event.preventDefault();
        dragging = false;
        Touch t = event.getTouches().get(0);
        doMouseDown(t.getRelativeX(getElement()), false);
    }

}
