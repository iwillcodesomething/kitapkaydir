plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.junit)
}

// V3 alışkanlık raporu, diğer ölçüm raporlarıyla birlikte önizleme sürümüne yüklenir.
tasks.test {
    systemProperty("kitapkaydir.reportDir", rootProject.file("app/build/outputs/screenshots").path)
}
