package com.qalam.bayan

import com.qalam.bayan.data.ClassicalAnthology
import com.qalam.bayan.data.RootWeaveLexicon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BayanRootWeaveTest {

    @Test
    fun resolvesVocalizedArabicTokensToTriliteralRoots() {
        val qalb = RootWeaveLexicon.lookupWord("الْقُلُوبُ")
        assertNotNull(qalb)
        assertEquals("q-l-b", qalb?.rootTranslit)

        val rahman = RootWeaveLexicon.lookupWord("الرَّحْمَٰنِ")
        assertNotNull(rahman)
        assertEquals("r-ḥ-m", rahman?.rootTranslit)

        val dhikr = RootWeaveLexicon.lookupWord("بِذِكْرِ")
        assertNotNull(dhikr)
        assertEquals("dh-k-r", dhikr?.rootTranslit)

        assertEquals(114, ClassicalAnthology.all114Surahs.size)
        assertTrue(ClassicalAnthology.classicalWorks.size >= 5)
    }
}
