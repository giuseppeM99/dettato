
// Dettato, 2026-12-28: aggiunto in coda a ffi.rs di TinyASR solo nella copia di
// compilazione. Legge l'ultimo stato di Silero dopo ogni push.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn dettato_speech(s: *const CSession) -> i32 {
    // SAFETY: il chiamante passa una sessione viva e di sua proprietà, oppure null.
    unsafe { s.as_ref() }.is_some_and(|s| s.s.v_on) as i32
}
