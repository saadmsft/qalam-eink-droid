package com.qalam.bayan.data

data class ArabicRootEntry(
    val rootArabic: String,
    val rootTranslit: String,
    val coreMeaning: String,
    val derivatives: List<String>,
    val contemplativeNuance: String,
    val crossRefs: List<String>,
    val matchStems: List<String>
)

/**
 * Interactive Arabic Triliteral Root-Weave Lexicon covering foundational Qur'anic
 * and classical Sufi/philosophical roots. Strips tashkeel/diacritics cleanly to link
 * surface Arabic tokens back to their 3-letter root family.
 */
object RootWeaveLexicon {

    private val diacriticsRegex = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val nonArabicRegex = Regex("[^\\u0621-\\u064A]")

    val entries: List<ArabicRootEntry> = listOf(
        ArabicRootEntry(
            rootArabic = "ق · ل · ب",
            rootTranslit = "q-l-b",
            coreMeaning = "Heart, innermost core, turning or transforming",
            derivatives = listOf("قَلْب (qalb — heart)", "تَقَلُّب (taqallub — turning)", "مُقَلِّب (muqallib — Turner of hearts)"),
            contemplativeNuance = "Al-Ghazali notes the heart is called 'qalb' because it constantly turns between spiritual states; steadfast remembrance anchors it.",
            crossRefs = listOf("13:28", "26:89 (qalb salim)", "50:37"),
            matchStems = listOf("قلب", "قلوب", "تقلب", "ينقلب", "منقلب")
        ),
        ArabicRootEntry(
            rootArabic = "ع · ل · م",
            rootTranslit = "ʿ-l-m",
            coreMeaning = "Knowledge, sign/landmark, world/cosmos ('alam)",
            derivatives = listOf("عِلْم ('ilm — knowledge)", "عَالَم ('alam — world/sign)", "عَلِيم ('Alim — All-Knowing)", "مَعْلُوم (known)"),
            contemplativeNuance = "The cosmos ('alam) shares the exact root of 'alamah (sign): creation itself is a readable text pointing to the Knower.",
            crossRefs = listOf("1:2 (Rabb al-'Alamin)", "20:114", "96:4–5"),
            matchStems = listOf("علم", "عالم", "العالمين", "عليم", "يعلم", "تعلم", "اعلم", "علماء")
        ),
        ArabicRootEntry(
            rootArabic = "ر · ح · م",
            rootTranslit = "r-ḥ-m",
            coreMeaning = "Mercy, womb (rahim), enveloping compassion",
            derivatives = listOf("رَحْمٰن (Al-Rahman — Vast Mercy)", "رَحِيم (Al-Rahim — Intimate Mercy)", "رَحْمَة (rahmah)", "رَحِم (womb)"),
            contemplativeNuance = "Ibn Arabi emphasizes that Divine Mercy precedes and encompasses existence itself—the breath of mercy ('nafas al-Rahman') sustains every moment.",
            crossRefs = listOf("1:1", "1:3", "7:156", "21:107"),
            matchStems = listOf("رحم", "الرحمن", "الرحيم", "رحمه", "يرحم", "ارحم")
        ),
        ArabicRootEntry(
            rootArabic = "ح · م · د",
            rootTranslit = "ḥ-m-d",
            coreMeaning = "Praise fused with love, gratitude, and recognition of beauty",
            derivatives = listOf("حَمْد (hamd — praise)", "حَمِيد (Hamid — Praiseworthy)", "مُحَمَّد (Muhammad — Most Praised)"),
            contemplativeNuance = "Distinct from mere flattery (madh), hamd is praise directed toward willing beauty and goodness.",
            crossRefs = listOf("1:2", "17:44", "34:1"),
            matchStems = listOf("حمد", "الحمد", "حميد", "محمود", "محمد", "احمد")
        ),
        ArabicRootEntry(
            rootArabic = "ه · د · ي",
            rootTranslit = "h-d-y",
            coreMeaning = "Gentle guidance, leading cleanly to the destination, gift (hadiyyah)",
            derivatives = listOf("هُدًى (huda — guidance)", "اهْدِنَا (ihdina — guide us)", "هَادِي (Al-Hadi — The Guide)"),
            contemplativeNuance = "Hidayah carries tenderness—not coercion, but illuminating the straight path like a lamp on a mountain trail.",
            crossRefs = listOf("1:6", "2:2", "29:69"),
            matchStems = listOf("هدي", "اهدنا", "هدى", "المهتدين", "يهتدي", "هادي", "نهتدي")
        ),
        ArabicRootEntry(
            rootArabic = "ع · ب · د",
            rootTranslit = "ʿ-b-d",
            coreMeaning = "Servitude, devotion, smooth trodden path of humble belonging",
            derivatives = listOf("عَبْد ('abd — servant)", "عِبَادَة ('ibadah — worship)", "عُبُودِيَّة ('ubudiyyah — true servanthood)"),
            contemplativeNuance = "In classical Tasawwuf, 'ubudiyyah is the highest spiritual rank—liberation from every false master by belonging solely to the Real.",
            crossRefs = listOf("1:5", "51:56", "17:1"),
            matchStems = listOf("عبد", "نعبد", "عباد", "اعبد", "يعبد", "عباده")
        ),
        ArabicRootEntry(
            rootArabic = "ن · و · ر",
            rootTranslit = "n-w-r",
            coreMeaning = "Light, radiance, clarity that discloses reality",
            derivatives = listOf("نُور (nur — light)", "مُنِير (munir — illuminating)", "تَنْوِير (illumination)"),
            contemplativeNuance = "Al-Ghazali's 'Mishkat al-Anwar' distinguishes borrowed light from the Source of all clarity in intellect and spirit.",
            crossRefs = listOf("24:35", "57:12", "66:8"),
            matchStems = listOf("نور", "منير", "انوار", "ينير")
        ),
        ArabicRootEntry(
            rootArabic = "ذ · ك · ر",
            rootTranslit = "dh-k-r",
            coreMeaning = "Remembrance, mindful presence, mention, honor",
            derivatives = listOf("ذِكْر (dhikr — remembrance)", "ذِكْرَى (reminder)", "تَذَكُّر (awakened reflection)"),
            contemplativeNuance = "The opposite of dhikr is ghaflah (heedless autopilot). Dhikr restores awake presence to ordinary time.",
            crossRefs = listOf("2:152", "13:28", "29:45"),
            matchStems = listOf("ذكر", "تذكر", "اذكر", "الذاكرين", "تذكير")
        ),
        ArabicRootEntry(
            rootArabic = "ح · ق · ق",
            rootTranslit = "ḥ-q-q",
            coreMeaning = "Truth, reality, right, what is firm and undeniable",
            derivatives = listOf("الْحَقّ (Al-Haqq — The Real/Truth)", "حَقِيقَة (haqiqah — inner reality)", "تَحْقِيق (verification)"),
            contemplativeNuance = "In Islamic philosophy and Sufism, Al-Haqq names God as Ultimate Reality—grounding both epistemic truth and moral justice.",
            crossRefs = listOf("22:6", "10:32", "103:3"),
            matchStems = listOf("حق", "الحق", "حقيقه", "تحقيق", "احق", "حقوق")
        ),
        ArabicRootEntry(
            rootArabic = "ص · ب · ر",
            rootTranslit = "ṣ-b-r",
            coreMeaning = "Steadfastness, composure under pressure, restraining haste",
            derivatives = listOf("صَبْر (sabr — patience/fortitude)", "صَابِر (steadfast)", "اصْطِبَار (enduring resolve)"),
            contemplativeNuance = "Not passive resignation, but active moral stability—holding one's compass true when storms hit.",
            crossRefs = listOf("2:153", "103:3", "39:10"),
            matchStems = listOf("صبر", "الصبر", "صابر", "اصبر", "يصبر")
        ),
        ArabicRootEntry(
            rootArabic = "ش · ك · ر",
            rootTranslit = "sh-k-r",
            coreMeaning = "Gratitude, visible flourishing in response to nourishment",
            derivatives = listOf("شُكْر (shukr — gratitude)", "شَكُور (Shakur — Most Appreciative)", "شَاكِر (grateful)"),
            contemplativeNuance = "Al-Ghazali defines complete shukr across three layers: knowledge of the Giver, joy in the heart, and using the gift in service.",
            crossRefs = listOf("2:152", "14:7", "31:12"),
            matchStems = listOf("شكر", "اشكر", "شاكر", "شكور", "تشكر")
        ),
        ArabicRootEntry(
            rootArabic = "ح · س · ن",
            rootTranslit = "ḥ-s-n",
            coreMeaning = "Beauty, excellence, craftsmanship, benevolence",
            derivatives = listOf("إِحْسَان (ihsan — luminous excellence)", "حُسْن (beauty)", "مُحْسِن (doer of beauty)"),
            contemplativeNuance = "Unites ethics, aesthetics, and spirituality: the highest action is simultaneously truthful, compassionate, and well-crafted.",
            crossRefs = listOf("2:195", "16:90", "67:2"),
            matchStems = listOf("حسن", "احسان", "احسن", "محسن", "حسنى", "حسنه")
        ),
        ArabicRootEntry(
            rootArabic = "ق · ل · م",
            rootTranslit = "q-l-m",
            coreMeaning = "Reed pen, precision cutting/shaping of an instrument for writing",
            derivatives = listOf("قَلَم (qalam — pen)", "أَقْلَام (pens)"),
            contemplativeNuance = "The first Qur'anic revelation (96:4) binds human dignity to teaching by the Pen—turning fleeting thought into enduring knowledge.",
            crossRefs = listOf("68:1", "96:4", "31:27"),
            matchStems = listOf("قلم", "القلم", "اقلام")
        ),
        ArabicRootEntry(
            rootArabic = "ش · ر · ح",
            rootTranslit = "sh-r-ḥ",
            coreMeaning = "Expanding, opening wide, clarifying commentary",
            derivatives = listOf("شَرْح (sharh — expansion/commentary)", "انْشِرَاح (inshirah — spacious openness of chest)"),
            contemplativeNuance = "Used both for the spiritual expansion of the Prophet's heart (94:1) and for scholarly commentary that unfolds compressed meaning.",
            crossRefs = listOf("94:1", "20:25", "39:22"),
            matchStems = listOf("شرح", "نشرح", "اشرح", "انشراح")
        ),
        ArabicRootEntry(
            rootArabic = "ي · س · ر",
            rootTranslit = "y-s-r",
            coreMeaning = "Ease, flow, gentle accessibility",
            derivatives = listOf("يُسْر (yusr — ease)", "يَسِير (accessible)", "تَيْسِير (facilitation)"),
            contemplativeNuance = "Paired with 'usr' (constriction) in Surah Ash-Sharh to teach that divine facilitation accompanies effort from within.",
            crossRefs = listOf("94:5–6", "2:185", "54:17"),
            matchStems = listOf("يسر", "يسرا", "تيسير", "يسير", "نيسر")
        ),
        ArabicRootEntry(
            rootArabic = "ع · ص · ر",
            rootTranslit = "ʿ-ṣ-r",
            coreMeaning = "Declining afternoon, epoch/time, pressing fruit to extract essence",
            derivatives = listOf("عَصْر ('asr — time/era/afternoon)", "عُصَارَة (distilled essence)"),
            contemplativeNuance = "Time presses life like a harvest press: without faith, right action, truth, and patience, one's hours slip away un-distilled.",
            crossRefs = listOf("103:1"),
            matchStems = listOf("عصر", "والعصر", "معصرات")
        ),
        ArabicRootEntry(
            rootArabic = "أ · ح · د",
            rootTranslit = "ʾ-ḥ-d",
            coreMeaning = "Absolute, indivisible Oneness (beyond numerical counting)",
            derivatives = listOf("أَحَد (Ahad — The Indivisible One)", "تَوْحِيد (tawhid — unifying oneness)"),
            contemplativeNuance = "Unlike 'wahid' (one of a series), 'Ahad' signifies utter uniqueness with no rival, parts, or peer.",
            crossRefs = listOf("112:1"),
            matchStems = listOf("احد", "الاحد")
        ),
        ArabicRootEntry(
            rootArabic = "ص · م · د",
            rootTranslit = "ṣ-m-d",
            coreMeaning = "Eternal Refuge, Solid Uncaused Support toward whom all creation turns",
            derivatives = listOf("الصَّمَد (Al-Samad — The Eternal Absolute)"),
            contemplativeNuance = "Every contingent system depends on another; Al-Samad is the sole Independent Reality sustaining all dependencies.",
            crossRefs = listOf("112:2"),
            matchStems = listOf("صمد", "الصمد")
        ),
        ArabicRootEntry(
            rootArabic = "س · ك · ن",
            rootTranslit = "s-k-n",
            coreMeaning = "Stillness, tranquility, dwelling/home (sakan), sakina",
            derivatives = listOf("سَكِينَة (sakinah — descending serenity)", "سَكَن (tranquil abode)", "سُكُون (stillness)"),
            contemplativeNuance = "In classical devotion, sakinah is the calm stillness that descends on a heart anchored in trust.",
            crossRefs = listOf("48:4", "30:21", "9:26"),
            matchStems = listOf("سكن", "سكينه", "سكون", "يسكن", "مسكن")
        ),
        ArabicRootEntry(
            rootArabic = "و · ك · ل",
            rootTranslit = "w-k-l",
            coreMeaning = "Entrusting an affair to a trustworthy guardian/disposer",
            derivatives = listOf("تَوَكُّل (tawakkul — active reliance)", "وَكِيل (Al-Wakil — Disposer of Affairs)"),
            contemplativeNuance = "Marries disciplined human preparation with deep inner freedom from anxiety over outcomes.",
            crossRefs = listOf("3:173", "65:3", "8:2"),
            matchStems = listOf("وكل", "توكل", "يتوكل", "وكيل", "متوكل")
        ),
        ArabicRootEntry(
            rootArabic = "ع · ر · ف",
            rootTranslit = "ʿ-r-f",
            coreMeaning = "Direct experiential recognition, knowing intimately, goodness (ma'ruf)",
            derivatives = listOf("مَعْرِفَة (ma'rifah — gnosis/direct knowing)", "عَارِف ('arif — knower)", "مَعْرُوف (recognized good)"),
            contemplativeNuance = "Where 'ilm can be conceptual knowledge, ma'rifah in Sufism signifies tasted, lived recognition that transforms the knower.",
            crossRefs = listOf("5:83", "49:13", "3:104"),
            matchStems = listOf("عرف", "معرفه", "عارف", "يعرف", "تعرف", "معروف")
        ),
        ArabicRootEntry(
            rootArabic = "ف · ن · ي",
            rootTranslit = "f-n-y",
            coreMeaning = "Passing away of the transient ego/illusion before the Enduring",
            derivatives = listOf("فَانٍ (fani — transient)", "فَنَاء (fana' — effacement of self-centeredness)"),
            contemplativeNuance = "Paired with baqa' (subsistence in the Real): recognizing the transience of ego frees one to serve transparently.",
            crossRefs = listOf("55:26–27"),
            matchStems = listOf("فن", "فان", "فناء", "يفنى")
        ),
        ArabicRootEntry(
            rootArabic = "ن · ف · س",
            rootTranslit = "n-f-s",
            coreMeaning = "Self/soul (nafs), breath (nafas), preciousness",
            derivatives = listOf("نَفْس (nafs — self/soul)", "نَفَس (nafas — breath)", "مُطْمَئِنَّة (serene soul)"),
            contemplativeNuance = "Classical psychology maps the refinement of the nafs from reactive impulse (ammarah) to self-aware (lawwamah) to serene (mutma'innah).",
            crossRefs = listOf("2:286", "89:27", "91:7–10"),
            matchStems = listOf("نفس", "انفس", "النفوس", "تنفس")
        ),
        ArabicRootEntry(
            rootArabic = "ص · ر · ط",
            rootTranslit = "ṣ-r-ṭ",
            coreMeaning = "Clear, wide highway leading straight to the goal",
            derivatives = listOf("صِرَاط (sirat — direct path)", "صِرَاطٌ مُسْتَقِيم (straight, balanced path)"),
            contemplativeNuance = "Prayed seventeen times daily in Al-Fatihah—a continuous calibration against both excess and neglect.",
            crossRefs = listOf("1:6–7", "6:153"),
            matchStems = listOf("صرط", "صراط", "الصراط")
        ),
        ArabicRootEntry(
            rootArabic = "م · ل · ك",
            rootTranslit = "m-l-k",
            coreMeaning = "Sovereignty, rightful ownership, dominion",
            derivatives = listOf("مَلِك (Malik — Sovereign)", "مَالِك (Owner/Master)", "مَلَكُوت (Malakut — unseen spiritual realm)"),
            contemplativeNuance = "Al-Ghazali distinguishes mulk (visible physical order) from malakut (the intelligible spiritual dimension governing it).",
            crossRefs = listOf("1:4", "67:1", "36:83"),
            matchStems = listOf("ملك", "مالك", "الملك", "ملكوت", "يملك")
        ),
        ArabicRootEntry(
            rootArabic = "ر · ب · ب",
            rootTranslit = "r-b-b",
            coreMeaning = "Nurturing Lord, Sustainer who brings a thing gently stage by stage to perfection",
            derivatives = listOf("رَبّ (Rabb — Lord & Nurturer)", "تَرْبِيَة (tarbiyah — spiritual/ethical cultivation)"),
            contemplativeNuance = "Rabb is never a distant ruler—it carries continuous care, upbringing, and purposeful maturation.",
            crossRefs = listOf("1:2", "96:1", "114:1"),
            matchStems = listOf("رب", "ربك", "ربنا", "ربي", "ارباب", "تربيه")
        ),
        ArabicRootEntry(
            rootArabic = "خ · ل · ق",
            rootTranslit = "kh-l-q",
            coreMeaning = "Creating with exact measure, inner moral character (khuluq)",
            derivatives = listOf("خَلْق (khalq — creation)", "خُلُق (khuluq — noble character)", "خَالِق (Al-Khaliq — Creator)"),
            contemplativeNuance = "Outer form (khalq) and inner character (khuluq) are twin aspects of one root—true refinement harmonizes both.",
            crossRefs = listOf("68:4", "96:1", "113:2"),
            matchStems = listOf("خلق", "خالق", "اخلاق", "مخلوق", "يخلق")
        ),
        ArabicRootEntry(
            rootArabic = "ع · م · ل",
            rootTranslit = "ʿ-m-l",
            coreMeaning = "Purposeful action, craft, embodied deed",
            derivatives = listOf("عَمَل ('amal — action)", "صَالِحَات (salihat — wholesome deeds)", "عَامِل (worker/practitioner)"),
            contemplativeNuance = "In the Qur'an, faith (iman) is almost invariably paired with 'amal salih—contemplation bears fruit in constructive work.",
            crossRefs = listOf("103:3", "67:2", "9:105"),
            matchStems = listOf("عمل", "اعمال", "يعمل", "تعمل", "عامل", "عملوا")
        ),
        ArabicRootEntry(
            rootArabic = "ح · ب · ب",
            rootTranslit = "ḥ-b-b",
            coreMeaning = "Love, seed (habbah) holding potential life, kernel of the heart",
            derivatives = listOf("حُبّ (hubb — love)", "مَحَبَّة (mahabbah — deep love)", "حَبِيب (beloved)"),
            contemplativeNuance = "Rumi and Ibn Arabi celebrate love as the gravitational force of the cosmos—the seed from which wisdom and courage sprout.",
            crossRefs = listOf("3:31", "5:54", "2:165"),
            matchStems = listOf("حب", "محبه", "يحب", "احبت", "حبيب", "احب")
        ),
        ArabicRootEntry(
            rootArabic = "ف · ل · ق",
            rootTranslit = "f-l-q",
            coreMeaning = "Cleaving open—splitting dawn from night, or a seed into a living shoot",
            derivatives = listOf("فَلَق (falaq — daybreak)", "فَالِق (Cleaver of seed & dawn)"),
            contemplativeNuance = "Every breakthrough—whether dawn breaking dark night or insight splitting confusion—belongs to the Lord of Daybreak.",
            crossRefs = listOf("113:1", "6:95–96"),
            matchStems = listOf("فلق", "الفلق", "فالق")
        )
    )

