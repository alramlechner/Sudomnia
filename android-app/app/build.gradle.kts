import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.play.publisher)
}

// The version lives in version.properties at the repository root, so that a
// release only ever has to touch one file.
val versionProps = Properties().apply {
    // providers.fileContents registers the file as a configuration-cache input; a plain
    // stream read does not, and a cached configuration kept stamping the old version.
    load(providers.fileContents(rootProject.layout.projectDirectory.file("../version.properties")).asText.get().reader())
}

android {
    namespace = "name.lechners.sudomnia"
    compileSdk = 36

    defaultConfig {
        applicationId = "name.lechners.sudomnia"
        // Nothing here needs Android 15. 30 is the comfortable floor, same as
        // Chessomnia; the hard floor would be 26.
        minSdk = 30
        targetSdk = 36
        versionCode = versionProps.getProperty("VERSION_CODE").toInt()
        versionName = versionProps.getProperty("VERSION_NAME")
    }

    // Release signing is driven by an untracked keystore.properties (see
    // keystore.properties.example). Without it the release build stays unsigned,
    // which is what a fork or a CI check wants -- and it keeps the key and the
    // passwords out of the repository.
    signingConfigs {
        val keystoreProperties = Properties().apply {
            val f = rootProject.file("keystore.properties")
            if (f.isFile) f.inputStream().use { load(it) }
        }
        if (keystoreProperties.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    bundle {
        // The language can be chosen in the app. With language splits Play would only
        // install the device's own languages, and any other choice would show English.
        language { enableSplit = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        // The settings screen shows the app version, and version.properties is the
        // single source for it -- BuildConfig gets it there without a PackageManager call.
        buildConfig = true
    }

    lint {
        // Lint belongs in the development loop, not in the release path.
        // Run it deliberately: ./gradlew lintRelease
        checkReleaseBuilds = false
        textReport = true
    }
}

// Publishing to Google Play. The service account key is untracked -- see
// play-service-account.json.example. Without it every ordinary task still works;
// only the publish* tasks fail, and they fail with a clear message rather than
// silently doing nothing.
//
// The defaults here are deliberately harmless. `publishBundle` with no further
// arguments goes to the INTERNAL track, which is a named list of at most 100
// testers -- not the store. Shipping to the public is an explicit act:
//
//     ./gradlew publishBundle --track production
//
// The API cannot create the very first release of an app. Google requires one
// bundle to be uploaded through the Play Console by hand before the Developer API
// will accept anything for that package.
play {
    val credentials = rootProject.file("play-service-account.json")
    if (credentials.isFile) serviceAccountCredentials.set(credentials)
    defaultToAppBundles.set(true)
    track.set("internal")
    releaseStatus.set(com.github.triplet.gradle.androidpublisher.ReleaseStatus.COMPLETED)
}

dependencies {
    implementation(libs.androidx.core.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    // org.json only exists in android.jar as a stub that throws in unit tests. The
    // reference implementation on the test classpath is what makes ReleaseInfo.parse testable.
    testImplementation(libs.json)
}

// Slow generator tests run only on request: ./gradlew test -DsudokuDeep=1
// Without forwarding it, the test JVM would not see the Gradle process's property.
tasks.withType<Test>().configureEach {
    System.getProperty("sudokuDeep")?.let { systemProperty("sudokuDeep", it) }
}
