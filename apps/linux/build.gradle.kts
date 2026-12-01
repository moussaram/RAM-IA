plugins { application }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies { implementation(project(":desktop-ui")) }
application { mainClass.set("com.ramia.desktop.RamDesktopMain") }
tasks.jar { archiveBaseName.set("RAM-IA-Linux") }
val linuxHost = System.getProperty("os.name").lowercase().contains("linux")
fun packageLinux(taskName: String, packageType: String) = tasks.register<Exec>(taskName) {
    dependsOn(tasks.installDist)
    onlyIf { linuxHost }
    doFirst {
        val libDir=layout.buildDirectory.dir("install/linux/lib").get().asFile
        val jarName=tasks.jar.get().archiveFile.get().asFile.name
        val dest=layout.buildDirectory.dir("distributions").get().asFile; dest.mkdirs()
        commandLine("jpackage","--type",packageType,"--name","RAM-IA","--app-version","0.1.0",
            "--input",libDir.absolutePath,"--main-jar",jarName,"--main-class","com.ramia.desktop.RamDesktopMain",
            "--dest",dest.absolutePath,"--vendor","RAM IA")
    }
}
packageLinux("packageDeb","deb")
packageLinux("packageRpm","rpm")
tasks.register<Exec>("packageAppImage") {
    dependsOn(tasks.installDist); onlyIf { linuxHost }
    doFirst {
        val libDir=layout.buildDirectory.dir("install/linux/lib").get().asFile
        val jarName=tasks.jar.get().archiveFile.get().asFile.name
        val dest=layout.buildDirectory.dir("distributions").get().asFile; dest.mkdirs()
        commandLine("jpackage","--type","app-image","--name","RAM-IA","--app-version","0.1.0",
            "--input",libDir.absolutePath,"--main-jar",jarName,"--main-class","com.ramia.desktop.RamDesktopMain",
            "--dest",dest.absolutePath,"--vendor","RAM IA")
    }
}
