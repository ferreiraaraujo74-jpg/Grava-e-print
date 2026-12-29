plugins { id("com.android.application") }

android {
    namespace = "com.gravavoz.app"
    compileSdk = 34
    // a mesma assinatura em toda versão, para a nova instalar por cima da antiga
    val chave = File(System.getProperty("user.home"), "assinatura/gv.keystore")
    if (chave.exists()) signingConfigs.getByName("debug").storeFile = chave
    defaultConfig {
        applicationId = "com.gravavoz.app"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String?)?.toInt() ?: 1
        versionName = "2.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
