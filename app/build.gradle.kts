plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
  namespace = "com.olah.video"; compileSdk = 34
  defaultConfig { applicationId = "com.olah.video"; minSdk = 29; targetSdk = 34; versionCode = 1; versionName = "0.1" }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  val m = "1.4.1"
  implementation("androidx.media3:media3-transformer:$m")
  implementation("androidx.media3:media3-effect:$m")
  implementation("androidx.media3:media3-common:$m")
}
