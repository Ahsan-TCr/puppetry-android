plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

tasks.register("ensureDebugKeystore") {
    description = "Generates ~/.android/debug.keystore if it does not exist."
    group = "build setup"

    val keystoreFile = providers.systemProperty("user.home").map {
        file("$it/.android/debug.keystore")
    }

    outputs.file(keystoreFile)

    doLast {
        val target = keystoreFile.get()
        if (!target.exists()) {
            target.parentFile.mkdirs()
            val process = ProcessBuilder(
                "keytool",
                "-genkeypair",
                "-v",
                "-keystore", target.absolutePath,
                "-storepass", "android",
                "-alias", "androiddebugkey",
                "-keypass", "android",
                "-keyalg", "RSA",
                "-keysize", "2048",
                "-validity", "10000",
                "-dname", "CN=Android Debug,O=Android,C=US"
            )
                .redirectErrorStream(true)
                .start()

            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            if (exitCode != 0) {
                throw GradleException("Failed to generate debug keystore (exit $exitCode):\n$output")
            }
        }
    }
}
