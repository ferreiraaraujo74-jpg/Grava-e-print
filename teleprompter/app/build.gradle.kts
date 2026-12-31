plugins { id("com.android.application") }

android {
    namespace = "com.telepromptnatural.app"
    compileSdk = 34
    // a mesma assinatura em toda versão, para a nova instalar por cima da antiga
    val chave = File(System.getProperty("user.home"), "assinatura/tp.keystore")
    if (chave.exists()) signingConfigs.getByName("debug").storeFile = chave
    defaultConfig {
        applicationId = "com.telepromptnatural.app"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String?)?.toInt() ?: 1
        versionName = "1.6"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
