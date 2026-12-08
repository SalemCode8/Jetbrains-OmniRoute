plugins {
    java
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
    id("org.jetbrains.intellij.platform") version "2.2.1"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild.set("243")
            untilBuild.set("263.*")
        }
    }
    pluginVerification {
        ides {
            ide(providers.gradleProperty("platformType").get(), providers.gradleProperty("platformVersion").get())
            ide("IC", "2025.2.6.5")
            ide("WS", "2026.3.1")
        }
    }
}

tasks.named<org.jetbrains.intellij.platform.gradle.tasks.SignPluginTask>("signPlugin") {
    certificateChain.set(providers.environmentVariable("OMNIROUTE_CERTIFICATE_CHAIN"))
    privateKey.set(providers.environmentVariable("OMNIROUTE_PRIVATE_KEY"))
    password.set(providers.environmentVariable("OMNIROUTE_PRIVATE_KEY_PASSWORD"))
}

tasks.named<org.jetbrains.intellij.platform.gradle.tasks.PublishPluginTask>("publishPlugin") {
    token.set(providers.environmentVariable("ORG_GRADLE_PROJECT_intellijPlatformPublishingToken"))
}

tasks.named<org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginSignatureTask>("verifyPluginSignature") {
    dependsOn("signPlugin")
    certificateChainFile.set(layout.file(providers.environmentVariable("OMNIROUTE_CERTIFICATE_CHAIN_FILE").map { File(it) }))
}

val acpRuntime by configurations.creating

dependencies {
    // Coroutines are supplied by the IntelliJ Platform at runtime.
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    }

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    intellijPlatform {
        create(providers.gradleProperty("platformType").get(), providers.gradleProperty("platformVersion").get())
    }

    acpRuntime("org.jetbrains.kotlin:kotlin-stdlib:2.1.0")
    acpRuntime("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
}

val prepareAcpRuntime by tasks.registering(Copy::class) {
    from(acpRuntime)
    into(layout.buildDirectory.dir("acp-lib"))
    doFirst {
        delete(layout.buildDirectory.dir("acp-lib"))
    }
}

tasks.buildPlugin {
    dependsOn(prepareAcpRuntime)
    from(layout.buildDirectory.dir("acp-lib")) {
        into("acp-lib")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.awt.headless", "true")
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.withType<org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask>().configureEach {
    jvmArgumentProviders.add {
        listOf("-Dide.no.platform.update=true")
    }
}
