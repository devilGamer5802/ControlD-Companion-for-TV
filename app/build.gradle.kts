import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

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
        versionCode = 8
        versionName = "0.8.0"

        buildConfigField("String", "CTRLD_VERSION", "\"${ctrldVersion.get()}\"")
    }

    buildTypes {
        release {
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
