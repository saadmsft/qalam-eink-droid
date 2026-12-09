package com.qalam.bayan

import com.qalam.bayan.data.ClassicalAnthology
import com.qalam.bayan.data.RootWeaveLexicon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BayanRootWeaveTest {

    @Test
    fun loadsAllQuranicRootsAssetAndResolvesAnyInflectedWordWithUrdu() {
        val asset = File("src/main/assets/quran_roots_all.json")
        assertTrue("quran_roots_all.json must exist in assets", asset.exists())
        RootWeaveLexicon.loadFromJson(asset.readText(Charsets.UTF_8))

        assertTrue("Expected >1800 Quranic roots, got ${RootWeaveLexicon.entries.size}", RootWeaveLexicon.entries.size > 1800)
        assertTrue("Expected >14000 indexed words, got ${RootWeaveLexicon.totalIndexedWords}", RootWeaveLexicon.totalIndexedWords > 14000)

        val qalb = RootWeaveLexicon.lookupWord("الْقُلُوبُ")
        assertNotNull(qalb)
        assertEquals("q-l-b", qalb?.rootTranslit)
        assertTrue(qalb!!.urduMeaning.contains("دل"))

        val rahman = RootWeaveLexicon.lookupWord("الرَّحْمَٰنِ")
        assertNotNull(rahman)
        assertEquals("r-ḥ-m", rahman?.rootTranslit)
        assertTrue(rahman!!.occurrences > 300)

        val mustaqim = RootWeaveLexicon.lookupWord("الْمُسْتَقِيمَ")
        assertNotNull(mustaqim)
        assertEquals("q-w-m", mustaqim?.rootTranslit)

        val tatmainn = RootWeaveLexicon.lookupWord("تَطْمَئِنُّ")
        assertNotNull(tatmainn)
        assertEquals("ṭ-m-n", tatmainn?.rootTranslit)

        // Verify offline seeded Surahs include Urdu translations
        assertEquals(114, ClassicalAnthology.all114Surahs.size)
        val fatihah = ClassicalAnthology.offlineSeedVerses[1]!!
        assertTrue(fatihah.all { it.urduTranslation.isNotBlank() })
    }
}
