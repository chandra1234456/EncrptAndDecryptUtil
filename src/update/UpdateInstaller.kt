package update

import java.io.File

/**
 * Step 3: hand the VERIFIED .msi to Windows Installer once this process has exited, then relaunch the app.
 * Only a .msi inside our own updates folder is ever executed.
 */
object UpdateInstaller {

    fun launch(msi: File) {
        val updatesDir = AppPaths.updatesDir.canonicalFile
        val pkg = msi.canonicalFile
        if (pkg.parentFile != updatesDir || !pkg.name.endsWith(".msi") || !pkg.isFile)
            throw UpdateException("Refusing to run an unexpected file")

        val exe = AppPaths.launcherExe?.canonicalFile
        val script = File(updatesDir, "apply-update.cmd")
        // paths go into a .cmd file: refuse characters that cmd.exe would interpret
        val unsafe = Regex("""["%&^!<>|]""")
        listOfNotNull(pkg.path, exe?.path, script.path).forEach {
            if (unsafe.containsMatchIn(it)) throw UpdateException("Install location contains unsupported characters")
        }

        val pid = ProcessHandle.current().pid()
        val lines = buildList {
            add("@echo off")
            add(":wait")
            add("tasklist /FI \"PID eq $pid\" 2>nul | find \"$pid\" >nul")
            add("if not errorlevel 1 (ping -n 2 127.0.0.1 >nul & goto wait)")
            add("msiexec /i \"${pkg.path}\" /passive /norestart /l*v \"${File(updatesDir, "install.log").path}\"")
            add("set RESULT=%errorlevel%")
            if (exe != null) add("if exist \"${exe.path}\" start \"\" \"${exe.path}\"")
            add("if %RESULT%==0 del \"${pkg.path}\" 2>nul")
            add("del \"%~f0\"")
        }
        script.writeText(lines.joinToString("\r\n") + "\r\n", Charsets.US_ASCII)

        UpdateLog.log.info("Starting installer for ${pkg.name}; relaunch=${exe != null}")
        ProcessBuilder("cmd.exe", "/c", "start", "", "/min", "cmd.exe", "/c", script.path)   // /c so the window closes when done
            .directory(updatesDir).start()
    }
}
