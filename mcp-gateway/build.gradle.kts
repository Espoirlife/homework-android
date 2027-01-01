import org.gradle.api.tasks.bundling.Compression
import java.security.MessageDigest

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

tasks.register<JavaExec>("linuxCliTest") {
    dependsOn("testClasses", "linuxFatJar")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.hwt.gateway.LinuxCliTestKt")
    doFirst { args(linuxFatJar.get().archiveFile.get().asFile.absolutePath) }
}

tasks.check {
    dependsOn("smokeTest", "linuxCliTest")
}

// ---- Linux CLI 发行包：纯 Java（不含 JRE、JNA），stdio，POSIX 权限保护 ----

val linuxVersion = "0.2.0"
val linuxBundleDir = layout.buildDirectory.dir("linux/bundle")
val linuxArchiveBase = "homework-mcp-$linuxVersion-linux-cli"

val linuxFatJar by tasks.registering(Jar::class) {
    dependsOn("classes", ":homework-core:jar")
    archiveFileName.set("homework-mcp.jar")
    destinationDirectory.set(layout.buildDirectory.dir("linux/fat-jar"))
    manifest { attributes("Main-Class" to "com.hwt.gateway.LinuxCli") }
    val runtimeFiles = configurations.runtimeClasspath
    from({ sourceSets.main.get().output })
    from({
        runtimeFiles.get().files
            .filter { it.isFile && !it.name.startsWith("jna") }
            .map { zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

val linuxBundle by tasks.registering(Sync::class) {
    dependsOn(linuxFatJar)
    into(linuxBundleDir.map { it.dir("homework-mcp") })

    from(linuxFatJar.map { it.archiveFile.get().asFile }) { into("lib") }
    from("src/dist/homework-mcp") {
        filter { line -> line.replace("\r\n", "\n") }
        filePermissions { unix("755") }
    }
    from("src/dist/README.md") { filePermissions { unix("644") } }
    from("../LICENSE") { filePermissions { unix("644") } }
    from("Apache-2.0.txt") { filePermissions { unix("644") } }
    from("THIRD-PARTY-LINUX.txt") { rename { "THIRD-PARTY.txt" }; filePermissions { unix("644") } }
    dirPermissions { unix("755") }

    // 强制把入口脚本写成 LF 行尾（避免在 Windows 构建后 CRLF 导致 Linux /bin/sh 报错）。
    doLast {
        val script = linuxBundleDir.get().file("homework-mcp/homework-mcp").asFile
        val lf = script.readText(Charsets.UTF_8).replace("\r\n", "\n")
        script.writeBytes(lf.toByteArray(Charsets.UTF_8))
    }
}

val packageLinuxCli by tasks.registering(Tar::class) {
    dependsOn(linuxBundle)
    archiveFileName.set("$linuxArchiveBase.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("linux"))
    compression = Compression.GZIP
    from(linuxBundleDir.map { it.dir("homework-mcp") }) { into("homework-mcp") }
    // Tar 内保留可执行权限；在支持 POSIX 的系统上构建或解压后即为 0755。
    filesMatching("homework-mcp") { permissions { unix("755") } }
    dirPermissions { unix("755") }
}

val linuxChecksums by tasks.registering {
    dependsOn(packageLinuxCli)
    val archive = packageLinuxCli.flatMap { it.archiveFile }
    val checksum = layout.buildDirectory.file("linux/SHA256SUMS.txt")
    inputs.file(archive)
    outputs.file(checksum)
    doLast {
        val file = archive.get().asFile
        val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { b -> "%02x".format(b) }
        checksum.get().asFile.writeText("$digest  ${file.name}\n", Charsets.UTF_8)
    }
}

/** 本次 Release 需要上传的资产：安装包、校验和与在线安装脚本。 */
val linuxInstallBundle by tasks.registering(Sync::class) {
    dependsOn(packageLinuxCli, linuxChecksums)
    into(layout.buildDirectory.dir("linux/install"))
    from(linuxChecksums.map { it.outputs.files.singleFile }) { filePermissions { unix("644") } }
    from("../install.sh") {
        filter { line -> line.replace("\r\n", "\n") }
        filePermissions { unix("755") }
    }
    doLast {
        for (name in listOf("install.sh", "SHA256SUMS.txt")) {
            val file = layout.buildDirectory.dir("linux/install").get().file(name).asFile
            if (name.endsWith(".sh")) file.writeBytes(file.readText(Charsets.UTF_8).replace("\r\n", "\n").toByteArray(Charsets.UTF_8))
        }
    }
}

tasks.register("verifyLinuxPackage") {
    dependsOn(packageLinuxCli, linuxChecksums, linuxInstallBundle, "linuxCliTest")
    val archive = packageLinuxCli.flatMap { it.archiveFile }
    val checksum = layout.buildDirectory.file("linux/SHA256SUMS.txt")
    doLast {
        val proc = ProcessBuilder("tar", "-tzvf", archive.get().asFile.absolutePath).redirectErrorStream(true).start()
        val text = proc.inputStream.bufferedReader().readText().replace("\r\n", "\n")
        check(proc.waitFor() == 0) { text }
        check("homework-mcp/homework-mcp\n" in text) { text }
        val line = text.lineSequence().first { it.trimEnd().endsWith("homework-mcp/homework-mcp") }
        check(line.startsWith("-rwxr-xr-x")) { "入口脚本缺少可执行权限: $line" }
        check(!text.contains("jna")) { "Linux 包不应包含 JNA: $text" }
        val sum = checksum.get().asFile.readText(Charsets.UTF_8).trim()
        check(sum.endsWith("  ${archive.get().asFile.name}") && sum.substringBefore(" ").length == 64) { "Invalid SHA256SUMS: $sum" }
    }
}
