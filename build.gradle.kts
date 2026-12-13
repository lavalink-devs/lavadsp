import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import org.apache.tools.ant.filters.ReplaceTokens

plugins {
    `java-library`
    alias(libs.plugins.maven.publish.base)
}

val git = gitVersion()
logger.lifecycle("Version: ${git.version} (release: ${git.release})")

allprojects {
    group = "dev.lavalink.lavadsp"
    version = git.version

    apply(plugin = "java-library")
    apply(plugin = "com.vanniktech.maven.publish.base")

    tasks.withType<JavaCompile>().configureEach {
        options.release = 11
        options.encoding = "UTF-8"
    }

    testing {
        suites {
            named<JvmTestSuite>("test") {
                useJUnitJupiter(rootProject.libs.versions.junit)
                dependencies {
                    runtimeOnly(rootProject.libs.slf4j.simple)
                }
                targets.configureEach {
                    testTask {
                        // CI sets this where the natives were built, so a native that fails to load fails the build
                        // instead of skipping the tests
                        environment("LAVADSP_REQUIRE_NATIVES", providers.environmentVariable("LAVADSP_REQUIRE_NATIVES").getOrElse(""))
                        testLogging {
                            events("passed", "skipped", "failed")
                            showStandardStreams = true
                        }
                    }
                }
            }
        }
    }

    publishing {
        val mavenUsername = providers.gradleProperty("MAVEN_USERNAME").orNull
        val mavenPassword = providers.gradleProperty("MAVEN_PASSWORD").orNull
        if (!mavenUsername.isNullOrEmpty() && !mavenPassword.isNullOrEmpty()) {
            repositories {
                maven(if (git.release) "https://maven.lavalink.dev/releases" else "https://maven.lavalink.dev/snapshots") {
                    name = "lavalink"
                    credentials {
                        username = mavenUsername
                        password = mavenPassword
                    }
                }
            }
        } else {
            logger.lifecycle("Not publishing ${project.name} to maven.lavalink.dev because credentials are not set")
        }
    }

    configure<MavenPublishBaseExtension> {
        configure(JavaLibrary(JavadocJar.Javadoc()))

        if (!providers.gradleProperty("mavenCentralUsername").orNull.isNullOrEmpty() &&
            !providers.gradleProperty("mavenCentralPassword").orNull.isNullOrEmpty()) {
            publishToMavenCentral(automaticRelease = false)
            if (git.release) {
                signAllPublications()
            }
        } else {
            logger.lifecycle("Not publishing ${project.name} to Maven Central because credentials are not set")
        }

        pom {
            name = project.name
            description = if (project == rootProject) "Audio filters for lavaplayer" else "Native library loader with CPU feature detection"
            url = "https://github.com/lavalink-devs/lavadsp"

            licenses {
                license {
                    name = "The Apache License, Version 2.0"
                    url = "https://github.com/lavalink-devs/lavadsp/blob/master/LICENSE"
                }
            }

            developers {
                developer {
                    id = "natanbc"
                    name = "natanbc"
                    url = "https://github.com/natanbc"
                }
            }

            scm {
                url = "https://github.com/lavalink-devs/lavadsp/"
                connection = "scm:git:git://github.com/lavalink-devs/lavadsp.git"
                developerConnection = "scm:git:ssh://git@github.com/lavalink-devs/lavadsp.git"
            }
        }
    }
}

dependencies {
    api(projects.nativeLoader)
    implementation(libs.slf4j)
    compileOnly(libs.lavaplayer)
}

// Fills in DspInfo.VERSION & DspInfo.COMMIT_HASH
val dspInfoTokens = mapOf("VERSION" to git.version, "COMMIT_HASH" to git.commit)
val sourcesForRelease = tasks.register<Sync>("sourcesForRelease") {
    inputs.properties(dspInfoTokens)
    from("src/main/java")
    into(layout.buildDirectory.dir("filteredSrc"))
    filteringCharset = "UTF-8"
    filter<ReplaceTokens>("tokens" to dspInfoTokens)
}

tasks.compileJava {
    setSource(sourcesForRelease)
}

