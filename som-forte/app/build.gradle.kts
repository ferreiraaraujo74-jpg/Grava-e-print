plugins { id("com.android.application") }

android {
    namespace = "com.somforte.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.somforte.app"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String?)?.toInt() ?: 1
        versionName = "1.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
