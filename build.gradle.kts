plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// Testler ekran görüntülerini ve ölçüm raporlarını Gradle'a bildirilmemiş klasörlere yazar.
// Test görevi önbellekten gelirse bu dosyalar oluşmaz ve sonraki denetimler boş klasör görür,
// bu yüzden testler her derlemede gerçekten çalışır.
subprojects {
    tasks.withType<Test>().configureEach {
        outputs.cacheIf("rapor dosyaları önbellekte tutulmaz") { false }
    }
}
