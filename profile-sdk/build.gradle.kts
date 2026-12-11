// HeadSwap Desktop Profile SDK v1, derived from upstream sources (GPL-3.0).
// Jointly extended by DriveBridge and DriveBridge Launcher. See NOTICE.md.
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
