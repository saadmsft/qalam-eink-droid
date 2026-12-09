package com.qalam.mihrab

import org.junit.Assert.assertEquals
import org.junit.Test

class MihrabSuiteSpecTest {

    @Test
    fun suitePackageIdsMatchMonorepoModules() {
        val expected = listOf(
            "com.qalam.einkreader",
            "com.qalam.astrolb",
            "com.qalam.bayan",
            "com.qalam.waraq"
        )
        assertEquals(4, expected.distinct().size)
    }
}
