plugins { id("com.android.application") }

android {
    namespace = "com.leitorshorts.app"
    compileSdk = 34
    // a mesma assinatura em toda versão, para a nova instalar por cima da antiga
    val chave = File(System.getProperty("user.home"), "assinatura/ls.keystore")
    if (chave.exists()) signingConfigs.getByName("debug").storeFile = chave
    defaultConfig {
        applicationId = "com.leitorshorts.app"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String?)?.toInt() ?: 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // montagem do vídeo completo (biblioteca oficial do Android)
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
