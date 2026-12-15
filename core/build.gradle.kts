plugins {
    id("java-library")
    id("org.jetbrains.kotlin.jvm")
}

val gdxVersion = "1.14.2"

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    api("com.badlogicgames.gdx:gdx:$gdxVersion")

    testImplementation("junit:junit:4.13.2")
}
