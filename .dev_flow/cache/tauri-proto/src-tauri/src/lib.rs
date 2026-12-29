// Scratch prototype of the tauri-migration spike: the built page in a Tauri 2
// window, and an HTTP server in the same process that serves the page to the
// local network and passes a request to the page of a window.
use std::{
    collections::HashMap,
    sync::{
        atomic::{AtomicU64, Ordering},
        Arc, Mutex,
    },
    time::Duration,
};

use axum::{
    body::Bytes,
    extract::State,
    http::{header, StatusCode, Uri},
    response::{IntoResponse, Response},
    routing::{get, post},
    Json, Router,
};
use serde_json::{json, Value};
use tauri::{AppHandle, Emitter, Manager, WebviewUrl, WebviewWindowBuilder};
use tokio::sync::oneshot;

#[derive(Default)]
struct Relay {
    next: AtomicU64,
    pending: Mutex<HashMap<u64, oneshot::Sender<Value>>>,
}

#[derive(Clone)]
struct Ctx {
    app: AppHandle,
    relay: Arc<Relay>,
}

#[tauri::command]
fn relay_answer(relay: tauri::State<'_, Arc<Relay>>, id: u64, result: Value) {
    if let Some(tx) = relay.pending.lock().unwrap().remove(&id) {
        let _ = tx.send(result);
    }
}

#[tauri::command]
fn ping(text: String) -> usize {
    text.len()
}

#[tauri::command]
fn echo(text: String) -> String {
    text
}

#[tauri::command]
fn probe_result(app: AppHandle, json: String) {
    if let Ok(path) = std::env::var("PROBE_OUT") {
        let _ = std::fs::write(path, json);
    }
    app.exit(0);
}

fn open_window(app: &AppHandle, label: &str) -> tauri::Result<()> {
    let mut script = String::from(include_str!("../js/relay.js"));
    if label == "main" && std::env::var("PROBE_OUT").is_ok() {
        script.push_str(include_str!("../js/finish.js"));
        script.push_str(include_str!("../js/probe.js"));
    }
    WebviewWindowBuilder::new(app, label, WebviewUrl::App("circuitjs.html".into()))
        .title(format!("CircuitJS1 — Tauri prototype ({label})"))
        .inner_size(1200.0, 800.0)
        .initialization_script(&script)
        .build()?;
    Ok(())
}

async fn info(State(c): State<Ctx>) -> Json<Value> {
    let mut windows: Vec<String> = c.app.webview_windows().keys().cloned().collect();
    windows.sort();
    Json(json!({ "pid": std::process::id(), "tauri": tauri::VERSION, "windows": windows }))
}

async fn new_window(State(c): State<Ctx>) -> Response {
    let label = format!("w{}", c.relay.next.fetch_add(1, Ordering::SeqCst));
    match open_window(&c.app, &label) {
        Ok(()) => Json(json!({ "label": label })).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()).into_response(),
    }
}

// The request goes to the page of the named window; the page answers with the
// relay_answer command.
async fn page_call(State(c): State<Ctx>, Json(req): Json<Value>) -> Response {
    let id = c.relay.next.fetch_add(1, Ordering::SeqCst);
    let window = req.get("window").and_then(|v| v.as_str()).unwrap_or("main").to_string();
    let (tx, rx) = oneshot::channel();
    c.relay.pending.lock().unwrap().insert(id, tx);
    let payload = json!({ "id": id, "method": req["method"], "args": req["args"] });
    if let Err(e) = c.app.emit_to(window.as_str(), "relay", payload) {
        c.relay.pending.lock().unwrap().remove(&id);
        return (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()).into_response();
    }
    match tokio::time::timeout(Duration::from_secs(10), rx).await {
        Ok(Ok(v)) => Json(v).into_response(),
        _ => {
            c.relay.pending.lock().unwrap().remove(&id);
            (StatusCode::GATEWAY_TIMEOUT, "no answer from the page").into_response()
        }
    }
}

async fn report(body: Bytes) -> StatusCode {
    if let Ok(path) = std::env::var("LAN_OUT") {
        let _ = std::fs::write(path, &body);
    }
    StatusCode::NO_CONTENT
}

async fn lan_check(State(c): State<Ctx>) -> Response {
    match c.app.asset_resolver().get("circuitjs.html".into()) {
        Some(a) => {
            let mut html = String::from_utf8_lossy(&a.bytes).into_owned();
            html.push_str("<script>");
            html.push_str(include_str!("../js/lancheck.js"));
            html.push_str("</script>");
            ([(header::CONTENT_TYPE, "text/html; charset=utf-8")], html).into_response()
        }
        None => StatusCode::NOT_FOUND.into_response(),
    }
}

// The assets built into the binary, served over HTTP.
async fn asset(State(c): State<Ctx>, uri: Uri) -> Response {
    let path = if uri.path() == "/" { "/circuitjs.html" } else { uri.path() };
    match c.app.asset_resolver().get(path.to_string()) {
        Some(a) => ([(header::CONTENT_TYPE, a.mime_type)], a.bytes).into_response(),
        None => StatusCode::NOT_FOUND.into_response(),
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let relay = Arc::new(Relay::default());
    tauri::Builder::default()
        .manage(relay.clone())
        .invoke_handler(tauri::generate_handler![relay_answer, ping, echo, probe_result])
        .setup(move |app| {
            let handle = app.handle().clone();
            open_window(&handle, "main")?;
            let ctx = Ctx { app: handle, relay: relay.clone() };
            tauri::async_runtime::spawn(async move {
                let port: u16 = std::env::var("PROTO_PORT").ok().and_then(|p| p.parse().ok()).unwrap_or(7311);
                let router = Router::new()
                    .route("/api/info", get(info))
                    .route("/api/window", post(new_window))
                    .route("/api/page", post(page_call))
                    .route("/api/report", post(report))
                    .route("/lan-check.html", get(lan_check))
                    .fallback(asset)
                    .with_state(ctx);
                let listener = tokio::net::TcpListener::bind(("0.0.0.0", port)).await.expect("bind");
                axum::serve(listener, router).await.expect("serve");
            });
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("error while running the prototype");
}
