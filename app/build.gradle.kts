import java.util.Properties

plugins { id("com.android.application") }

// Optional release signing. Supply a keystore through signing.properties (not committed)
// or the DBL_* environment variables used by the CI workflow.
val signing = Properties().apply {
    val file = rootProject.file("signing.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    signing.getProperty(key) ?: System.getenv(env)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.drivebridge.launcher"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.drivebridge.launcher"
        minSdk = 33
        targetSdk = 37
        versionCode = if (providers.gradleProperty("qaCandidate").isPresent) 3 else 2
        versionName = if (providers.gradleProperty("qaCandidate").isPresent) "0.2.1" else "0.2.0"
        testInstrumentationRunner = "com.drivebridge.launcher.settings.InstallProbe"
    }

    signingConfigs {
        val store = signingValue("storeFile", "DBL_STORE_FILE")
        if (store != null) {
            create("release") {
                storeFile = file(store)
                storePassword = signingValue("storePassword", "DBL_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "DBL_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "DBL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testBuildType = "release"
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":profile-sdk"))
    testImplementation("junit:junit:4.13.2")
}
