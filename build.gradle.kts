plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20"
}

// Android manifest hökman gerek: Gradle ony build wagtynda özi döredýär
val gen = layout.buildDirectory.dir("gen").get().asFile.apply { mkdirs() }
val manifest = gen.resolve("AndroidManifest.xml").apply {
    writeText("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">
<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>
<queries><intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent></queries>
<application android:largeHeap="true" android:label="APK Editor Pro" android:allowBackup="false" android:theme="@android:style/Theme.Material.NoActionBar">
<activity android:name="com.beehepbe.apkeditor.MainActivity" android:exported="true" android:windowSoftInputMode="adjustResize" android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|uiMode">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>""")
}
val keepRules = gen.resolve("rules.pro").apply {
    writeText("-keep class com.android.apksig.** { *; }\n-keepattributes *Annotation*,Signature,InnerClasses\n-dontwarn com.android.apksig.**\n-dontwarn javax.naming.**\n-keep class com.android.tools.smali.** { *; }\n-keep class org.antlr.** { *; }\n-dontwarn **\n")
}

android {
    namespace = "com.beehepbe.apkeditor"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.beehepbe.apkeditor"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"
        ndk { abiFilters += "arm64-v8a" }
    }
    sourceSets["main"].manifest.srcFile(manifest)
    sourceSets["main"].java.srcDirs("src")
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), keepRules)
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/INDEX.LIST", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("com.android.tools.build:apksig:8.13.0")
    implementation("com.android.tools.smali:smali:3.0.3")
    implementation("com.android.tools.smali:smali-baksmali:3.0.3")
}
