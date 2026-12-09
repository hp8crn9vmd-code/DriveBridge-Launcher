import java.util.Properties

plugins { id("com.android.application") }

val guestVmLab = providers.gradleProperty("guestVmLabSource").orNull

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
        versionCode = 2
        versionName = "0.2.0"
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
        if (guestVmLab != null) {
            getByName("debug") {
                applicationIdSuffix = ".guestvmlab"
            }
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    if (guestVmLab != null) {
        sourceSets.getByName("main").manifest.srcFile(rootProject.file("$guestVmLab/launcher-manifest.xml"))
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

androidComponents {
    if (guestVmLab != null) {
        beforeVariants(selector().withBuildType("release")) {
            it.enable = false
        }
    }
}

dependencies {
    implementation(project(":profile-sdk"))
    if (guestVmLab != null) {
        debugImplementation(project(":guest-vm"))
    }
    testImplementation("junit:junit:4.13.2")
}
