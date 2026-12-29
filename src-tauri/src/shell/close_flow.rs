//! [SP_DSH_02_04] "Closing asked by the user": the states of one window's close request
//! ([SP_DSH_04_02]), as a plain state machine. It decides; `window.rs` does what it says.

/// The page's reply to a close request (`window.closeReply`).
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Reply {
    /// the page shows its unsaved-changes prompt
    Asking,
    Keep,
    Close,
}

impl Reply {
    pub fn of(decision: &str) -> Option<Reply> {
        match decision {
            "asking" => Some(Reply::Asking),
            "keep" => Some(Reply::Keep),
            "close" => Some(Reply::Close),
            _ => None,
        }
    }
}

/// What the window code does after a step of the flow.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Action {
    Nothing,
    /// the reply is refused: no close request is pending
    Refuse,
    CloseWindow,
    /// send the core event `close-request` and start the limit of this round
    SendRequest { round: u64 },
    /// ask natively "The window does not answer. Close it?"
    ShowQuestion,
}

#[derive(Clone, Copy, Debug, PartialEq)]
enum State {
    Idle,
    /// the event was sent; the limit of this round runs
    Asked { round: u64 },
    /// the page answered `asking`: the request is pending without a limit
    Prompting,
    /// the native question is shown; a reply that arrives now is held for its answer
    Question { held: Option<Reply> },
    /// the close is decided and the window is being closed: no later step asks or answers
    Closing,
}

#[derive(Debug)]
pub struct CloseFlow {
    state: State,
    /// grows with every request sent, so the limit of an earlier round ends without effect
    round: u64,
}

impl Default for CloseFlow {
    fn default() -> Self {
        CloseFlow { state: State::Idle, round: 0 }
    }
}

impl CloseFlow {
    /// The system asks to close the window. A page that is not ready is not asked; while the
    /// native question is shown it already asks; else the event is sent — again, with a new
    /// limit, when a request is pending.
    pub fn system_asks(&mut self, page_ready: bool) -> Action {
        if !page_ready || self.state == State::Closing {
            return self.close();
        }
        if matches!(self.state, State::Question { .. }) {
            return Action::Nothing;
        }
        self.round += 1;
        self.state = State::Asked { round: self.round };
        Action::SendRequest { round: self.round }
    }

    pub fn reply(&mut self, reply: Reply) -> Action {
        match self.state {
            State::Idle => Action::Refuse,
            State::Closing => Action::Nothing,
            State::Question { .. } => {
                self.state = State::Question { held: Some(reply) };
                Action::Nothing
            }
            State::Asked { .. } | State::Prompting => match reply {
                Reply::Asking => {
                    self.state = State::Prompting;
                    Action::Nothing
                }
                Reply::Keep => {
                    self.state = State::Idle;
                    Action::Nothing
                }
                Reply::Close => self.close(),
            },
        }
    }

    /// The close is decided: the state after it is the last one.
    fn close(&mut self) -> Action {
        self.state = State::Closing;
        Action::CloseWindow
    }

    /// The limit of a round passed. Only the round still waiting for its first reply asks.
    pub fn limit_passed(&mut self, round: u64) -> Action {
        if self.state == (State::Asked { round }) {
            self.state = State::Question { held: None };
            Action::ShowQuestion
        } else {
            Action::Nothing
        }
    }

    /// The native question was answered. Close closes whatever the page said meanwhile; Wait
    /// applies the reply that arrived while the question was shown.
    pub fn question_answered(&mut self, close: bool) -> Action {
        let held = match self.state {
            State::Question { held } => held,
            // a guard: one question is shown per `Question` state, which stays until this
            // answer, a reload included — so no caller gets here today, and an answer that
            // would changes nothing
            _ => return Action::Nothing,
        };
        if close {
            return self.close();
        }
        match held {
            Some(Reply::Close) => self.close(),
            Some(Reply::Asking) => {
                self.state = State::Prompting;
                Action::Nothing
            }
            Some(Reply::Keep) | None => {
                self.state = State::Idle;
                Action::Nothing
            }
        }
    }

    /// The page starts loading again: a pending request ends. A question on the screen stays
    /// until it is answered, with nothing held.
    pub fn page_loading(&mut self) {
        self.state = match self.state {
            State::Question { .. } => State::Question { held: None },
            State::Closing => State::Closing,
            _ => State::Idle,
        };
    }

