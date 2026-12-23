plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    jacoco
}

// Firebase yalnızca app/google-services.json varsa etkinleşir (Firebase konsolundan indirilir, repoya girmez).
// Yoksa uygulama Firebase'siz derlenir ve çalışır; gruplar ve anonim katkı kapalı görünür.
val hasFirebase = file("google-services.json").exists()
if (hasFirebase) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

/**
 * Dış hesaplara bağlı ayarlar kodda tutulmaz. Sırasıyla şuradan okunur:
 * 1) ~/.gradle/gradle.properties ya da proje gradle.properties: kitapkaydir.<ad>=...
 * 2) Ortam değişkeni (CI gizli değişkenleri): KITAPKAYDIR_<AD>
 * Boşsa ilgili özellik kapalı kalır (uygulama yine çalışır).
 */
fun cfg(name: String, default: String = ""): String =
    (project.findProperty("kitapkaydir.$name") as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv("KITAPKAYDIR_" + name.uppercase())?.takeIf { it.isNotBlank() }
        ?: default

android {
    namespace = "com.kitapkaydir.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kitapkaydir.app"
        minSdk = 26
        targetSdk = 36
        // CI her sürümde artan bir sayı verir (telefondaki eski sürümün üstüne kurulabilsin diye).
        versionCode = cfg("versionCode", "8").toInt()
        versionName = "1.0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Haftalık katalog güncellemesinin adresi (ör. https://<proje>.web.app/catalog). Boşsa kapalı.
        buildConfigField("String", "CATALOG_URL", "\"${cfg("catalogUrl")}\"")
        buildConfigField("boolean", "HAS_FIREBASE", hasFirebase.toString())
        // V9: geri bildirim e-postasının alıcısı (Ekrem tanımlar; boşsa kullanıcı e-posta uygulamasında yazar).
        buildConfigField("String", "FEEDBACK_EMAIL", "\"${cfg("feedbackEmail")}\"")

        // AdMob uygulama kimliği manifest için zorunludur; tanımlı değilse Google'ın resmî TEST kimliği kullanılır.
        manifestPlaceholders["admobAppId"] = cfg("admobAppId", "ca-app-pub-3940256099942544~3347511713")
    }

    // Yayın imzası: anahtar dosyası ve parolalar yalnızca gizli değişkenlerden gelir, repoya girmez.
    val keystorePath = cfg("keystorePath")
    signingConfigs {
        // Repodaki herkese açık TEST anahtarı: CI'da her derleme aynı imzayı taşır, böylece yeni APK
        // telefondaki eskisinin üstüne kurulabilir. Gizli değildir; Play'e yükleme için kullanılamaz.
        getByName("debug") {
            storeFile = file("test-signing.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystorePath.isNotBlank()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = cfg("keystorePassword")
                keyAlias = cfg("keyAlias")
                keyPassword = cfg("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Geliştirmede her zaman Google'ın resmî test reklamları gösterilir.
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        }
        release {
            // Yayın sürümünde gerçek reklam birimi yoksa reklam hiç gösterilmez (test reklamı yayına çıkmaz).
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${cfg("admobBannerId")}\"")
            isMinifyEnabled = true
            isShrinkResources = true
            // Anahtar tanımlı değilse yayın derlemesi test imzasıyla imzalanır (kurulabilir ama Play'e yüklenemez).
            signingConfig = if (keystorePath.isNotBlank()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // CI, Robolectric'in Android çalışma ortamını önceden indirip önbelleğe alır ve bu klasörü verir;
            // böylece testler Maven Central'a gitmez (HTTP 429). Değişken yoksa Robolectric her zamanki gibi indirir.
            val robolectricDir = System.getenv("ROBOLECTRIC_DEPENDENCY_DIR")
            if (!robolectricDir.isNullOrBlank()) {
                all {
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", robolectricDir)
                }
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core:habit"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.androidx.work.runtime)
    // V3: ana ekran widget'ı (Jetpack Glance). Ağ kullanmaz.
    implementation(libs.glance.appwidget)
    implementation(libs.play.services.code.scanner)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.crashlytics)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.services.ads)
    implementation(libs.ump)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.glance.appwidget.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// V11.2: test kapsamı. Robolectric testleri JaCoCo ajanıyla çalışır; `kapsamRaporu` XML üretir,
// tools/kapsam/kapsam.py okur ve alt sınırı denetler (KARARLAR #93).
jacoco { toolVersion = "0.8.12" }

tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

tasks.register<JacocoReport>("kapsamRaporu") {
    description = "Birim ve Robolectric testlerinin satır kapsamı (XML)."
    reports {
        xml.required.set(true)
        html.required.set(false)
        csv.required.set(false)
    }
    val haric = listOf(
        "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
        "**/*_Impl*", "**/ComposableSingletons*",
    )
    classDirectories.setFrom(fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { exclude(haric) })
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(fileTree(layout.buildDirectory) { include("jacoco/testDebugUnitTest.exec") })
}
