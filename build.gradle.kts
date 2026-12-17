plugins {
    id("com.gtnewhorizons.gtnhconvention")
    kotlin("jvm")
}

kotlin {
    // Match GTNH's Java compile target; JvmDowngrader targets Java 8 for distribution.
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
}

dependencies {
    compileOnly(kotlin("stdlib"))
}

val regressionTestSources =
    sourceSets.create("regressionTest") {
        compileClasspath += sourceSets.main.get().compileClasspath
    }

kotlin.target.compilations.named(regressionTestSources.name) {
    associateWith(kotlin.target.compilations.getByName("main"))
}

val regressionTest =
    tasks.register<JavaExec>("regressionTest") {
        description = "Runs the headless Forge registry and NBT regression checks."
        group = "verification"
        classpath =
            regressionTestSources.output +
            sourceSets.main.get().output +
            regressionTestSources.compileClasspath
        mainClass.set("ooen.RegressionTestLauncher")
        javaLauncher.set(
            javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) },
        )
        workingDir =
            layout.buildDirectory
                .dir("regression-test")
                .get()
                .asFile
        doFirst { workingDir.mkdirs() }
    }

tasks.check { dependsOn(regressionTest) }

if (providers.gradleProperty("ooenClientSmoke").isPresent) {
    val clientSmokeSources =
        sourceSets.create("clientSmoke") {
            compileClasspath += sourceSets.main.get().compileClasspath
        }
    dependencies {
        val smokeRuntime = clientSmokeSources.runtimeOnlyConfigurationName
        // Resolve Forgelin and GTNHLib's runtime libraries through Gradle for CI.
        for (module in listOf("stdlib", "stdlib-jdk7", "stdlib-jdk8", "reflect")) {
            add(smokeRuntime, kotlin(module))
        }
        for (module in listOf("coroutines-core", "serialization-core")) {
            add(smokeRuntime, "org.jetbrains.kotlinx:kotlinx-$module:1.11.0@jar")
            add(smokeRuntime, "org.jetbrains.kotlinx:kotlinx-$module-jvm:1.11.0")
        }
        add(smokeRuntime, "org.jetbrains.kotlinx:kotlinx-coroutines-jdk8:1.11.0")
        add(smokeRuntime, "com.github.GTNewHorizons:DataFixerUpper-J8:10.0.21-2:preshadow")
    }
    val clientSmokeJar =
        tasks.register<Jar>("clientSmokeJar") {
            archiveFileName.set("ooen-client-smoke.jar")
            destinationDirectory.set(layout.buildDirectory.dir("client-smoke"))
            from(clientSmokeSources.output)
        }
    tasks.named<com.gtnewhorizons.gtnhgradle.tasks.RunHotswappableMinecraftTask>("runClient25") {
        classpath(
            clientSmokeJar,
            configurations.named(clientSmokeSources.runtimeClasspathConfigurationName),
        )
        enableHotswap.set(false)
        javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

val projectLicense = layout.projectDirectory.file("LICENSE")

tasks.processResources { from(projectLicense) }

tasks.named<Jar>("sourcesJar") { from(projectLicense) }

configure<com.diffplug.gradle.spotless.SpotlessExtension> {
    kotlin {
        // The inherited ktfmt 0.39 cannot parse GraalVM's JDK 25 version string.
        clearSteps()
        toggleOffOn()
        ktfmt().kotlinlangStyle()
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
    }
}
