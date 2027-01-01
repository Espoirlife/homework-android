plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":mcp-gateway"))
    implementation(project(":homework-core"))
    implementation(libs.gson)
    implementation("com.formdev:flatlaf:3.6.2")
}

application { mainClass.set("com.hwt.desktop.DesktopKt") }

tasks.register<JavaExec>("smokeTest") {
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.hwt.desktop.DesktopTestKt")
}
tasks.check { dependsOn("smokeTest") }

val windowsIcon by tasks.registering(JavaExec::class) {
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.hwt.desktop.IconKt")
    val icon = layout.buildDirectory.file("homework.ico")
    outputs.file(icon)
    args(icon.get().asFile.absolutePath)
}
tasks.installDist { dependsOn(windowsIcon) }
