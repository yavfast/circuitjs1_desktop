package com.lushprojects.circuitjs1.client;

/**
 * [SP_PLT_02_09] Makes this copy of the program open the {@code circuitjs1://} links of the
 * desktop, and gives them back. Linux only: a desktop entry in the user's applications folder and
 * {@code xdg-mime}.
 */
final class LinkHandler {

    interface Callback {
        /** @param error null when it is done */
        void onDone(String error);
    }

    private LinkHandler() {
    }

    /** @return whether this program can take over the links (the Linux desktop application) */
    static native boolean isSupported() /*-{
        return @com.lushprojects.circuitjs1.client.LinkHandler::entry()() != null;
    }-*/;

    /** @return whether the links belong to this copy of the program */
    static native boolean isOn() /*-{
        var entry = @com.lushprojects.circuitjs1.client.LinkHandler::entry()();
        try {
            return entry != null && entry.fs.readFileSync(entry.path, 'utf8') === entry.text;
        } catch (e) {
            return false; // no entry
        }
    }-*/;

    static native void turnOn(Callback callback) /*-{
        var entry = @com.lushprojects.circuitjs1.client.LinkHandler::entry()();
        var done = $entry(function(error) {
            callback.@com.lushprojects.circuitjs1.client.LinkHandler.Callback::onDone(Ljava/lang/String;)(error);
        });
        try {
            entry.fs.mkdirSync(entry.folder, { recursive: true });
            entry.fs.writeFileSync(entry.path, entry.text);
        } catch (e) {
            done(String(e.message));
            return;
        }
        $wnd.nw.require('child_process').execFile('xdg-mime',
            ['default', entry.name, 'x-scheme-handler/circuitjs1'], { timeout: 15000 }, function(error) {
                if (error) {
                    @com.lushprojects.circuitjs1.client.LinkHandler::turnOff()();
                }
                done(error ? String(error.message) : null);
            });
    }-*/;

    /** @return null, or why the entry could not be removed */
    static native String turnOff() /*-{
        var entry = @com.lushprojects.circuitjs1.client.LinkHandler::entry()();
        try {
            entry.fs.unlinkSync(entry.path);
        } catch (e) {
            if (e.code !== 'ENOENT') return String(e.message);
        }
        return null;
    }-*/;

    /**
     * The desktop entry of this copy: {fs, folder, name, path, text}; null when the program is not
     * the Linux application or runs without its script (development mode).
     */
    private static native com.google.gwt.core.client.JavaScriptObject entry() /*-{
        if (!@com.lushprojects.circuitjs1.client.DesktopOpen::isDesktop()() || !$wnd.nw.require) return null;
        var process = $wnd.nw.process || $wnd.process;
        if (!process || process.platform !== 'linux') return null;
        var fs = $wnd.nw.require('fs'), path = $wnd.nw.require('path'), os = $wnd.nw.require('os');
        var packaged = path.join(path.dirname(process.execPath), 'package.nw');
        var isPackaged = fs.existsSync(packaged);
        var application = isPackaged ? packaged : process.cwd();
        var script = path.join(application, 'scripts', 'open-link.sh');
        if (!fs.existsSync(script)) return null;
        // Desktop Entry Specification: an argument in double quotes, then the escapes of a string value.
        // Quotes only where they are needed: xdg-open without a desktop environment does not read them
        var quote = function(s) {
            s = s.replace(/%/g, '%%');
            if (!/[\s"'\\><~|&;$*?#()`]/.test(s)) return s;
            return '"' + s.replace(/(["`$\\])/g, '\\$1').replace(/\\/g, '\\\\') + '"';
        };
        var program = [script, process.execPath].concat(isPackaged ? [] : [application]);
        var data = process.env.XDG_DATA_HOME || path.join(os.homedir(), '.local', 'share');
        var folder = path.join(data, 'applications');
        var name = 'circuitjs1-desktop.desktop';
        return { fs: fs, folder: folder, name: name, path: path.join(folder, name), text: [
            '[Desktop Entry]',
            'Type=Application',
            'Version=1.5',
            'Name=CircuitJS1',
            'Comment=Electronic circuit simulator',
            'Icon=' + path.join(application, 'icon.png').replace(/\\/g, '\\\\'),
            'Exec=sh ' + program.map(quote).join(' ') + ' %u',
            'Terminal=false',
            'Categories=Education;Electronics;',
            'MimeType=x-scheme-handler/circuitjs1;',
            ''
        ].join('\n') };
    }-*/;
}
