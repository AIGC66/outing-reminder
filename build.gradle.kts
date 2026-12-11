// Top-level build file — v2.0 stable toolchain (downgraded from the bleeding-edge
// AGP 9.5.3 / Kotlin 2.4.21 / JetBrains Compose 1.13.0 set, whose dependency
// closure could not be resolved in this sandbox: Gradle's own downloader gets
// its connections reset, and the full KMP closure kept exploding with alpha
// version ranges. Stable set: Gradle 8.7 / AGP 8.6.1 / Kotlin 2.3.10 / androidx Compose
// 1.10.3 / Kyant Backdrop 1.0.6 (androidx Compose build, minSdk 21,
// same drawBackdrop/blur/lens/vibrancy/Highlight/Shadow/InnerShadow API).
// Kotlin was raised 2.0.21 -> 2.3.10 because Backdrop 1.0.6 is built with
// Kotlin 2.3 metadata, which the 2.0 compiler cannot read.
// compileSdk 36, targetSdk 34, minSdk 23 (Compose 1.10.3 foundation needs 23).
plugins {
    id("com.android.application") version "8.6.1" apply false
    id("org.jetbrains.kotlin.android") version "2.3.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
}
