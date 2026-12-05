# The Rust engine calls Native.ocr through JNI and Kotlin calls Native.call: keep both.
-keep class app.swirvo.core.Native { *; }
