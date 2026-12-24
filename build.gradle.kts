plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
    application
}

group = "com.helltar"
version = "1.2.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.tgbots.module) { exclude("org.telegram", "telegrambots-webhook") }
    implementation(libs.heartbeat)
    implementation(libs.bundles.ktor)
    implementation(libs.bundles.exposed)
    implementation(libs.hikaricp)
    runtimeOnly(libs.postgresql)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.dotenv.kotlin)
    implementation(libs.kotlin.logging.jvm)
    runtimeOnly(libs.logback.classic)
    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.testcontainers)
}

application {
    mainClass.set("com.helltar.aibot.MainKt")
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
}
