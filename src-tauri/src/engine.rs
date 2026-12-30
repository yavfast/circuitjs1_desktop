//! The engine that draws the page: its version against the floor ([SP_DSH_02_09]) and the one
//! setting of it the core changes ([SP_DSH_02_07], "A hidden window").

/// [SP_DSH_01_09] `ENGINE_FLOOR`: the oldest WebKitGTK the page is run on.
pub const ENGINE_FLOOR: (u32, u32) = (2, 54);

/// The engine feature that slows the timers of a page whose window is hidden ([SP_DSH_DEC_06]).
pub const TIMER_SLOWING_FEATURE: &str = "HiddenPageDOMTimerThrottling";

#[cfg(target_os = "linux")]
pub const ENGINE_NAME: &str = "WebKitGTK";
#[cfg(not(target_os = "linux"))]
pub const ENGINE_NAME: &str = "WebView";

/// The version of the engine found on this system; empty when it cannot be read.
pub fn found() -> String {
    // a debug build lets a test of the shell layer name the version it wants refused
    #[cfg(debug_assertions)]
    if let Ok(version) = std::env::var("CIRCUITJS_SHELL_TEST_ENGINE") {
        return version;
    }
    tauri::webview_version().unwrap_or_default()
}

fn major_minor(version: &str) -> Option<(u32, u32)> {
    let mut parts = version.trim().split('.');
    let major = parts.next()?.parse().ok()?;
    let minor = parts.next()?.parse().ok()?;
    Some((major, minor))
}

/// [SP_DSH_02_09] "Older engine": the message of the refusal for a version below the floor.
/// A version that cannot be read is not refused: nothing is known against it.
pub fn check(found: &str) -> Result<(), String> {
    match major_minor(found) {
        Some(version) if version < ENGINE_FLOOR => Err(format!(
            "This program needs {name} {major}.{minor} or newer to draw its page; this system has {name} {found}.\n\n\
             Update the system package of the engine — webkit2gtk-4.1 (libwebkit2gtk-4.1-0 on Debian and Ubuntu, \
             webkit2gtk4.1 on Fedora) — and start the program again.",
            name = ENGINE_NAME,
            major = ENGINE_FLOOR.0,
            minor = ENGINE_FLOOR.1,
            found = found.trim(),
        )),
        _ => Ok(()),
    }
}

/// The place of a feature in the engine's list of features, by its name.
pub fn feature_index<S: AsRef<str>>(features: &[S], name: &str) -> Option<usize> {
    features.iter().position(|f| f.as_ref() == name)
}

/// The log line for an engine that does not offer the switch; the window opens all the same.
pub fn missing_switch_line(feature_count: usize) -> String {
    format!(
        "the engine does not offer the switch {TIMER_SLOWING_FEATURE} (it lists {feature_count} features): \
         the page of a hidden window may run slowly"
    )
}

/// [SP_DSH_02_07] Switches off, for one window, the engine's slowing of timers in a hidden page.
/// The Rust binding of the engine leaves these functions out, so they are declared here; they
/// exist since WebKitGTK 2.42. An engine older than that does not get as far as the engine check:
/// the system's loader refuses the program for the missing functions ([SP_DSH_02_09] "Missing
/// engine" names who tells the user then).
#[cfg(target_os = "linux")]
pub fn switch_off_timer_slowing(window: &tauri::WebviewWindow) {
    use glib::object::ObjectType;
    use std::ffi::{c_char, c_void, CStr};
    use webkit2gtk::WebViewExt;

    extern "C" {
        fn webkit_settings_get_all_features() -> *mut c_void;
        fn webkit_feature_list_get_length(list: *mut c_void) -> usize;
        fn webkit_feature_list_get(list: *mut c_void, index: usize) -> *mut c_void;
        fn webkit_feature_get_identifier(feature: *mut c_void) -> *const c_char;
        fn webkit_settings_set_feature_enabled(settings: *mut c_void, feature: *mut c_void, enabled: i32);
        fn webkit_feature_list_unref(list: *mut c_void);
    }

    static MISSING: std::sync::Once = std::sync::Once::new();

    let result = window.with_webview(|webview| {
        let Some(settings) = WebViewExt::settings(&webview.inner()) else {
            MISSING.call_once(|| crate::logs::warn("the engine gave no settings of a window: its timer slowing stays on"));
            return;
        };
        // SAFETY: the list is owned here from get_all_features to unref; a feature of the list
        // and its identifier live as long as the list; the settings object is alive in this call.
        unsafe {
            let list = webkit_settings_get_all_features();
            if list.is_null() {
                MISSING.call_once(|| crate::logs::warn(&missing_switch_line(0)));
                return;
            }
            let count = webkit_feature_list_get_length(list);
            let names: Vec<String> = (0..count)
                .map(|i| CStr::from_ptr(webkit_feature_get_identifier(webkit_feature_list_get(list, i))).to_string_lossy().into_owned())
                .collect();
            match feature_index(&names, TIMER_SLOWING_FEATURE) {
                Some(i) => webkit_settings_set_feature_enabled(settings.as_ptr() as *mut c_void, webkit_feature_list_get(list, i), 0),
                None => MISSING.call_once(|| crate::logs::warn(&missing_switch_line(count))),
            }
            webkit_feature_list_unref(list);
        }
    });
    if let Err(e) = result {
        crate::logs::warn(&format!("the engine's settings of window {} were not reached: {e}", window.label()));
    }
}

#[cfg(not(target_os = "linux"))]
pub fn switch_off_timer_slowing(_window: &tauri::WebviewWindow) {
    // measured for WebKitGTK only; the other engines are measured with their builds (PL_DSH backlog)
}

