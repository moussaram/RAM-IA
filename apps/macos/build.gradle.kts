plugins { application }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies { implementation(project(":desktop-ui")) }
application { mainClass.set("com.ramia.desktop.RamDesktopMain") }
tasks.jar { archiveBaseName.set("RAM-IA-macOS") }
val macHost = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
fun packageMac(taskName: String, packageType: String) = tasks.register<Exec>(taskName) {
    dependsOn(tasks.installDist)
    onlyIf { macHost }
    doFirst {
        val libDir = layout.buildDirectory.dir("install/macos/lib").get().asFile
        val jarName = tasks.jar.get().archiveFile.get().asFile.name
        val dest = layout.buildDirectory.dir("distributions").get().asFile
        dest.mkdirs()
        commandLine("jpackage", "--type", packageType, "--name", "RAM IA", "--app-version", "0.1.0",
            "--input", libDir.absolutePath, "--main-jar", jarName, "--main-class", "com.ramia.desktop.RamDesktopMain",
            "--dest", dest.absolutePath, "--vendor", "RAM IA", "--mac-package-identifier", "com.ramia.desktop")
    }
}
packageMac("packageAppImage", "app-image")
packageMac("packageDmg", "dmg")
