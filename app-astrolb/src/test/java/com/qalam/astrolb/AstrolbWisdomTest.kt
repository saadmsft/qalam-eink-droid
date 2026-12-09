package com.qalam.astrolb

import com.qalam.astrolb.data.DailyWisdomAnthology
import com.qalam.astrolb.data.WisdomKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AstrolbWisdomTest {

    @Test
    fun rotatesDailyAyahAndHadithWithRichDeepMeaning() {
        val d1 = LocalDate.of(2026, 12, 9)
        val ayah = DailyWisdomAnthology.ayahForDate(d1)
        val hadith = DailyWisdomAnthology.hadithForDate(d1)
        assertEquals(WisdomKind.AYAH, ayah.kind)
        assertEquals(WisdomKind.HADITH, hadith.kind)
        assertTrue(ayah.arabic.isNotBlank())
        assertTrue(ayah.deeperMeaning.length > 60)
        assertTrue(hadith.contemplativeLens.length > 40)

        val nextAyah = DailyWisdomAnthology.ayahForDate(d1, offset = 1)
        assertTrue(nextAyah.id != ayah.id)
    }
}
