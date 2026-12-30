package io.github.alexmuraru27.ownyourframe.update

/** Which APKs may replace the installed OwnYourFrame when sent over Wi-Fi. */
object UpdateRules
{
    /** Why the APK must not be installed as an update, or null when it may be. */
    fun problem(apkPackage: String?, ownPackage: String, sameSigner: Boolean, apkVersion: Long, installedVersion: Long): String?
    {
        if (apkPackage == null)
        {
            return "This file is not an Android app (APK)."
        }
        if (apkPackage != ownPackage)
        {
            return "This APK is not OwnYourFrame (it is $apkPackage)."
        }
        if (!sameSigner)
        {
            return "This APK is signed with a different key than the installed OwnYourFrame. " +
                "Build it on the PC that installed the frame, or reinstall over USB."
        }
        if (apkVersion < installedVersion)
        {
            return "This APK is an older version ($apkVersion) than the installed one ($installedVersion)."
        }
        return null
    }
}
