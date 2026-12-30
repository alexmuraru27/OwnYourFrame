package io.github.alexmuraru27.ownyourframe.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateRulesTest
{
    private val own = "io.github.alexmuraru27.ownyourframe"

    @Test
    fun acceptsOnlyOwnAppWithSameKeyAndNotOlder()
    {
        assertNull(UpdateRules.problem(own, own, sameSigner = true, apkVersion = 2, installedVersion = 1))
        // Rebuilding the same version on the same PC is a normal update.
        assertNull(UpdateRules.problem(own, own, sameSigner = true, apkVersion = 1, installedVersion = 1))
    }

    @Test
    fun refusesAnythingElse()
    {
        assertNotNull(UpdateRules.problem(null, own, sameSigner = false, apkVersion = 0, installedVersion = 1))
        assertEquals(
            "This APK is not OwnYourFrame (it is net.frameo.frame).",
            UpdateRules.problem("net.frameo.frame", own, sameSigner = true, apkVersion = 9, installedVersion = 1)
        )
        assertNotNull(UpdateRules.problem(own, own, sameSigner = false, apkVersion = 2, installedVersion = 1))
        assertNotNull(UpdateRules.problem(own, own, sameSigner = true, apkVersion = 1, installedVersion = 2))
    }
}
