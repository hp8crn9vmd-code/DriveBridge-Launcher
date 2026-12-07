// HeadSwap Desktop Profile SDK v1, vendored unchanged from the HeadSwap Desktop
// sources (GPL-3.0). See NOTICE.md. Only the Gradle wrapper around it is local.
plugins { id("com.android.library") }

android {
    namespace = "com.headswap.desk.component.api"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildFeatures { aidl = true; buildConfig = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
