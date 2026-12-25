package com.lushprojects.circuitjs1.client;

import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.user.client.Window;

/**
 * [SP_MEN_02_02] Codes and names of the keys a shortcut can have. A code is one char: the character
 * itself for a key that types one (32..126), else {@code BASE + key code + modifiers << 8}, as in
 * Falstad's program: F1-F12, Home and other keys that type nothing, and combinations with Ctrl, Alt
 * or Meta.
 */
public final class KeyNames {

    private static final int BASE = 300;
    private static final int SHIFT = 1 << 8;
    private static final int CTRL = 1 << 9;
    private static final int ALT = 1 << 10;
    private static final int META = 1 << 11;

    /** Key codes of the characters {@link #SIGNS}, in their order. */
    private static final int[] SIGN_KEYS = { 186, 187, 188, 189, 190, 191, 192, 219, 220, 221, 222 };
    private static final String SIGNS = ";=,-./`[\\]'";
    /** The end of the Latin letters with accents. */
    private static final char FIRST_NOT_LATIN = 0x250;
    /** Letters that the program itself uses with Ctrl. */
    private static final String CTRL_LETTERS = "CXVZYDAPNTSO";

    private static final boolean MAC = Window.Navigator.getPlatform().toLowerCase().contains("mac");

    private KeyNames() {
    }

    /**
     * @return the shortcut code of a key press that types no character, or -1: a character, a
     *         modifier alone, or a key that cannot be a shortcut
     */
    public static int codeOf(int keyCode, boolean shift, boolean ctrl, boolean alt, boolean meta) {
        boolean modified = ctrl || alt || meta;
        if (nameOfSilentKey(keyCode) == null && !(modified && nameOfTypingKey(keyCode) != null))
            return -1;
        return BASE + keyCode + (shift ? SHIFT : 0) + (ctrl ? CTRL : 0) + (alt ? ALT : 0) + (meta ? META : 0);
    }

    /** @return true when the program itself uses the combination: it cannot be given to an element */
    public static boolean isReserved(int code) {
        int modifiers = code - BASE & ~0xff;
        int letter = code - BASE & 0xff;
        if (code < BASE)
            return false;
        if (modifiers == (CTRL | SHIFT) || modifiers == (META | SHIFT))
            return letter == 'T';
        return (modifiers == CTRL || modifiers == META) && CTRL_LETTERS.indexOf((char) letter) >= 0;
    }

    /** @return the name to show for a shortcut (one char, or empty): "r", "Space", "Ctrl-Shift-F3" */
    public static String displayText(String shortcut) {
        if (shortcut.length() != 1)
            return shortcut;
        int code = shortcut.charAt(0);
        if (code == ' ')
            return "Space";
        if (code < BASE)
            return shortcut;
        code -= BASE;
        int keyCode = code & 0xff;
        String name = nameOfSilentKey(keyCode);
        if (name == null)
            name = nameOfTypingKey(keyCode);
        return ((code & CTRL) != 0 ? "Ctrl-" : "") + ((code & ALT) != 0 ? (MAC ? "Opt-" : "Alt-") : "") +
                ((code & META) != 0 ? (MAC ? "Cmd-" : "Win-") : "") + ((code & SHIFT) != 0 ? "Shift-" : "") +
                (name == null ? "Key" + keyCode : name);
    }

    /**
     * @param typed   the character a key typed
     * @param keyCode the code of the key
     * @return the same character, or the Latin letter of the key when a layout of another alphabet
     *         typed its own letter; an accented Latin letter (Polish AltGr+C) stays what it is
     */
    public static char latin(char typed, int keyCode) {
        if (typed < FIRST_NOT_LATIN || keyCode < 'A' || keyCode > 'Z')
            return typed;
        String s = String.valueOf(typed);
        return (char) (s.equals(s.toLowerCase()) ? keyCode + 'a' - 'A' : keyCode);
    }

    private static String nameOfSilentKey(int keyCode) {
        if (keyCode >= KeyCodes.KEY_F1 && keyCode <= KeyCodes.KEY_F12)
            return "F" + (keyCode - KeyCodes.KEY_F1 + 1);
        switch (keyCode) {
            case KeyCodes.KEY_HOME:
                return "Home";
            case KeyCodes.KEY_END:
                return "End";
            case KeyCodes.KEY_PAGEUP:
                return "Page Up";
            case KeyCodes.KEY_PAGEDOWN:
                return "Page Down";
            case KeyCodes.KEY_INSERT:
                return "Insert";
            default:
                return null;
        }
    }

    private static String nameOfTypingKey(int keyCode) {
        if ((keyCode >= 'A' && keyCode <= 'Z') || (keyCode >= '0' && keyCode <= '9'))
            return String.valueOf((char) keyCode);
        for (int i = 0; i != SIGN_KEYS.length; i++) {
            if (SIGN_KEYS[i] == keyCode)
                return SIGNS.substring(i, i + 1);
        }
        return null;
    }
}
