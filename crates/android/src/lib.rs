//! The library behind Swirvo for Android (docs/20). Kotlin sends one JSON request at a
//! time and gets JSON back ([`api::handle`]); the same Rust engine as the desktop app does
//! the work. Text recognition runs the other way: the engine hands a page picture to
//! Kotlin, where ML Kit reads it ([`jni`]).

pub mod api;
pub mod jni;
