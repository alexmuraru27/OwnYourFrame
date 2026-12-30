package io.github.alexmuraru27.ownyourframe.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException

/**
 * Installs a new version of OwnYourFrame sent from the PC with tools/update.ps1. Only OwnYourFrame signed with the
 * installed app's key and not older is accepted; Android then asks for a tap on the frame to finish.
 */
class SelfUpdater(private val context: Context)
{
    /** Hands [apk] to Android's installer. Returns null when it was accepted, otherwise why it was refused. */
    fun install(apk: File): String?
    {
        val packageManager = context.packageManager
        val archive = packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)
        val installed = packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        var archiveVersion = 0L
        if (archive != null)
        {
            archiveVersion = archive.longVersionCode
        }
        val problem = UpdateRules.problem(
            archive?.packageName,
            context.packageName,
            sameSigner(archive, installed),
            archiveVersion,
            installed.longVersionCode
        )
        if (problem != null)
        {
            return problem
        }

        val installer = packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        // Android refuses the session if the APK turns out to be any other app.
        params.setAppPackageName(context.packageName)
        try
        {
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite("OwnYourFrame.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val status = Intent(context, UpdateStatusReceiver::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                session.commit(PendingIntent.getBroadcast(context, sessionId, status, flags).intentSender)
            }
        }
        catch (e: IOException)
        {
            return "The frame could not prepare the update: ${e.message}"
        }
        catch (e: SecurityException)
        {
            return "The frame does not allow OwnYourFrame to install updates. Run tools\\install.ps1 once over USB."
        }
        return null
    }

    private fun sameSigner(archive: PackageInfo?, installed: PackageInfo): Boolean
    {
        val archiveSigners = archive?.signingInfo?.apkContentsSigners ?: return false
        val installedSigners = installed.signingInfo?.apkContentsSigners ?: return false
        return archiveSigners.map { it.toCharsString() }.toSet() == installedSigners.map { it.toCharsString() }.toSet()
    }
}
