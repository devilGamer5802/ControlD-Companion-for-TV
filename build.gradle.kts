// Top-level build file. AGP 9 compiles Kotlin itself (built-in Kotlin),
// so org.jetbrains.kotlin.android is intentionally not declared here.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
