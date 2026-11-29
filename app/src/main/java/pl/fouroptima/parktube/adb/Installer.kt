package pl.fouroptima.parktube.adb

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.io.File

/**
 * Instaluje wskazany plik APK tak, żeby system zapisał Google Play jako źródło
 * instalacji — wtedy Android Auto przyjmuje aplikację. Mechanizm sprawdzony w aucie:
 * uruchamiamy systemowy instalator jako powłoka (przez połączenie ADB), z dodatkiem
 * wskazującym Google Play. Użytkownik raz potwierdza okno instalacji.
 */
object Installer {

    private const val VENDING = "com.android.vending"
    private const val GOOGLE_INSTALLER = "com.google.android.packageinstaller"
    private const val AOSP_INSTALLER = "com.android.packageinstaller"

    /** Kopiuje własny plik APK do miejsca, które udostępnia ApkProvider. */
    fun stageOwnApk(ctx: Context) {
        File(ctx.applicationInfo.sourceDir).copyTo(ApkProvider.file(ctx), overwrite = true)
    }

    /** Źródłowy plik APK do podmiany (np. pobrana aktualizacja). */
    fun stagedFile(ctx: Context): File = ApkProvider.file(ctx)

    /**
     * Uruchamia instalację. Zwraca wyjście polecenia powłoki (do pokazania w logu).
     * Po tym użytkownik potwierdza okno systemowe; wynik sprawdzamy metodą [isPlayAttributed].
     */
    fun installStaged(ctx: Context, adb: AdbManager): String {
        val uri = ApkProvider.uri()
        // Nadaj instalatorom prawo odczytu naszego pliku (powłoka nie może tego zrobić za nas).
        for (pkg in listOf(GOOGLE_INSTALLER, AOSP_INSTALLER, VENDING)) {
            try {
                ctx.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
        val installer = systemInstaller(ctx) ?: return "Nie znaleziono systemowego instalatora."
        val cmd = buildString {
            append("am start")
            append(" -n ").append(installer)
            append(" -a android.intent.action.INSTALL_PACKAGE")
            append(" -d ").append(uri.toString())
            append(" -t application/vnd.android.package-archive")
            append(" --es android.intent.extra.INSTALLER_PACKAGE_NAME ").append(VENDING)
            append(" --ez android.intent.extra.NOT_UNKNOWN_SOURCE true")
            append(" --ei android.intent.extra.INSTALL_REASON 1")
            append(" --es android.intent.extra.REFERRER_NAME android-app://").append(VENDING)
        }
        return adb.runCommand(cmd)
    }

    /** Czy dany pakiet jest zapisany jako zainstalowany z Google Play. */
    fun isPlayAttributed(ctx: Context, pkg: String): Boolean = try {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            ctx.packageManager.getInstallSourceInfo(pkg).installingPackageName == VENDING
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getInstallerPackageName(pkg) == VENDING
        }
    } catch (_: Exception) {
        false
    }

    private fun systemInstaller(ctx: Context): String? {
        val probe = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(ApkProvider.uri(), "application/vnd.android.package-archive")
        }
        val handlers = try {
            ctx.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (_: Exception) {
            return null
        }
        var best: String? = null
        var bestRank = Int.MAX_VALUE
        for (ri in handlers) {
            val pkg = ri.activityInfo.packageName
            if (!isSystemApp(ctx, pkg)) continue
            val rank = when (pkg) {
                GOOGLE_INSTALLER -> 0
                AOSP_INSTALLER -> 1
                else -> 2
            }
            if (rank < bestRank) {
                best = pkg + "/" + ri.activityInfo.name
                bestRank = rank
            }
        }
        return best
    }

    private fun isSystemApp(ctx: Context, pkg: String): Boolean = try {
        val flags = ctx.packageManager.getApplicationInfo(pkg, 0).flags
        flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or
            android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    } catch (_: Exception) {
        false
    }
}
