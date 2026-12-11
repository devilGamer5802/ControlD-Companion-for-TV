// A tiny WebView browser for testing DNS filtering on an Android TV emulator, which ships without one.
// Not part of the app and never released. Run it from Android Studio's "dns-test-browser" configuration.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.hatcorp.dnstestbrowser"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.hatcorp.dnstestbrowser"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    lint {
        lintConfig = file("lint.xml")
    }
}
