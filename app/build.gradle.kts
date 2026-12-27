import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.pantrix.gradle)
}

// R8 mapping upload. The CI keys are secrets, so they come from the gitignored local.properties
// (or the environment on a build machine) — never from BuildConfig, which ships inside the APK.
// Each variant uploads to its OWN project: the mapping project must match the crash project, or the
// backend has no mapping for the build that crashed and stack traces stay obfuscated.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.let { load(FileInputStream(it)) }
}

fun ciKey(variant: String): String =
    (localProps["pantrix.ci.key.$variant"] as String?)
        ?: providers.environmentVariable("PANTRIX_CI_KEY_${variant.uppercase()}").orNull
        ?: ""

pantrix {
    variantFilter {
        val key = ciKey(name)
        apiKey = key
        // localhost, NOT 10.0.2.2: this task runs on the BUILD MACHINE. 10.0.2.2 is the emulator's
        // alias for the host loopback and only means anything from inside the emulator — the SDK's
        // runtime url uses that, this does not. Getting them the same way round costs a build-long
        // socket timeout.
        apiUrl = if (name == "release") {
            "https://api.pantrixapp.com/api"
        } else {
            "http://localhost:8099/api"
        }
        // debug is not minified — R8 never runs, so no mapping.txt exists to upload. An absent key
        // also disables the variant rather than failing the build on a machine that has no creds.
        enabled = name != "debug" && key.isNotEmpty()
    }
}

android {
    namespace = "com.developersancho.pantrixrortyanddemo"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.developersancho.pantrixrortyanddemo"
        // The emulator reaches the host's loopback at 10.0.2.2 (a real device needs the Mac's LAN IP).
        // This is the default for the locally-backed variants; `release` overrides it with production
        // below. Origin only, no path — the SDK appends /api/v1/sdk/… itself (the Gradle plugin's
        // `apiUrl` above is the other convention and does include /api).
        buildConfigField("String", "PANTRIX_URL", "\"http://10.0.2.2:8099\"")
        minSdk = 24
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        create("signingConfigRelease") {
            val keystorePropertiesFile =
                project.rootProject.file("signing/release.signing.properties")
            if (!keystorePropertiesFile.exists()) {
                System.err.println("📜 Missing release.signing.properties file for release signing")
            } else {
                val keystoreProperties = Properties().apply {
                    load(FileInputStream(keystorePropertiesFile))
                }
                try {
                    storeFile =
                        project.rootProject.file(keystoreProperties["storeFile"] as String)
                    storePassword = keystoreProperties["storePassword"] as String
                    keyAlias = keystoreProperties["keyAlias"] as String
                    keyPassword = keystoreProperties["keyPassword"] as String
                } catch (e: Exception) {
                    System.err.println("📜 release.signing.properties file is malformed")
                }
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("signingConfigRelease")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            resValue("string", "app_name", "RT")
            // Production backend. https, so `BuildVariant.allowInsecureConnection` turns itself off
            // for this variant — nothing else has to branch on the build type.
            buildConfigField("String", "PANTRIX_URL", "\"https://api.pantrixapp.com\"")
            buildConfigField(
                "String",
                "PANTRIX_TOKEN",
                "\"px_4f8i2vigq5j34xl51etbc4bqycfc5wym8dsb\""
            )
        }

        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "RT Deb")
            buildConfigField(
                "String",
                "PANTRIX_TOKEN",
                "\"px_3e04ijmg7a6mp3xb6z3s48euph16tqxkkeg7\""
            )
        }

        create("qaTest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            isDebuggable = false
            // qaTest is a custom build type with no counterpart in the SDK library
            // modules (they only have debug/release). With the `projects.*` deps,
            // variant-aware resolution needs an explicit fallback, or every project
            // dependency FAILS to resolve for this variant (IDE sync shows "Failed to
            // resolve: project :pantrix-*"). The published-AAR path matched leniently;
            // project deps don't. Fall back to the modules' release variant — the same
            // variant the published AARs resolved to, so qaTest behaviour is unchanged.
            matchingFallbacks += "release"
            resValue("string", "app_name", "RT Test")
            // initWith(release) copies release's buildConfigFields too, production URL included.
            // qaTest still talks to the local TEST backend, so put the default back explicitly.
            buildConfigField("String", "PANTRIX_URL", "\"http://10.0.2.2:8099\"")
            buildConfigField(
                "String",
                "PANTRIX_TOKEN",
                "\"px_kubrkt1w89eg60ne0wvuxv2c491rzlezfiav\""
            )
        }
    }

    // Crash Lab's native library (src/main/cpp): a crash in the app's own .so, for native crash
    // symbolication. The Pantrix plugin uploads its unstripped copy from merge<Variant>NativeLibs.
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        resValues = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.coil)

    // Pantrix. The debug tools are twin pairs: the real module on debug/qaTest, the inert `-noop`
    // on release, so the tool's code is not in the shipped APK at all.
    implementation(libs.pantrix.sdk)
    debugImplementation(libs.pantrix.inspector)
    debugImplementation(libs.pantrix.feedback)
    "qaTestImplementation"(libs.pantrix.inspector)
    "qaTestImplementation"(libs.pantrix.feedback)
    releaseImplementation(libs.pantrix.inspector.noop)
    releaseImplementation(libs.pantrix.feedback.noop)

    // The home-screen widget is DEBUG only. It has no init call — its receiver arrives through the
    // merged manifest — so simply having the real module on a build type makes the widget appear in
    // the launcher's picker. That is why Glance must come with it: pantrix-widget declares Glance
    // `compileOnly`, and without it the system hits NoClassDefFoundError the moment the widget is
    // placed. qaTest and release take the `-noop` twin, which registers nothing.
    debugImplementation(libs.pantrix.widget)
    debugImplementation(libs.glance.appwidget)
    "qaTestImplementation"(libs.pantrix.widget.noop)
    releaseImplementation(libs.pantrix.widget.noop)

    // SQLCipher, on exactly the variants that ask for `StorageEncryption.FULL`
    // (`BuildVariant.encryptStorage`). The SDK declares it `compileOnly`, so the app supplies it —
    // and if it doesn't, `Pantrix.init` throws, catches, logs "the SDK is disabled" and carries on.
    // Release also sets `enableLogging(false)`, so that line never appears: the app runs perfectly
    // and reports nothing at all. Measured — the release project had zero rows in ClickHouse while
    // debug and qaTest were fine. Keep this list and `encryptStorage` in step.
    //
    // ~7 MB of native libraries per ABI, which is why debug does not carry it.
    "qaTestImplementation"(libs.sqlcipher)
    releaseImplementation(libs.sqlcipher)
}