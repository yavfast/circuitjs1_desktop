//! [SP_DSH_02_07] "The relay": a tool of a window's endpoint calls the Agent API of that window's
//! page. The core sends the core event `agent-call` and waits for the page's `agent.answer` with
//! the same `callId`. It stands where `mcp/server/src/agent.js` stood beside the page.

use std::collections::HashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Mutex;
use std::time::Duration;

use serde_json::{json, Value};
use tokio::sync::oneshot;

use super::clip;
use crate::logs;
use crate::shell::ShellError;

/// [SP_DSH_01_09] `AGENT_CALL_LIMIT`: how long the page has to answer one call. Below the
/// backstop of the protocol layer, so the caller gets a tool result and not a bare error.
pub const AGENT_CALL_LIMIT: Duration = Duration::from_secs(180);

/// Why a call of the Agent API gave no result.
#[derive(Debug, PartialEq)]
pub enum Failure {
    /// the page of the window has not said `app.hello`, or loads again
    Loading,
    /// the page did not answer within the limit
    NoAnswer,
    /// the window closed or its page was unloaded while the call waited
    Closed,
    /// the call ended with an exception in the page: its message
    Page(String),
}

impl Failure {
    /// The text of the failure, as the tool result and the log give it.
    pub fn text(&self) -> String {
        match self {
            Failure::Loading => "the window is loading".to_string(),
            Failure::NoAnswer => format!("the window did not answer within {} s", AGENT_CALL_LIMIT.as_secs()),
            Failure::Closed => "the window was closed".to_string(),
            Failure::Page(message) => message.clone(),
        }
    }
}

struct Pending {
    window: String,
    answer: oneshot::Sender<Result<Value, Failure>>,
}

/// The calls that wait for their answers, of every window.
#[derive(Default)]
pub struct Relay {
    pending: Mutex<HashMap<String, Pending>>,
    made: AtomicU64,
}

impl Relay {
    fn lock(&self) -> std::sync::MutexGuard<'_, HashMap<String, Pending>> {
        // a panic in one handler must not end the relay for the other windows
        self.pending.lock().unwrap_or_else(|e| e.into_inner())
    }

    /// A call begins: its `callId`, unique within the run, and where its answer arrives.
    fn begin(&self, window: &str) -> (String, oneshot::Receiver<Result<Value, Failure>>) {
        let call_id = format!("c{}", self.made.fetch_add(1, Ordering::SeqCst) + 1);
        let (answer, arrives) = oneshot::channel();
        self.lock().insert(call_id.clone(), Pending { window: window.to_string(), answer });
        (call_id, arrives)
    }

    fn forget(&self, call_id: &str) {
        self.lock().remove(call_id);
    }

    /// One call of the Agent API of a window's page ([SP_DSH_02_07] `callAgent`). `send` gives
    /// the AgentCall to the page as the core event `agent-call`.
    pub async fn call(&self, window: &str, page_ready: bool, method: &str, args: Value, send: impl FnOnce(Value)) -> Result<Value, Failure> {
        self.call_within(window, page_ready, method, args, send, AGENT_CALL_LIMIT).await
    }

    async fn call_within(
        &self,
        window: &str,
        page_ready: bool,
        method: &str,
        args: Value,
        send: impl FnOnce(Value),
        limit: Duration,
    ) -> Result<Value, Failure> {
        if !page_ready {
            return Err(Failure::Loading);
        }
        let (call_id, arrives) = self.begin(window);
        send(json!({ "callId": call_id, "method": method, "args": args }));
        match tokio::time::timeout(limit, arrives).await {
            Ok(Ok(answer)) => answer,
            // the sender went away with the relay itself
            Ok(Err(_)) => Err(Failure::Closed),
            Err(_) => {
                self.forget(&call_id);
                Err(Failure::NoAnswer)
            }
        }
    }

    /// [SP_DSH_02_07] `agent.answer`: the AgentAnswer of a window's page. Exactly one of `result`
    /// and `error` is given, else `invalid`. An answer whose `callId` is unknown or already
    /// answered — or is a call of another window — is dropped and logged; the calls that wait
    /// are not disturbed.
    pub fn answer(&self, window: &str, answer: &Value) -> Result<(), ShellError> {
        let call_id = answer.get("callId").and_then(Value::as_str).ok_or_else(|| ShellError::invalid("callId must be a string"))?;
        let outcome = match (answer.get("result"), answer.get("error")) {
            (Some(result @ Value::Object(_)), None) => Ok(result.clone()),
            (None, Some(Value::String(message))) => Err(Failure::Page(message.clone())),
            _ => return Err(ShellError::invalid("exactly one of result (an object) and error (a string) must be given")),
        };
        let pending = {
            let mut calls = self.lock();
            match calls.get(call_id) {
                Some(call) if call.window == window => calls.remove(call_id),
                _ => None,
            }
        };
        match pending {
            // an error: the caller stopped waiting, and nobody is left to take the answer
            Some(call) => drop(call.answer.send(outcome)),
            None => logs::warn(&format!("the window {window} answered the agent call {}, which does not wait for it: dropped", clip(call_id, 40))),
        }
        Ok(())
    }

    /// The window closed or its page is unloaded: every call that waits for it ends
    /// ([SP_DSH_04_03]). Returns how many ended.
    pub fn window_closed(&self, window: &str) -> usize {
        let ended: Vec<Pending> = {
            let mut calls = self.lock();
            let ids: Vec<String> = calls.iter().filter(|(_, call)| call.window == window).map(|(id, _)| id.clone()).collect();
            ids.iter().filter_map(|id| calls.remove(id)).collect()
        };
        let count = ended.len();
        for call in ended {
            let _ = call.answer.send(Err(Failure::Closed));
        }
        count
    }

    #[cfg(test)]
    fn waiting(&self) -> usize {
        self.lock().len()
    }
}

