plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":homework-core"))
    implementation(libs.gson)
    implementation(libs.okhttp)
    implementation("net.java.dev.jna:jna-platform:5.6.0")
}

application { mainClass.set("com.hwt.gateway.MainKt") }

tasks.register<JavaExec>("smokeTest") {
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.hwt.gateway.SmokeTestKt")
}
tasks.check { dependsOn("smokeTest") }
