plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose) apply false
}

val ktlint by configurations.creating {
    attributes {
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
    }
}

dependencies {
    ktlint(libs.ktlint.cli)
}

// Explicit source selection also covers AGP's built-in Kotlin support.
val kotlinSources = fileTree(rootDir) {
    include("**/*.kt", "**/*.kts")
    exclude("**/build/**", ".gradle/**", ".kotlin/**")
}

fun registerKotlinStyleTask(name: String, format: Boolean) = tasks.register<JavaExec>(name) {
    group = "verification"
    description = if (format) "Format all Kotlin sources and build scripts" else "Check Kotlin formatting"
    classpath = ktlint
    mainClass.set("com.pinterest.ktlint.Main")
    inputs.files(kotlinSources, layout.projectDirectory.file("../.editorconfig"))
    workingDir = rootDir
    if (format) args("--format")
    // Glob patterns instead of a file list keep the command line under the Windows length limit.
    args("**/*.kt", "**/*.kts", "!**/build/**", "!.gradle/**", "!.kotlin/**")
}

registerKotlinStyleTask("ktlintCheck", format = false)
registerKotlinStyleTask("ktlintFormat", format = true)
