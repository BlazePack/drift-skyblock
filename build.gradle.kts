import java.util.Properties

plugins {
    kotlin("jvm") version "2.5.0"
    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"
    id("maven-publish")
}

val modProps = Properties().apply {
    file("mod.properties").inputStream().use { load(it) }
}

val modId: String = modProps.getProperty("id")
val modName: String = modProps.getProperty("name")
val modDescription: String = modProps.getProperty("description")
val modVersion: String = modProps.getProperty("version")
val modGroup: String = modProps.getProperty("group")

version = modVersion
group = modGroup

base {
    archivesName.set(modId)
}

repositories {
    mavenCentral()
    // Resourceful Config (settings screen), same library SkyOcean uses for its config UI.
    maven("https://maven.teamresourceful.com/repository/maven-public/") {
        content {
            includeGroupAndSubgroups("com.teamresourceful")
            includeGroupAndSubgroups("earth.terrarium")
        }
    }
    maven {
        name = "covers1624"
        url = uri("https://nexus.covers1624.net/repository/maven-hosted/")
    }
}

loom {
    mods {
        create(modId) {
            sourceSet(sourceSets["main"])
        }
    }

    runs {
        getByName("client") {
            configName = "Minecraft Client (Drift + Microsoft login)"
            // DevLogin: https://github.com/covers1624/DevLogin — first run prints a Microsoft link in the terminal
            mainClass.set("net.covers1624.devlogin.DevLogin")
            programArg("--launch_target")
            programArg("net.fabricmc.loader.impl.launch.knot.KnotClient")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    include(implementation("org.xerial:sqlite-jdbc:3.46.1.3")!!)
    // Settings GUI: Resourceful Config + its Kotlin DSL, bundled into the Drift JAR.
    include(implementation("com.teamresourceful.resourcefulconfig:resourcefulconfig-fabric-${property("minecraft_version")}:${property("resourceful_config_version")}")!!)
    include(implementation("com.teamresourceful.resourcefullib:resourcefullib-fabric-${property("minecraft_version")}:${property("resourceful_lib_version")}")!!)
    include(implementation("earth.terrarium.olympus:olympus-fabric-${property("minecraft_version")}:${property("olympus_version")}")!!)
    include(implementation("com.teamresourceful.resourcefulconfigkt:resourcefulconfigkt-26.1-rc-1:${property("resourceful_config_kt_version")}")!!)
    // Microsoft login for ./gradlew runClient (dev only — not bundled in release JAR)
    localRuntime("net.covers1624:DevLogin:0.1.0.5")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}

kotlin {
    jvmToolchain(25)
}

tasks.processResources {
    inputs.properties(
        mapOf(
            "version" to modVersion,
            "mod_id" to modId,
            "mod_name" to modName,
            "mod_description" to modDescription,
        ),
    )

    filesMatching("fabric.mod.json") {
        expand(
            mapOf(
                "version" to modVersion,
                "mod_id" to modId,
                "mod_name" to modName,
                "mod_description" to modDescription,
            ),
        )
    }

    from("mod.properties") {
        into(".")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.jar {
    from("LICENSE") {
        rename { "${it}_${modId}" }
    }
}

// Short aliases: ./gradlew r  (run client)  ·  ./gradlew b  (build)
tasks.register("r") {
    group = "drift"
    description = "Run Minecraft client (alias for runClient)"
    dependsOn("runClient")
}

tasks.register("b") {
    group = "drift"
    description = "Build mod JAR (alias for build)"
    dependsOn("build")
}