tasks.named<Jar>("sourcesJar") {
    val tokens = dspInfoTokens // the configuration cache can't store references to the script
    inputs.properties(tokens)
    filesMatching("**/DspInfo.java") {
        filter<ReplaceTokens>("tokens" to tokens)
    }
}

// Native binaries are built by .github/workflows/build-natives.yml and downloaded into
// src/main/resources/natives (timescale) & native-loader/src/main/resources/natives (detector)
// before publishing. Local & JitPack builds without them bundle the natives of the last release instead.
bundleFallbackNatives(
    project,
    libs.versions.lavadsp.fallback.get(),
    listOf(
        "darwin", "darwin-aarch64", "darwin-x86-64",
        "linux-x86-64", "linux-x86", "linux-arm", "linux-aarch64",
        "linux-musl-x86-64", "linux-musl-aarch64", "linux-bionic-aarch64",
        "win-x86-64", "win-x86", "win-aarch64",
    ),
)
bundleFallbackNatives(
    project(":native-loader"),
    libs.versions.native.loader.fallback.get(),
    listOf(
        "darwin", "darwin-x86-64",
        "linux-x86-64", "linux-x86", "linux-arm", "linux-aarch64",
        "linux-musl-x86-64", "linux-musl-aarch64", "linux-bionic-aarch64",
        "win-x86-64", "win-x86",
    ),
)

fun bundleFallbackNatives(project: Project, fallbackVersion: String, requiredTargets: List<String>) = with(project) {
    val builtNativesDir = file("src/main/resources/natives")
    val projectName = name

    // The last release, published as dev.arbjerg before lavadsp moved to dev.lavalink.lavadsp
    val fallbackNatives = configurations.dependencyScope("fallbackNatives")
    val fallbackNativesPath = configurations.resolvable("fallbackNativesPath") {
        extendsFrom(fallbackNatives.get())
        isTransitive = false
    }
    dependencies.add(fallbackNatives.name, "dev.arbjerg:$projectName:$fallbackVersion@jar")

    // Decided when the task runs: the configuration cache does not notice natives appearing in builtNativesDir
    tasks.named<ProcessResources>("processResources") {
        from(provider { zipTree(fallbackNativesPath.get().singleFile) }) {
            include("natives/**")
            exclude { builtNativesDir.walkTopDown().any { file -> file.isFile } }
        }
        doFirst {
            if (builtNativesDir.walkTopDown().none { it.isFile }) {
                logger.lifecycle("No natives in $builtNativesDir, bundling $projectName $fallbackVersion instead")
            }
        }
    }

    // Never publish a jar that misses natives for a platform
    tasks.withType<PublishToMavenRepository>().configureEach {
        doFirst {
            val missing = requiredTargets.filter { builtNativesDir.resolve(it).listFiles().isNullOrEmpty() }
            if (missing.isNotEmpty()) {
                throw GradleException("Refusing to publish $projectName, missing natives for: $missing")
            }
        }
    }
}

/** The version of this build: the tag on a clean HEAD (a release), otherwise `<commit>-SNAPSHOT`. */
data class GitVersion(val version: String, val release: Boolean, val commit: String)

fun gitVersion(): GitVersion {
    fun git(vararg args: String): String? = try {
        val exec = providers.exec {
            commandLine("git", *args)
            isIgnoreExitValue = true
        }
        if (exec.result.get().exitValue == 0) exec.standardOutput.asText.get().trim() else null
    } catch (e: Exception) {
        null // no git, e.g. a source archive
    }

    val commit = git("rev-parse", "HEAD") ?: "unknown"
    val tag = git("describe", "--tags", "--exact-match", "HEAD")
    // CI checkouts can look dirty (downloaded natives), they never have local changes
    val clean = providers.environmentVariable("CI").isPresent || git("status", "--porcelain").isNullOrEmpty()
    if (!clean) {
        logger.lifecycle("Git state is dirty, version is a snapshot.")
    }

    val release = tag != null && clean
    return GitVersion(if (release) tag!! else "$commit-SNAPSHOT", release, commit)
}
