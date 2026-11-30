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

val regressionTestSources = sourceSets.create("regressionTest") {
  compileClasspath += sourceSets.main.get().compileClasspath
}
kotlin.target.compilations.named(regressionTestSources.name) {
  associateWith(kotlin.target.compilations.getByName("main"))
}

val regressionTest = tasks.register<JavaExec>("regressionTest") {
  description = "Runs the headless Forge registry and NBT regression checks."
  group = "verification"
  classpath = regressionTestSources.output + sourceSets.main.get().output + regressionTestSources.compileClasspath
  mainClass.set("ooen.RegressionTestLauncher")
  javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
  workingDir = layout.buildDirectory.dir("regression-test").get().asFile
  doFirst { workingDir.mkdirs() }
}

tasks.check { dependsOn(regressionTest) }

if (providers.gradleProperty("ooenClientSmoke").isPresent) {
  val clientSmokeSources = sourceSets.create("clientSmoke") {
    compileClasspath += sourceSets.main.get().compileClasspath
  }
  val clientSmokeJar = tasks.register<Jar>("clientSmokeJar") {
    archiveFileName.set("ooen-client-smoke.jar")
    destinationDirectory.set(layout.buildDirectory.dir("client-smoke"))
    from(clientSmokeSources.output)
  }
  tasks.named<com.gtnewhorizons.gtnhgradle.tasks.RunHotswappableMinecraftTask>("runClient25") {
    classpath(clientSmokeJar)
    enableHotswap.set(false)
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
  }
}

tasks.withType<AbstractArchiveTask>().configureEach {
  isPreserveFileTimestamps = false
  isReproducibleFileOrder = true
}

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

// Dependencies and fixtures for the iron trials are opt-in, never part of a normal build.
providers.gradleProperty("ooenProbe").orNull?.let { profile ->
  val probes =
      when (profile) {
        "materialslib",
        "jaopca" -> listOf(profile)
        "jaopca-baseline" -> listOf("jaopca")
        "both" -> listOf("materialslib", "jaopca")
        else ->
            error("Unknown ooenProbe '$profile': use materialslib, jaopca, jaopca-baseline or both")
      }
  probes.forEach { apply(from = "probes/$it/probe.gradle") }
  val metal = providers.gradleProperty("ooenProbeMetal").getOrElse("iron")
  require(metal == "iron" || metal == "copper") { "ooenProbeMetal: use iron or copper" }
  tasks
      .withType<JavaExec>()
      .matching { it.name.startsWith("runClient") || it.name.startsWith("runServer") }
      .configureEach { systemProperty("ooen.probe.metal", metal) }
}
