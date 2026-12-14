import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing. The release workflow passes the keystore in these environment variables (see
// docs/RELEASING.md). Without them a local release build is signed with the debug key, so it can still
// be installed for testing; the release workflow refuses to publish such a build.
val releaseKeystore = providers.environmentVariable("CONTROLDQS_KEYSTORE_FILE")
val releaseKeystorePassword = providers.environmentVariable("CONTROLDQS_KEYSTORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("CONTROLDQS_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("CONTROLDQS_KEY_PASSWORD")
val hasReleaseKey = releaseKeystore.isPresent && releaseKeystorePassword.isPresent &&
    releaseKeyAlias.isPresent && releaseKeyPassword.isPresent

// Release builds also get one APK per CPU type: ctrld's native library is ~22 MB per type, so a
// single APK with all four would be ~90 MB. Debug builds stay a single APK.
val buildingRelease = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }

// ctrld (Control D's open-source DNS proxy) is built by ctrld-mobile/build-ctrld-aar.sh into libs/.
val ctrldAar = layout.projectDirectory.file("libs/ctrld.aar")
val ctrldVersion = providers.fileContents(layout.projectDirectory.file("libs/ctrld.version"))
    .asText.map { it.trim() }.orElse("unknown")

android {
    namespace = "com.hatcorp.controldqs"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.hatcorp.controldqs"
        minSdk = 28
        targetSdk = 37
        versionCode = 9
        versionName = "0.9.0"

        buildConfigField("String", "CTRLD_VERSION", "\"${ctrldVersion.get()}\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore.get())
                storePassword = releaseKeystorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }

    splits {
        abi {
            isEnable = buildingRelease
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(files(ctrldAar))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.compose.material.icons.core)
    // QR code for "Use your phone" (Apache-2.0); only the encoder is used.
    implementation(libs.zxing.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}

/** Fails the build if libs/ctrld.aar doesn't match the checksum committed next to it. */
abstract class VerifyChecksumTask : DefaultTask() {
    @get:InputFile
    abstract val artifact: RegularFileProperty

    @get:InputFile
    abstract val checksumFile: RegularFileProperty

    @TaskAction
    fun verify() {
        val expected = checksumFile.get().asFile.readText().trim().substringBefore(' ')
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(artifact.get().asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(expected == actual) {
            "${artifact.get().asFile.name} checksum mismatch.\n  expected $expected\n  actual   $actual\n" +
                "Rebuild it with ctrld-mobile/build-ctrld-aar.sh or restore it from git."
        }
    }
}

val verifyCtrldAar = tasks.register<VerifyChecksumTask>("verifyCtrldAar") {
    group = "verification"
    description = "Checks app/libs/ctrld.aar against app/libs/ctrld.aar.sha256."
    artifact.set(ctrldAar)
    checksumFile.set(layout.projectDirectory.file("libs/ctrld.aar.sha256"))
}

tasks.named("preBuild") { dependsOn(verifyCtrldAar) }
