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

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.google.gwt.user.client.ui.TextArea;

import java.util.Vector;

public class TextElm extends GraphicElm {
    /** With {@code \\n} for a line break. */
    String text;
    Vector<String> lines;
    int size;
    /** Own colour, or null. */
    private String color;
    // final int FLAG_CENTER = 1;
    final int FLAG_BAR = 2;
    final int FLAG_ESCAPE = 4;

    public TextElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        text = "hello";
        lines = new Vector<String>();
        lines.add(text);
        size = 24;
    }

    public TextElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        size = parseInt(st.nextToken());
        text = st.nextToken();
        if ((flags & FLAG_ESCAPE) == 0) {
            // old-style dump before escape/unescape
            while (st.hasMoreTokens())
                text += ' ' + st.nextToken();
            text = text.replaceAll("%2[bB]", "+");
        } else {
            // new-style dump
            text = CustomLogicModel.unescape(text);
            color = readColor(st);
        }
        text = toKept(text);
        split();
    }

    /** The lines of {@link #text}: {@code \\n} begins a new one, a backslash before another character is left out. */
    void split() {
        lines = new Vector<String>();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                c = text.charAt(++i);
                if (c == 'n') {
                    lines.add(sb.toString());
                    sb.setLength(0);
                    continue;
                }
            }
            sb.append(c);
        }
        lines.add(sb.toString());
    }

    /** The text as it is kept: a line break as {@code \\n}, a backslash that nothing follows in its line doubled. */
    private static String toKept(String s) {
        s = s.replace("\r\n", "\n").replace("\r", "\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\\') {
                boolean last = i + 1 == s.length() || s.charAt(i + 1) == '\n';
                sb.append(c).append(last ? c : s.charAt(++i));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** The text for the dialog, with line breaks. */
    private static String toTyped(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 == s.length()) {
                sb.append(c);
            } else if (s.charAt(++i) == 'n') {
                sb.append('\n');
            } else {
                sb.append(c).append(s.charAt(i));
            }
        }
        return sb.toString();
    }

    @Override
    protected int getDumpFlags() {
        // the dump always writes the escaped text
        return super.getDumpFlags() | FLAG_ESCAPE;
    }

    public String dump() {
        flags = getDumpFlags();
        String s = dumpValues(super.dump(), size, CustomLogicModel.escape(text));
        return color == null ? s : s + " " + dumpColor(color);
        // return super.dump() + " " + size + " " + text;
    }

    int getDumpType() {
        return 'x';
    }

    public void drag(int xx, int yy) {
        setEndpoints(xx, yy, xx + 16, yy);
    }

    /**
     * [SP_AGA_03_13] one placement per line (translated), left-aligned from the start point down,
     * with an over-bar when "Draw Bar On Top" is set
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        Font f = new Font("SansSerif", 0, size);
        int h = f.getSize();
        int x = getX();
        int cury = getY();
        for (int i = 0; i != lines.size(); i++) {
            String s = Locale.LS(lines.elementAt(i));
            int sw = (int) out.measureWidth(s, f);
            TextPlacement p = new TextPlacement(s, f, x, cury).widenBbox(x, cury - h, x + sw, cury + 3);
            if ((flags & FLAG_BAR) != 0) {
                int by = cury - h;
                p.overBar(x, x + sw - 1, by);
            }
            out.add(p);
            cury += h + 3;
        }
    }

    public void draw(Graphics g) {
        // Graphics2D g2 = (Graphics2D)g;
        // g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
        // RenderingHints.VALUE_ANTIALIAS_ON);
        g.save();
        g.setColor(needsHighlight() ? selectColor() : color != null ? new Color(color) : elementColor());
        setBbox(getX(), getY(), getX(), getY());
        paintTexts(g).paint(0);
        geom().setX2(geom().getBoundingBox().x + geom().getBoundingBox().width);
        geom().setY2(geom().getBoundingBox().y + geom().getBoundingBox().height);
        g.restore();
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("Text", 0, -1, -1);
            ei.textArea = new TextArea();
            ei.textArea.setVisibleLines(5);
            ei.textArea.setCharacterWidth(40);
            ei.textArea.setText(toTyped(text));
            return ei;
        }
        if (n == 1)
            return new EditInfo("Size", size, 5, 100);
        if (n == 2) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Draw Bar On Top", (flags & FLAG_BAR) != 0);
            return ei;
        }
        return getColorRow(n - 3, color, elementColor());
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0) {
            text = toKept(ei.textArea.getText());
            split();
        }
        if (n == 1)
            size = (int) ei.value;
        if (n == 2) {
            if (ei.checkbox.getState())
                flags |= FLAG_BAR;
            else
                flags &= ~FLAG_BAR;
        }
        if (n >= 3)
            color = readColorRow(n - 3, ei, color, elementColor());
    }

    // boolean isCenteredText() { return (flags & FLAG_CENTER) != 0; }
    public void getInfo(String arr[]) {
        arr[0] = text;
    }

    @Override
    public int getShortcut() {
        return 't';
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);

        if (properties.containsKey("text")) {
            text = toKept(String.valueOf(properties.get("text")));
            split();
        }
        if (properties.containsKey("size")) {
            Object sizeVal = properties.get("size");
            if (sizeVal instanceof Number) {
                size = ((Number) sizeVal).intValue();
            }
        }
        color = getJsonColor(properties, color);
        if (properties.containsKey("draw_bar")) {
            Object drawBar = properties.get("draw_bar");
            if (drawBar instanceof Boolean && (Boolean) drawBar) {
                flags |= FLAG_BAR;
            } else {
                flags &= ~FLAG_BAR;
            }
        }
    }

    @Override
    public String getJsonTypeName() {
        return "Text";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("text", text);
        props.put("size", size);
        props.put("color", color == null ? DEFAULT_COLOR : color);
        props.put("draw_bar", (flags & FLAG_BAR) != 0);
        return props;
    }
}