    fun normalizeArabic(raw: String): String {
        val noDiacritics = diacriticsRegex.replace(raw, "")
        val normalizedLetters = noDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        return nonArabicRegex.replace(normalizedLetters, "")
    }

    fun tokenizeArabicWords(arabicText: String): List<String> =
        arabicText
            .split(Regex("\\s+"))
            .map { it.trim().trim('۝', '۞', 'ۚ', 'ۖ', 'ۗ', 'ۘ', 'ۙ', '،', '؛', '.', ':', '"', '«', '»', '(', ')') }
            .filter { token -> token.length >= 2 && normalizeArabic(token).length >= 2 }

    fun lookupWord(arabicToken: String): ArabicRootEntry? {
        val norm = normalizeArabic(arabicToken)
        if (norm.length < 2) return null

        // Strip common single/double Arabic prefixes (و، ف، ب، ل، ك، ال)
        val candidates = buildList {
            add(norm)
            if (norm.startsWith("وال") && norm.length > 4) add(norm.removePrefix("وال"))
            if (norm.startsWith("بال") && norm.length > 4) add(norm.removePrefix("بال"))
            if (norm.startsWith("فال") && norm.length > 4) add(norm.removePrefix("فال"))
            if (norm.startsWith("لل") && norm.length > 3) add(norm.removePrefix("لل"))
            if (norm.startsWith("ال") && norm.length > 3) add(norm.removePrefix("ال"))
            if (norm.firstOrNull() in setOf('و', 'ف', 'ب', 'ل', 'ك') && norm.length > 3) {
                add(norm.drop(1))
            }
        }

        // Exact stem or contained stem match
        for (entry in entries) {
            for (stem in entry.matchStems) {
                val ns = normalizeArabic(stem)
                if (candidates.any { c -> c == ns || (ns.length >= 3 && c.contains(ns)) }) {
                    return entry
                }
            }
        }
        return null
    }

    fun search(query: String): List<ArabicRootEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return entries
        val normQ = normalizeArabic(query)
        return entries.filter { e ->
            e.rootTranslit.lowercase().contains(q) ||
                e.coreMeaning.lowercase().contains(q) ||
                e.contemplativeNuance.lowercase().contains(q) ||
                e.derivatives.any { it.lowercase().contains(q) } ||
                (normQ.length >= 2 && (normalizeArabic(e.rootArabic).contains(normQ) ||
                    e.matchStems.any { normalizeArabic(it).contains(normQ) }))
        }
    }
}
