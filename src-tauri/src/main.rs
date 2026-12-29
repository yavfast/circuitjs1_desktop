// The program of the desktop shell: everything is in the library, so its parts can be tested.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    circuitjs1_desktop_lib::run()
}
