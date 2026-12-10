import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Módulo :core — Kotlin puro, sin dependencias de Android (RNF-05).
// Se prueba en la computadora con:  ./gradlew :core:test
plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}