/// An OperationResult ([SP_AGA_01_08]) with one `internal_error` issue, shaped like the page's.
pub fn internal_error(message: &str) -> Value {
    json!({
        "ok": false,
        "issues": [{
            "code": "internal_error",
            "severity": "error",
            "message": clip(message, 500),
            "hint": "Retry the call; if it fails again, check the application log.",
            "key": "internal_error|||"
        }],
        "truncatedIssues": 0
    })
}

/// What a call gave, as the OperationResult a tool shapes: the page's result when it is one, an
/// `internal_error` result for a failure and for an answer that is no OperationResult.
pub fn operation_result(method: &str, outcome: Result<Value, Failure>) -> Value {
    match outcome {
        Ok(result) if result.get("ok").is_some_and(Value::is_boolean) => result,
        Ok(_) => internal_error(&format!("The Agent API returned an unparseable result for '{}'.", clip(method, 64))),
        Err(failure) => internal_error(&failure.text()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;

    fn sent() -> (Arc<Mutex<Vec<Value>>>, impl FnOnce(Value)) {
        let calls = Arc::new(Mutex::new(Vec::new()));
        let taken = calls.clone();
        (calls, move |call| taken.lock().unwrap().push(call))
    }

    async fn sent_call(calls: &Arc<Mutex<Vec<Value>>>) -> Value {
        for _ in 0..200 {
            if let Some(call) = calls.lock().unwrap().first().cloned() {
                return call;
            }
            tokio::time::sleep(Duration::from_millis(5)).await;
        }
        panic!("no call was sent");
    }

    #[tokio::test]
    async fn a_call_gets_the_answer_with_its_id() {
        let relay = Arc::new(Relay::default());
        let (calls, send) = sent();
        let asking = { let relay = relay.clone(); tokio::spawn(async move { relay.call("w1", true, "listDocuments", json!({"a": 1}), send).await }) };
        let call = sent_call(&calls).await;
        assert_eq!((call["method"].as_str(), &call["args"]), (Some("listDocuments"), &json!({"a": 1})));
        let call_id = call["callId"].as_str().unwrap().to_string();
        relay.answer("w1", &json!({"callId": call_id, "result": {"ok": true, "data": {}}})).unwrap();
        assert_eq!(asking.await.unwrap(), Ok(json!({"ok": true, "data": {}})));
        assert_eq!(relay.waiting(), 0);
        // answered already: dropped
        relay.answer("w1", &json!({"callId": call_id, "result": {"ok": true}})).unwrap();
    }

    #[tokio::test]
    async fn a_foreign_answer_is_dropped_and_disturbs_nothing() {
        let relay = Arc::new(Relay::default());
        let (calls, send) = sent();
        let asking = { let relay = relay.clone(); tokio::spawn(async move { relay.call("w1", true, "run", json!({}), send).await }) };
        let call_id = sent_call(&calls).await["callId"].as_str().unwrap().to_string();
        relay.answer("w1", &json!({"callId": "c999", "result": {"ok": true}})).unwrap(); // unknown
        relay.answer("w2", &json!({"callId": call_id, "result": {"ok": true}})).unwrap(); // another window's
        assert_eq!(relay.waiting(), 1);
        relay.answer("w1", &json!({"callId": call_id, "error": "it threw"})).unwrap();
        assert_eq!(asking.await.unwrap(), Err(Failure::Page("it threw".to_string())));
    }

    #[test]
    fn an_answer_that_is_none_is_invalid() {
        let relay = Relay::default();
        for bad in [
            json!({"result": {"ok": true}}),
            json!({"callId": 5, "result": {}}),
            json!({"callId": "c1"}),
            json!({"callId": "c1", "result": {}, "error": "x"}),
            json!({"callId": "c1", "result": "text"}),
            json!({"callId": "c1", "error": 5}),
        ] {
            assert_eq!(relay.answer("w1", &bad).expect_err("a refusal").code, "invalid", "{bad}");
        }
    }

    #[tokio::test]
    async fn a_call_ends_without_an_answer() {
        let relay = Arc::new(Relay::default());
        assert_eq!(relay.call("w1", false, "run", json!({}), |_| panic!("nothing is sent to a page that loads")).await, Err(Failure::Loading));
        // the two short limits below run on the real clock: the limit itself is what is tested,
        // and a call that waits it out costs the test under half a second
        assert_eq!(relay.call_within("w1", true, "run", json!({}), |_| {}, Duration::from_millis(30)).await, Err(Failure::NoAnswer));
        assert_eq!(relay.waiting(), 0);
        let (calls, send) = sent();
        let asking = { let relay = relay.clone(); tokio::spawn(async move { relay.call("w1", true, "run", json!({}), send).await }) };
        let other = { let relay = relay.clone(); tokio::spawn(async move { relay.call_within("w2", true, "run", json!({}), |_| {}, Duration::from_millis(400)).await }) };
        sent_call(&calls).await;
        assert_eq!(relay.window_closed("w1"), 1);
        assert_eq!(asking.await.unwrap(), Err(Failure::Closed));
        assert_eq!(other.await.unwrap(), Err(Failure::NoAnswer));
    }

    #[test]
    fn a_failure_becomes_an_internal_error_result() {
        assert_eq!(operation_result("run", Ok(json!({"ok": true, "data": 1}))), json!({"ok": true, "data": 1}));
        let failed = operation_result("run", Err(Failure::NoAnswer));
        assert_eq!(failed["ok"], false);
        assert_eq!(failed["issues"][0]["code"], "internal_error");
        assert_eq!(failed["issues"][0]["message"], "the window did not answer within 180 s");
        assert_eq!(failed["issues"][0]["key"], "internal_error|||");
        assert_eq!(operation_result("run", Err(Failure::Loading))["issues"][0]["message"], "the window is loading");
        assert_eq!(operation_result("run", Err(Failure::Page("boom".into())))["issues"][0]["message"], "boom");
        assert_eq!(operation_result("run", Ok(json!({"data": 1})))["issues"][0]["message"], "The Agent API returned an unparseable result for 'run'.");
    }
}
