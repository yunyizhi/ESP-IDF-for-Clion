import java.io.File

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.18.1"
}

group = "org.btik"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    maven {
        url = uri("https://maven.aliyun.com/repository/public/")
        url = uri("https://oss.sonatype.org/content/repositories/snapshots/")
    }
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
        marketplace()
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    implementation("com.fazecast:jSerialComm:2.11.4")
    intellijPlatform {
        clion("2026.3") { useInstaller = false }
        bundledPlugins(
            "com.intellij.clion",
            "com.intellij.cmake",
            "com.intellij.xml",
            "com.intellij.clion.embedded",
            "com.jetbrains.sh",
            "org.jetbrains.plugins.terminal",
            "com.intellij.nativeDebug",
            "com.intellij.mcpServer"
        )
        bundledModule("com.intellij.modules.jcef")
        pluginVerifier()
    }
}

intellijPlatform {
    pluginConfiguration {
        version = providers.gradleProperty("pluginVersion")

        val changeNoteHtml = "./change_note.html"
        val changeNoteFile = File(changeNoteHtml)

        if (changeNoteFile.exists()) {
            val fileContent = changeNoteFile.readText()
            val bodyRegex = Regex("<body>(.*?)</body>", RegexOption.DOT_MATCHES_ALL)
            val bodyContent = bodyRegex.find(fileContent)?.groupValues?.get(1)?.trim() ?: ""
            changeNotes = bodyContent
        } else {
            println("Error: File '$changeNoteHtml' does not exist.")
        }



        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = providers.gradleProperty("pluginUntilBuild")
        }
    }

    signing {
        certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
        privateKey = providers.environmentVariable("PRIVATE_KEY")
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
        // The pluginVersion is based on the SemVer (https://semver.org) and supports pre-release labels, like 2.1.7-alpha.3
        // Specify pre-release label to publish the plugin in a custom Release Channel automatically. Read more:
        // https://plugins.jetbrains.com/docs/intellij/deployment.html#specifying-a-release-channel
        channels = providers.gradleProperty("pluginVersion")
            .map { listOf(it.substringAfter('-', "").substringBefore('.').ifEmpty { "default" }) }
    }

    pluginVerification {
        ides {
            // 用当前目标平台（CLion 2026.3 正式版）校验
            current()
        }
    }
}


tasks {
    wrapper {
        gradleVersion = providers.gradleProperty("gradleVersion").get()
    }
}

// ---------- 文档（VitePress） ----------
// 用户指导手册在 docs/，由 GitHub Actions 构建并发布到 GitHub Pages，产物不入库。
val docsDir = layout.projectDirectory.dir("docs")
val docsNpmCommand = if (System.getProperty("os.name").lowercase().contains("win")) "npm.cmd" else "npm"

tasks.register<Exec>("docsInstall") {
    group = "docs"
    description = "Run npm install in docs/"
    workingDir = docsDir.asFile
    commandLine(docsNpmCommand, "install")
    inputs.file(docsDir.file("package.json"))
    outputs.dir(docsDir.dir("node_modules"))
}

tasks.register<Exec>("docsDev") {
    group = "docs"
    description = "Start the docs dev server (http://localhost:5173)"
    workingDir = docsDir.asFile
    commandLine(docsNpmCommand, "run", "dev")
}

tasks.register<Exec>("docsBuild") {
    group = "docs"
    description = "Build the docs site into docs/.vitepress/dist"
    dependsOn("docsInstall")
    workingDir = docsDir.asFile
    commandLine(docsNpmCommand, "run", "build")
    outputs.dir(docsDir.dir(".vitepress/dist"))
}

// ---------- Vite Frontend Build ----------
val webSizeDir = layout.projectDirectory.dir("web-size")
val npmCommand = if (System.getProperty("os.name").lowercase().contains("win")) "npm.cmd" else "npm"

tasks.register<Exec>("webSizeInstall") {
    group = "web"
    description = "Run npm install in web-size/"
    workingDir = webSizeDir.asFile
    commandLine(npmCommand, "install")
    inputs.file(webSizeDir.file("package.json"))
    outputs.dir(webSizeDir.dir("node_modules"))
}

tasks.register<Exec>("webSizeBuild") {
    group = "web"
    description = "Build Vue frontend with Vite"
    dependsOn("webSizeInstall")
    workingDir = webSizeDir.asFile
    commandLine(npmCommand, "run", "build")
    inputs.dir(webSizeDir.dir("src"))
    inputs.file(webSizeDir.file("index.html"))
    inputs.file(webSizeDir.file("vite.config.js"))
    outputs.dir(layout.projectDirectory.dir("src/main/resources/web"))
}

tasks.named("processResources") {
    dependsOn("webSizeBuild")
}

tasks.register<Delete>("webSizeClean") {
    group = "web"
    description = "Clean Vite build output"
    delete(layout.projectDirectory.dir("src/main/resources/web"))
}