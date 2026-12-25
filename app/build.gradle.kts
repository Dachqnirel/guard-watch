plugins { id("com.android.application") }
android {
    namespace = "su.dachqnirel.guardwatch"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "su.dachqnirel.guardwatch"
        minSdk = 26
        targetSdk = 33
        versionCode = 5
        versionName = "1.4"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation("io.github.iamr0s:Dhizuku-API:2.8.0")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
}
