plugins { id("com.android.application") }

android {
    namespace = "com.achapauta.app"
    compileSdk = 34
    // a mesma assinatura em toda versão, para a nova instalar por cima da antiga
    val chave = File(System.getProperty("user.home"), "assinatura/ap.keystore")
    if (chave.exists()) signingConfigs.getByName("debug").storeFile = chave
    defaultConfig {
        applicationId = "com.achapauta.app"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String?)?.toInt() ?: 1
        versionName = "1.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
