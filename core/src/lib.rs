//! Monotonic, platform-independent idle state machine. Durations are milliseconds.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(u8)]
pub enum Phase { Off = 0, Disconnected = 1, Playing = 2, Idle = 3, Waiting = 4, Grace = 5, Manual = 6 }
impl Phase {
    fn from(value: i32) -> Self {
        match value { 1 => Self::Disconnected, 2 => Self::Playing, 3 => Self::Idle,
            4 => Self::Waiting, 5 => Self::Grace, 6 => Self::Manual, _ => Self::Off }
    }
}
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct State { pub phase: Phase, pub since: u64 }

/// Actions: 0 = observe, 1 = yes, 2 = no. `since` must use the same boot's monotonic clock.
pub fn transition(old: State, now: u64, enabled: bool, connected: bool, playing: bool,
                  action: i32, timeout: u64, grace: u64) -> State {
    let set = |phase| State { phase, since: now };
    if !enabled { return set(Phase::Off); }
    if !connected { return set(Phase::Disconnected); }
    if playing { return set(Phase::Playing); }
    if now < old.since { return set(Phase::Idle); }
    match old.phase {
        Phase::Waiting if action == 1 => set(Phase::Grace),
        Phase::Waiting if action == 2 => set(Phase::Manual),
        Phase::Waiting | Phase::Manual => old,
        Phase::Grace if now - old.since >= grace => set(Phase::Idle),
        Phase::Grace => old,
        Phase::Idle if now - old.since >= timeout => set(Phase::Waiting),
        Phase::Idle => old,
        _ => set(Phase::Idle),
    }
}

// The high byte is the phase; the low 56 bits contain elapsedRealtime milliseconds.
// No JNI object references are accessed; JNI primitive ABI uses these widths.
#[no_mangle]
pub extern "system" fn Java_com_deerlink_app_Core_step(
    _env: *mut std::ffi::c_void, _class: *mut std::ffi::c_void, phase: i32, since: i64,
    now: i64, enabled: u8, connected: u8, playing: u8, action: i32, timeout: i64, grace: i64
) -> i64 {
    let state = transition(State { phase: Phase::from(phase), since: since.max(0) as u64 },
        now.max(0) as u64, enabled != 0, connected != 0, playing != 0, action,
        timeout.max(0) as u64, grace.max(0) as u64);
    (((state.phase as u64) << 56) | (state.since & 0x00ff_ffff_ffff_ffff)) as i64
}

#[cfg(test)]
mod tests {
    use super::*;
    fn step(s: State, n: u64, e: bool, c: bool, p: bool, a: i32) -> State {
        transition(s,n,e,c,p,a,1200,60)
    }
    fn initial() -> State { State { phase: Phase::Off, since: 0 } }
    #[test] fn idle_and_threshold() {
        let s = step(initial(), 10,true,true,false,0);
        assert_eq!(s, State { phase: Phase::Idle, since: 10 });
        assert_eq!(step(s,1209,true,true,false,0),s);
        assert_eq!(step(s,1210,true,true,false,0).phase,Phase::Waiting);
    }
    #[test] fn playback_resets_and_starts_fresh() {
        let s=step(initial(),10,true,true,false,0);
        let playing=step(s,100,true,true,true,0);
        assert_eq!(playing.phase,Phase::Playing);
        assert_eq!(step(playing,200,true,true,false,0),State {phase:Phase::Idle,since:200});
    }
    #[test] fn yes_grace_then_full_timeout() {
        let w=State {phase:Phase::Waiting,since:1200};
        let g=step(w,1201,true,true,false,1);
        assert_eq!(g.phase,Phase::Grace);
        assert_eq!(step(g,1260,true,true,false,0),g);
        let i=step(g,1261,true,true,false,0);
        assert_eq!(i,State {phase:Phase::Idle,since:1261});
        assert_eq!(step(i,2460,true,true,false,0).phase,Phase::Idle);
        assert_eq!(step(i,2461,true,true,false,0).phase,Phase::Waiting);
        assert_eq!(step(g,1202,true,true,true,0).phase,Phase::Playing);
    }
    #[test] fn no_and_duplicate_notification_prevention() {
        let w=State {phase:Phase::Waiting,since:1200};
        assert_eq!(step(w,1400,true,true,false,0),w);
        let manual=step(w,1400,true,true,false,2);
        assert_eq!(manual.phase,Phase::Manual);
        assert_eq!(step(manual,3000,true,true,false,0),manual);
    }
    #[test] fn disabled_disconnected_and_clock_reset() {
        let s=State {phase:Phase::Idle,since:100};
        assert_eq!(step(s,200,false,true,false,0).phase,Phase::Off);
        assert_eq!(step(s,200,true,false,false,0).phase,Phase::Disconnected);
        assert_eq!(step(s,2,true,true,false,0),State {phase:Phase::Idle,since:2});
    }
}
