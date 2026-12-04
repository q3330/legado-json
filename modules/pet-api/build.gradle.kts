import org.apache.tools.ant.filters.FixCrLfFilter

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "io.legado.pet.api"
    compileSdk = 36

    defaultConfig {
        minSdk = 33
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

apply(from = "verify-abi.gradle")

// This distribution is the entire build-time dependency of an independently authored pet.
tasks.register<Zip>("exportPetSdk") {
    dependsOn("verifyPetAbi")
    archiveFileName.set("pet-sdk-2.1.0.zip")
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("outputs/pet-sdk"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    from({ zipTree(layout.buildDirectory.file("outputs/aar/pet-api-release.aar").get().asFile) }) {
        include("classes.jar")
        into("lib")
        rename { "pet-api-2.0.0.jar" }
    }
    from(rootProject.file("plugins/sdk")) { exclude("**/build/**", "**/.gradle/**", "**/local.properties") }
    from(rootProject.file("plugins/README.md"))
    from(file("api-v2.txt")) { into("lib") }
    from(rootProject.file("gradle/wrapper")) { into("gradle/wrapper") }
    from(rootProject.file("gradlew.bat"))
    from(rootProject.file("gradlew")) {
        filter(mapOf("eol" to FixCrLfFilter.CrLf.newInstance("lf")), FixCrLfFilter::class.java)
        filePermissions { unix("rwxr-xr-x") }
    }
}
