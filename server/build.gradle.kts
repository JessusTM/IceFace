
// Configures the Java server, its dependencies and the generation of Slice code.

// Java application execution and automatic Slice compilation
plugins {
    id("application")
    id("com.zeroc.slice-tools") version "3.8.3"
}

// Repository used to download Java dependencies
repositories {
    mavenCentral()
}

// ZeroC Ice library used for remote communication
dependencies {
    implementation("com.zeroc:ice:3.8.3")
    implementation(files("/usr/share/java/opencv.jar"))
}

// Java version used to compile and run the server
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

// Location of the shared Slice contract used by the client and server
sourceSets {
    main {
        slice {
            srcDirs("../slice")
        }
    }
}

// Main class executed when starting the server
application {
    mainClass = "iceface.server.Server"
}
