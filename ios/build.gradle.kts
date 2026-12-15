plugins {
    id("org.jetbrains.kotlin.jvm")
    id("robovm")
}

val gdxVersion = "1.14.2"
val roboVMVersion = "3.0.2"

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

robovm {
    archs = "arm64"
}

dependencies {
    implementation(project(":core"))
    implementation("com.mobidevelop.robovm:robovm-rt:$roboVMVersion")
    implementation("com.mobidevelop.robovm:robovm-cocoatouch:$roboVMVersion")
    implementation("com.badlogicgames.gdx:gdx-backend-robovm:$gdxVersion")
    implementation("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-ios")
}