    pub fn is_pending(&self) -> bool {
        self.state != State::Idle
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn asked(flow: &mut CloseFlow) -> u64 {
        match flow.system_asks(true) {
            Action::SendRequest { round } => round,
            other => panic!("expected a request, got {other:?}"),
        }
    }

    #[test]
    fn a_page_that_is_not_ready_is_not_asked() {
        let mut flow = CloseFlow::default();
        assert_eq!(flow.system_asks(false), Action::CloseWindow);
    }

    #[test]
    fn a_reply_without_a_request_is_refused() {
        let mut flow = CloseFlow::default();
        for reply in [Reply::Asking, Reply::Keep, Reply::Close] {
            assert_eq!(flow.reply(reply), Action::Refuse);
        }
    }

    // SP_DSH_05_01 "close request | unsaved changes"
    #[test]
    fn the_page_prompts_and_cancel_keeps_the_window() {
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        assert_eq!(flow.reply(Reply::Asking), Action::Nothing);
        assert_eq!(flow.limit_passed(round), Action::Nothing, "the limit stopped with the reply");
        assert_eq!(flow.reply(Reply::Keep), Action::Nothing);
        assert!(!flow.is_pending());
        assert_eq!(flow.reply(Reply::Close), Action::Refuse, "the request ended");
    }

    #[test]
    fn the_page_prompts_and_discard_closes_the_window() {
        let mut flow = CloseFlow::default();
        asked(&mut flow);
        assert_eq!(flow.reply(Reply::Asking), Action::Nothing);
        assert_eq!(flow.reply(Reply::Close), Action::CloseWindow);
    }

    #[test]
    fn asking_again_sends_the_event_again_with_a_new_limit() {
        let mut flow = CloseFlow::default();
        let first = asked(&mut flow);
        assert_eq!(flow.reply(Reply::Asking), Action::Nothing);
        let second = asked(&mut flow);
        assert_ne!(first, second);
        assert_eq!(flow.limit_passed(first), Action::Nothing, "the limit of the earlier round is over");
        assert_eq!(flow.limit_passed(second), Action::ShowQuestion);
    }

    // SP_DSH_05_01 "close request | page does not answer"
    #[test]
    fn a_page_that_never_replies_gets_the_native_question() {
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        assert_eq!(flow.limit_passed(round), Action::ShowQuestion);
        assert_eq!(flow.system_asks(true), Action::Nothing, "the question already asks");
        assert_eq!(flow.question_answered(true), Action::CloseWindow);
    }

    #[test]
    fn wait_with_no_reply_ends_the_request() {
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        assert_eq!(flow.limit_passed(round), Action::ShowQuestion);
        assert_eq!(flow.question_answered(false), Action::Nothing);
        assert!(!flow.is_pending());
    }

    // SP_DSH_05_01 "close request | a late reply"
    #[test]
    fn wait_applies_the_reply_that_arrived_under_the_question() {
        for (reply, after_wait, pending) in [
            (Reply::Keep, Action::Nothing, false),
            (Reply::Close, Action::CloseWindow, true),
            (Reply::Asking, Action::Nothing, true),
        ] {
            let mut flow = CloseFlow::default();
            let round = asked(&mut flow);
            assert_eq!(flow.limit_passed(round), Action::ShowQuestion);
            assert_eq!(flow.reply(reply), Action::Nothing, "held, not applied");
            assert_eq!(flow.question_answered(false), after_wait);
            assert_eq!(flow.is_pending(), pending, "after Wait with {reply:?} held");
        }
        // asking held: the page's prompt is shown, and its Discard closes the window
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        flow.limit_passed(round);
        flow.reply(Reply::Asking);
        flow.question_answered(false);
        assert_eq!(flow.limit_passed(round), Action::Nothing, "pending without a limit");
        assert_eq!(flow.reply(Reply::Close), Action::CloseWindow);
    }

    #[test]
    fn close_of_the_question_ignores_a_held_reply() {
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        flow.limit_passed(round);
        flow.reply(Reply::Keep);
        assert_eq!(flow.question_answered(true), Action::CloseWindow);
    }

    #[test]
    fn a_reload_ends_a_pending_request() {
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        flow.page_loading();
        assert!(!flow.is_pending());
        assert_eq!(flow.limit_passed(round), Action::Nothing);
        assert_eq!(flow.reply(Reply::Keep), Action::Refuse);
        // a question on the screen stays; what was held is dropped with the old page
        let round = asked(&mut flow);
        flow.limit_passed(round);
        flow.reply(Reply::Close);
        flow.page_loading();
        assert_eq!(flow.question_answered(false), Action::Nothing);
        assert!(!flow.is_pending());
    }

    #[test]
    fn a_decided_close_is_the_last_state() {
        // the window closes a moment after the decision: nothing asks or answers in between
        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        assert_eq!(flow.reply(Reply::Close), Action::CloseWindow);
        assert_eq!(flow.limit_passed(round), Action::Nothing, "no question for a closing window");
        assert_eq!(flow.reply(Reply::Keep), Action::Nothing);
        flow.page_loading();
        assert_eq!(flow.system_asks(true), Action::CloseWindow, "asked again, it closes again");
        assert_eq!(flow.question_answered(false), Action::Nothing);

        let mut flow = CloseFlow::default();
        let round = asked(&mut flow);
        flow.limit_passed(round);
        assert_eq!(flow.question_answered(true), Action::CloseWindow);
        assert_eq!(flow.reply(Reply::Asking), Action::Nothing);
    }

    #[test]
    fn the_decisions_of_a_reply_are_three_words() {
        assert_eq!(Reply::of("asking"), Some(Reply::Asking));
        assert_eq!(Reply::of("keep"), Some(Reply::Keep));
        assert_eq!(Reply::of("close"), Some(Reply::Close));
        assert_eq!(Reply::of("Close"), None);
    }
}