/// [SP_DSH_02_09] "Drawing without a GPU": whether a renderer of this name draws in software.
pub fn is_software(renderer: &str) -> bool {
    let name = renderer.to_lowercase();
    ["llvmpipe", "softpipe", "swiftshader", "swrast", "software"].iter().any(|mark| name.contains(mark))
}

/// [SP_DSH_02_09] The name of the system's renderer when it draws in software, else `None`:
/// the page cannot tell — the engine gives every page the same renderer name. Read through a
/// drawing context of the window's own toolkit; when none can be made, nothing is known.
#[cfg(target_os = "linux")]
pub fn software_renderer(window: &tauri::WebviewWindow) -> Option<String> {
    use gtk::prelude::WidgetExt;

    let context = window.gtk_window().ok()?.window()?.create_gl_context().ok()?;
    context.realize().ok()?;
    context.make_current();
    if gdk::GLContext::current().as_ref() != Some(&context) {
        // the context did not become the current one: there is nothing to ask
        return None;
    }
    // SAFETY: the context made above is the current one of this thread for the call; the text
    // the library returns is copied before the context is released.
    let name = unsafe { renderer_name() };
    gdk::GLContext::clear_current();
    name.filter(|name| is_software(name))
}

#[cfg(not(target_os = "linux"))]
pub fn software_renderer(_window: &tauri::WebviewWindow) -> Option<String> {
    None
}

/// The renderer of the current drawing context, asked through the library the toolkit itself
/// draws with; it is looked up at run time, so the program does not need it to start.
#[cfg(target_os = "linux")]
unsafe fn renderer_name() -> Option<String> {
    const GL_RENDERER: u32 = 0x1F01;
    type GetString = unsafe extern "C" fn(u32) -> *const std::ffi::c_char;

    let library = libc::dlopen(c"libepoxy.so.0".as_ptr(), libc::RTLD_LAZY);
    if library.is_null() {
        return None;
    }
    // the library exports its calls as variables that hold the function
    let variable = libc::dlsym(library, c"epoxy_glGetString".as_ptr()) as *const Option<GetString>;
    if variable.is_null() {
        return None;
    }
    let text = (*variable)?(GL_RENDERER);
    if text.is_null() {
        return None;
    }
    Some(std::ffi::CStr::from_ptr(text).to_string_lossy().into_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    // SP_DSH_05_01 "engine check | older engine"
    #[test]
    fn a_version_below_the_floor_is_refused_with_what_to_do() {
        let message = check("2.48.3").unwrap_err();
        assert!(message.contains("2.48.3"), "names the version found: {message}");
        assert!(message.contains("2.54"), "names the version needed: {message}");
        assert!(message.contains("webkit2gtk-4.1"), "names the system package: {message}");
        // numbers are compared, not text: 2.9 is older than 2.54
        assert!(check("2.9.9").is_err());
        assert!(check("1.99.0").is_err());
    }

    #[test]
    fn the_floor_and_newer_versions_pass() {
        for version in ["2.54.0", "2.54.5", "2.56", "3.0.1", " 2.54.5\n"] {
            assert_eq!(check(version), Ok(()), "{version}");
        }
    }

    #[test]
    fn a_version_that_cannot_be_read_is_not_refused() {
        for version in ["", "unknown", "2"] {
            assert_eq!(check(version), Ok(()), "{version:?}");
        }
    }

    // SP_DSH_05_01 "a hidden window | the engine does not offer the switch"
    #[test]
    fn an_engine_without_the_switch_gets_one_log_line() {
        let features = ["DOMTimersThrottling", "PageVisibilityBasedProcessSuppression"];
        assert_eq!(feature_index(&features, TIMER_SLOWING_FEATURE), None);
        let line = missing_switch_line(features.len());
        assert!(line.contains(TIMER_SLOWING_FEATURE) && line.contains("2 features"), "{line}");
        let features = ["DOMTimersThrottling", TIMER_SLOWING_FEATURE];
        assert_eq!(feature_index(&features, TIMER_SLOWING_FEATURE), Some(1));
    }

    // SP_DSH_02_09 "Drawing without a GPU"
    #[test]
    fn a_software_renderer_is_told_from_a_device() {
        for name in ["llvmpipe (LLVM 19.1.7, 256 bits)", "softpipe", "Google SwiftShader", "Software Rasterizer"] {
            assert!(is_software(name), "{name}");
        }
        for name in ["Mesa Intel(R) HD Graphics 520 (SKL GT2)", "NVIDIA GeForce GTX 1050/PCIe/SSE2", ""] {
            assert!(!is_software(name), "{name}");
        }
    }
    // SP_DSH_02_09 "Missing engine": the floor and the package names are written in two more
    // places, the deb's dependency and the start script of the archive; they follow this file
    #[test]
    fn the_package_and_the_start_script_name_the_same_engine() {
        let floor = format!("{}.{}", ENGINE_FLOOR.0, ENGINE_FLOOR.1);
        let bundle = include_str!("../tauri.conf.json");
        assert!(bundle.contains(&format!("libwebkit2gtk-4.1-0 (>= {floor})")), "the dependency of the deb");
        let script = include_str!("../../scripts/core/start.sh");
        assert!(script.contains(&format!("needs {ENGINE_NAME} {floor} or newer")), "the floor in the start script");
        // the three package names as one phrase: a name alone is a part of another one
        let packages = "— webkit2gtk-4.1 (libwebkit2gtk-4.1-0 on Debian and Ubuntu, webkit2gtk4.1 on Fedora) —";
        assert!(check("2.0.0").unwrap_err().contains(packages), "the package names in the core's message");
        assert!(script.contains(packages), "the package names in the start script");
    }
}
