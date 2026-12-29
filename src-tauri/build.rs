// The page may call one command of the core, `shell` (SP_DSH_02_01): the build manifest names it,
// so no other command of the application is open to a window.
fn main() {
    // The page is built into the program when the crate is compiled; without this line a build
    // after a change of the page alone would compile nothing and keep the old page.
    println!("cargo:rerun-if-changed=../target/site");
    tauri_build::try_build(
        tauri_build::Attributes::new().app_manifest(tauri_build::AppManifest::new().commands(&["shell"])),
    )
    .expect("the build script of the shell");
}
