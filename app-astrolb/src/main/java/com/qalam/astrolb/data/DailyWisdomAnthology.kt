package com.qalam.astrolb.data

import java.time.LocalDate

enum class WisdomKind(val label: String) {
    AYAH("AYAH OF THE DAY"),
    HADITH("HADITH OF THE DAY")
}

data class DailyWisdomItem(
    val id: String,
    val kind: WisdomKind,
    val reference: String,
    val arabic: String,
    val translation: String,
    val deeperMeaning: String,
    val contemplativeLens: String,
    val dailyPractice: String,
    val keyRoots: List<String> = emptyList()
)

object DailyWisdomAnthology {

    val ayahs: List<DailyWisdomItem> = listOf(
        DailyWisdomItem(
            id = "ayah_01",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Baqarah 2:286",
            arabic = "لَا يُكَلِّفُ اللَّهُ نَفْسًا إِلَّا وُسْعَهَا",
            translation = "Allah does not burden any soul beyond its capacity.",
            deeperMeaning = "Classical commentators (Al-Tabari, Ibn Kathir) note that 'wus'aha' denotes spacious ease rather than the breaking point of endurance. Divine command is proportioned with mercy: every responsibility placed in your path already carries the latent capacity to meet it.",
            contemplativeLens = "In Sufi psychology, anxiety often arises when the ego tries to carry tomorrow's imagined weight with today's grace. Al-Qushayri observes that presence in the current moment ('ibn al-waqt') reveals that sufficiency arrives alongside the task itself.",
            dailyPractice = "Release one over-engineered worry today; act faithfully on the concrete duty directly in front of you.",
            keyRoots = listOf("و-س-ع (spaciousness)", "ك-ل-ف (entrustment)", "ن-ف-س (soul)")
        ),
        DailyWisdomItem(
            id = "ayah_02",
            kind = WisdomKind.AYAH,
            reference = "Surah Ar-Ra'd 13:28",
            arabic = "أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ",
            translation = "Verily, in the remembrance of Allah do hearts find tranquility.",
            deeperMeaning = "The verb 'tatma'innu' conveys settling firmly into place after agitation—like water becoming still enough to reflect the sky. Remembrance (dhikr) is not merely verbal repetition; it is re-centering awareness on ultimate Reality amidst transient noise.",
            contemplativeLens = "Al-Ghazali describes the heart as a mirror clouded by scattered attachments. Stillness returns not by solving every external variable, but by returning the heart's axis to the One who holds all causes.",
            dailyPractice = "Before opening messages or meetings, take 60 silent seconds of conscious remembrance.",
            keyRoots = listOf("ذ-ك-ر (remembrance)", "ط-م-ن (serenity)", "ق-ل-ب (heart)")
        ),
        DailyWisdomItem(
            id = "ayah_03",
            kind = WisdomKind.AYAH,
            reference = "Surah Ash-Sharh 94:5–6",
            arabic = "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا ۝ إِنَّ مَعَ الْعُسْرِ يُسْرًا",
            translation = "Indeed, with hardship comes ease. Indeed, with hardship comes ease.",
            deeperMeaning = "Arabic grammarians highlight two subtle features: the preposition is 'ma'a' (with/accompanying, not merely 'ba'da'/after), and 'al-'usr' is definite (the same hardship) while 'yusran' is indefinite—implying one difficulty can never overcome two distinct eases.",
            contemplativeLens = "Ease is woven inside the difficulty itself—as clarity, resilience, or an unseen opening. Notice what skill, patience, or simplification today's friction is quietly forging.",
            dailyPractice = "When hitting a stubborn bottleneck today, pause and ask: what hidden ease or simplification is already present inside this constraint?",
            keyRoots = listOf("ع-س-ر (constriction)", "ي-س-ر (ease/flow)")
        ),
        DailyWisdomItem(
            id = "ayah_04",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Hadid 57:4",
            arabic = "وَهُوَ مَعَكُمْ أَيْنَ مَا كُنتُمْ ۚ وَاللَّهُ بِمَا تَعْمَلُونَ بَصِيرٌ",
            translation = "And He is with you wherever you are; and Allah is All-Seeing of what you do.",
            deeperMeaning = "Al-Ma'iyyah (Divine withness) encompasses knowledge, guardianship, and subtle presence without spatial limitation. It unites comfort (you are never abandoned) with moral vigilance (muraqabah).",
            contemplativeLens = "Ibn Ata'illah and the Shadhili masters treat this verse as the charter of Muraqabah: excellence (ihsan) in unseen craft—whether writing code, advising a team, or speaking gently—flows from knowing you are witnessed.",
            dailyPractice = "Do one unseen act of excellence today solely for the One who sees what no metrics dashboard records.",
            keyRoots = listOf("ب-ص-ر (insight/seeing)", "ع-م-ل (action)")
        ),
        DailyWisdomItem(
            id = "ayah_05",
            kind = WisdomKind.AYAH,
            reference = "Surah Ta-Ha 20:114",
            arabic = "وَقُل رَّبِّ زِدْنِي عِلْمًا",
            translation = "And say: My Lord, increase me in knowledge.",
            deeperMeaning = "Classical scholars remark that Allah never commanded the Prophet ﷺ to ask for an increase in any worldly possession—only in 'ilm' (beneficial knowledge). True knowledge deepens humility and awe rather than pride.",
            contemplativeLens = "In the Islamic intellectual tradition, 'ilm spans both outward mastery of creation's laws (architecture, reason, craft) and inward recognition of the Creator (ma'rifah). Neither competes with the other when rooted in service.",
            dailyPractice = "Approach one complex problem today as a student ('beginner's mind') rather than defending an old assumption.",
            keyRoots = listOf("ع-ل-م (knowledge)", "ز-ي-د (increase)")
        ),
        DailyWisdomItem(
            id = "ayah_06",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Qalam 68:1–2",
            arabic = "ن ۚ وَالْقَلَمِ وَمَا يَسْطُرُونَ",
            translation = "Nun. By the Pen and what they inscribe.",
            deeperMeaning = "Revealed among the earliest Makkan surahs, this oath elevates the Pen (al-Qalam) and written order ('ma yasturun' — aligned lines of knowledge) as sacred instruments through which civilization preserves truth across generations.",
            contemplativeLens = "For thinkers and builders, writing is an act of spiritual stewardship. Clear writing clarifies the soul; careless words scatter it.",
            dailyPractice = "Write down one distilled architectural or personal insight cleanly in your Markdown Vault today.",
            keyRoots = listOf("ق-ل-م (pen)", "س-ط-ر (inscribe/line)")
        ),
        DailyWisdomItem(
            id = "ayah_07",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Ankabut 29:69",
            arabic = "وَالَّذِينَ جَاهَدُوا فِينَا لَنَهْدِيَنَّهُمْ سُبُلَنَا",
            translation = "And those who strive sincerely in Our path—We will surely guide them to Our ways.",
            deeperMeaning = "Notice the plural 'subulana' (Our ways): guidance unfolds in multiple tailored pathways for those who exert sincere effort ('jahadu fina'). Action in faith precedes illumination—not the reverse.",
            contemplativeLens = "Al-Qushayri notes that striving is the human threshold; opening the paths is purely Divine generosity. Take the sincere step available right now without waiting for complete certainty.",
            dailyPractice = "Take the first concrete step on one important task you have been deferring.",
            keyRoots = listOf("ج-ه-د (striving)", "ه-د-ي (guidance)", "س-ب-ل (pathway)")
        ),
        DailyWisdomItem(
            id = "ayah_08",
            kind = WisdomKind.AYAH,
            reference = "Surah An-Nur 24:35",
            arabic = "اللَّهُ نُورُ السَّمَاوَاتِ وَالْأَرْضِ ۚ مَثَلُ نُورِهِ كَمِشْكَاةٍ فِيهَا مِصْبَاحٌ",
            translation = "Allah is the Light of the heavens and the earth. The parable of His light is as a niche within which is a lamp.",
            deeperMeaning = "Al-Ghazali devoted his entire treatise 'Mishkat al-Anwar' (The Niche of Lights) to this verse: physical light makes visible things appear, while Divine Light brings existence and discernment themselves into being.",
            contemplativeLens = "The niche (mishkat), crystal glass, and olive-lit lamp mirror the layers of human perception: senses, intellect, and purified heart. When the glass is kept transparent, truth illuminates cleanly.",
            dailyPractice = "Protect your attention from noisy clutter for two focused hours—polish the glass of perception.",
            keyRoots = listOf("ن-و-ر (light)", "ص-ب-ح (lamp/dawn)")
        ),
        DailyWisdomItem(
            id = "ayah_09",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Mulk 67:2",
            arabic = "لِيَبْلُوَكُمْ أَيُّكُمْ أَحْسَنُ عَمَلًا",
            translation = "...so that He may test which of you is best in deed.",
            deeperMeaning = "Al-Fudayl ibn 'Iyad famously commented on 'ahsanu amalan' (best in deed, NOT most numerous in deeds): a deed is only 'ahsan' when it is both sincere (khalis) and right/well-crafted (sawab).",
            contemplativeLens = "Quality and integrity beat frantic volume. Whether designing systems or offering prayer, beauty and precision outlast hurried quantity.",
            dailyPractice = "Choose depth over volume: complete fewer items today, each with unmistakable craftsmanship.",
            keyRoots = listOf("ح-س-ن (beauty/excellence)", "ع-م-ل (deed)")
        ),
        DailyWisdomItem(
            id = "ayah_10",
            kind = WisdomKind.AYAH,
            reference = "Surah At-Talaq 65:3",
            arabic = "وَمَن يَتَوَكَّلْ عَلَى اللَّهِ فَهُوَ حَسْبُهُ",
            translation = "And whoever places trust in Allah—then He is sufficient for him.",
            deeperMeaning = "Tawakkul is not passivity; the Qur'an pairs taking diligent means (asbab) with detaching the heart from assuming those means hold independent power. When outcomes belong to Allah, effort becomes calm and courageous.",
            contemplativeLens = "Shaykh Ahmad Zarruq teaches: work with your limbs among causes, while your heart rests with the Causer of causes.",
            dailyPractice = "Prepare thoroughly for your key work today, then consciously entrust the outcome.",
            keyRoots = listOf("و-ك-ل (entrustment)", "ح-س-ب (sufficiency)")
        ),
        DailyWisdomItem(
            id = "ayah_11",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Baqarah 2:152",
            arabic = "فَاذْكُرُونِي أَذْكُرْكُمْ وَاشْكُرُوا لِي وَلَا تَكْفُرُونِ",
            translation = "So remember Me; I will remember you. And be grateful to Me and do not deny Me.",
            deeperMeaning = "One of the most intimate promises in revelation: human remembrance is answered by Divine mention. Gratitude (shukr) preserves and expands every blessing, intellectual or spiritual.",
            contemplativeLens = "Gratitude shifts perception from scarcity to abundance. Naming three concrete mercies quietens restlessness immediately.",
            dailyPractice = "Name three specific blessings in your life and work before Maghrib today.",
            keyRoots = listOf("ذ-ك-ر (remembrance)", "ش-ك-ر (gratitude)")
        ),
        DailyWisdomItem(
            id = "ayah_12",
            kind = WisdomKind.AYAH,
            reference = "Surah Al-Isra 17:36",
            arabic = "وَلَا تَقْفُ مَا لَيْسَ لَكَ بِهِ عِلْمٌ ۚ إِنَّ السَّمْعَ وَالْبَصَرَ وَالْفُؤَادَ كُلُّ أُولَٰئِكَ كَانَ عَنْهُ مَسْئُولًا",
            translation = "Do not pursue that of which you have no knowledge. Indeed, hearing, sight, and the heart—all of those will be questioned.",
            deeperMeaning = "An epistemological charter: epistemic humility, verification of sources, and accountability for what we consume, amplify, and judge.",
            contemplativeLens = "For an AI Architect in an era of synthetic noise, this verse is startlingly timely: verify primary evidence, guard the inputs to your mind, and treat attention as a trust (amanah).",
            dailyPractice = "Verify one assumption from primary documentation or evidence before acting on hearsay.",
            keyRoots = listOf("ع-ل-م (knowledge)", "ف-أ-د (inner heart)", "س-أ-ل (accountability)")
        )
    )

    val hadiths: List<DailyWisdomItem> = listOf(
        DailyWisdomItem(
            id = "hadith_01",
            kind = WisdomKind.HADITH,
            reference = "Sahih al-Bukhari 1 · Al-Nawawi #1",
            arabic = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى",
            translation = "Actions are judged only by intentions, and every person shall have only what they intended.",
            deeperMeaning = "Imam al-Shafi'i said this single hadith encompasses a third of all Islamic knowledge. Identical outward actions carry completely different weight depending on the inward orientation (niyyah) behind them.",
            contemplativeLens = "Ordinary engineering, leadership, and study become acts of worship when anchored in sincere service (khidmah) and benefit to people rather than vanity.",
            dailyPractice = "Before starting your primary work block, state one sentence of sincere intention silently.",
            keyRoots = listOf("ن-و-ي (intention)", "ع-م-ل (deeds)")
        ),
        DailyWisdomItem(
            id = "hadith_02",
            kind = WisdomKind.HADITH,
            reference = "Sahih Muslim 8 · Hadith of Jibril",
            arabic = "أَنْ تَعْبُدَ اللَّهَ كَأَنَّكَ تَرَاهُ، فَإِنْ لَمْ تَكُنْ تَرَاهُ فَإِنَّهُ يَرَاكَ",
            translation = "Ihsan (excellence) is to worship Allah as though you see Him; and if you do not see Him, know that He sees you.",
            deeperMeaning = "This definition of Ihsan sits alongside Islam (practice) and Iman (faith) as the third pillar of the religion—transforming outer compliance into luminous presence.",
            contemplativeLens = "Classical masters of Tasawwuf define their entire science as the realization of this single station: moving from mechanical habit into awake beauty.",
            dailyPractice = "Bring unhurried, conscious presence to one prayer and one conversation today.",
            keyRoots = listOf("ح-س-ن (ihsan/beauty)", "ر-أ-ي (vision)")
        ),
        DailyWisdomItem(
            id = "hadith_03",
            kind = WisdomKind.HADITH,
            reference = "Sahih al-Bukhari 6464",
            arabic = "أَحَبُّ الأَعْمَالِ إِلَى اللَّهِ تَعَالَى أَدْوَمُهَا وَإِنْ قَلَّ",
            translation = "The most beloved deeds to Allah are the most consistent, even if they are small.",
            deeperMeaning = "Sustainable rhythm defeats short-lived intensity. Spiritual burnout and engineering burnout share the same root: mistaking spikes of adrenaline for steady devotion.",
            contemplativeLens = "Small, faithfully kept daily habits—a page of reflection, steady learning, quiet dhikr—reshape character far deeper than rare heroic bursts.",
            dailyPractice = "Protect one small 10-minute daily ritual today rather than aiming for perfection and skipping.",
            keyRoots = listOf("د-و-م (constancy)", "ح-ب-ب (beloved)")
        ),
        DailyWisdomItem(
            id = "hadith_04",
            kind = WisdomKind.HADITH,
            reference = "Sahih al-Bukhari 52 · Sahih Muslim 1599",
            arabic = "أَلَا وَإِنَّ فِي الْجَسَدِ مُضْغَةً إِذَا صَلَحَتْ صَلَحَ الْجَسَدُ كُلُّهُ، أَلَا وَهِيَ الْقَلْبُ",
            translation = "Truly, in the body there is a morsel of flesh; if it is sound, the whole body is sound—and it is the heart.",
            deeperMeaning = "The heart (qalb) is the command center of human perception and character. Outward reforms fail when the inward center remains corroded by envy, haste, or distraction.",
            contemplativeLens = "Imam al-Haddad and Al-Ghazali teach that tending the heart's clarity is the highest-leverage architecture work a human being can perform.",
            dailyPractice = "Notice one inward state (impatience, pride, or worry) today and soften it with calm awareness.",
            keyRoots = listOf("ق-ل-ب (heart)", "ص-ل-ح (soundness)")
        ),
        DailyWisdomItem(
            id = "hadith_05",
            kind = WisdomKind.HADITH,
            reference = "Sunan al-Tirmidhi 2517",
            arabic = "اعْقِلْهَا وَتَوَكَّلْ",
            translation = "Tie your camel first, and then place your trust in Allah.",
            deeperMeaning = "When a Bedouin asked whether to leave his camel untied and trust Allah, the Prophet ﷺ synthesized human responsibility with spiritual reliance in two unforgettable words.",
            contemplativeLens = "Excellence in systems reliability, backups, and architecture is completely harmonious with tawakkul: take disciplined precautions, then surrender anxiety.",
            dailyPractice = "Put one solid safeguard or verification step in place on a critical deliverable, then rest easy.",
            keyRoots = listOf("ع-ق-ل (bind/reason)", "و-ك-ل (trust)")
        ),
        DailyWisdomItem(
            id = "hadith_06",
            kind = WisdomKind.HADITH,
            reference = "Sahih Muslim 2699",
            arabic = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ بِهِ طَرِيقًا إِلَى الْجَنَّةِ",
            translation = "Whoever treads a path seeking knowledge, Allah makes easy for him a path to Paradise.",
            deeperMeaning = "Seeking truth with integrity—whether studying revelation or understanding the intricacies of creation—is honored as a sacred journey when paired with humility and service.",
            contemplativeLens = "Notice the phrasing 'salaka tariqan' (treading a path): sincere curiosity is a lifelong walk, not a credential to boast over.",
            dailyPractice = "Dedicate 20 uninterrupted minutes today to deep primary-source reading on your E-Ink screen.",
            keyRoots = listOf("ط-ر-ق (path)", "ع-ل-م (knowledge)", "س-ه-ل (ease)")
        ),
        DailyWisdomItem(
            id = "hadith_07",
            kind = WisdomKind.HADITH,
            reference = "Al-Nawawi #12 · Sunan al-Tirmidhi 2317",
            arabic = "مِنْ حُسْنِ إِسْلَامِ الْمَرْءِ تَرْكُهُ مَا لَا يَعْنِيهِ",
            translation = "Part of the perfection of a person's Islam is leaving alone that which does not concern them.",
            deeperMeaning = "Ibn Rajab explains that this principle guards time, speech, and mental bandwidth from trivial debates, idle scrolling, and meddling.",
            contemplativeLens = "Radical simplicity is a spiritual discipline. Choosing an E-Ink device over an infinite-scroll feed is a modern expression of leaving what does not benefit.",
            dailyPractice = "Decline one low-signal thread or distraction today and guard your mental stillness.",
            keyRoots = listOf("ح-س-ن (beauty)", "ت-ر-ك (letting go)")
        ),
        DailyWisdomItem(
            id = "hadith_08",
            kind = WisdomKind.HADITH,
            reference = "Sahih Muslim 2564",
            arabic = "إِنَّ اللَّهَ لَا يَنْظُرُ إِلَى صُوَرِكُمْ وَأَمْوَالِكُمْ، وَلَكِنْ يَنْظُرُ إِلَى قُلُوبِكُمْ وَأَعْمَالِكُمْ",
            translation = "Indeed, Allah does not look at your appearances or wealth, but rather He looks at your hearts and your deeds.",
            deeperMeaning = "Human evaluation fixates on surface optics and status; Divine evaluation weighs sincerity of heart and integrity of action.",
            contemplativeLens = "Let this liberate you from performative noise—optimize for real substance and quiet truthfulness.",
            dailyPractice = "Choose substance over optics in one decision today.",
            keyRoots = listOf("ن-ظ-ر (gaze)", "ق-ل-ب (heart)", "ع-م-ل (deed)")
        ),
        DailyWisdomItem(
            id = "hadith_09",
            kind = WisdomKind.HADITH,
            reference = "Sahih al-Bukhari 6018",
            arabic = "مَنْ كَانَ يُؤْمِنُ بِاللَّهِ وَالْيَوْمِ الآخِرِ فَلْيَقُلْ خَيْرًا أَوْ لِيَصْمُتْ",
            translation = "Whoever believes in Allah and the Last Day, let him speak good or remain silent.",
            deeperMeaning = "Speech carries real weight in human hearts. Silence before hasty reaction is a mark of mature intellect and spiritual refinement.",
            contemplativeLens = "In Sufi adab (etiquette), silence is the soil in which wisdom ripens. Pause two heartbeats before replying in tense discussions.",
            dailyPractice = "Before sending any difficult reply today, pause and ask: is this true, necessary, and constructive?",
            keyRoots = listOf("خ-ي-ر (goodness)", "ص-م-ت (silence)")
        ),
        DailyWisdomItem(
            id = "hadith_10",
            kind = WisdomKind.HADITH,
            reference = "Sahih Muslim 2999",
            arabic = "عَجَبًا لِأَمْرِ الْمُؤْمِنِ إِنَّ أَمْرَهُ كُلَّهُ خَيْرٌ... إِنْ أَصَابَتْهُ سَرَّاءُ شَكَرَ... وَإِنْ أَصَابَتْهُ ضَرَّاءُ صَبَرَ",
            translation = "Wondrous is the affair of the believer, for all of it is good: if ease comes, he is grateful; if hardship comes, he is patient.",
            deeperMeaning = "Spiritual resilience turns every polarity—success or setback—into forward growth through two twin wings: shukr (gratitude) and sabr (steadfastness).",
            contemplativeLens = "Neither success nor failure can destabilize a heart anchored in gratitude and composure.",
            dailyPractice = "Meet today's pleasant news with quiet gratitude and today's friction with steady composure.",
            keyRoots = listOf("ش-ك-ر (gratitude)", "ص-ب-ر (steadfastness)")
        ),
        DailyWisdomItem(
            id = "hadith_11",
            kind = WisdomKind.HADITH,
            reference = "Al-Bayhaqi · Shu'ab al-Iman",
            arabic = "إِنَّ اللَّهَ يُحِبُّ إِذَا عَمِلَ أَحَدُكُمْ عَمَلًا أَنْ يُتْقِنَهُ",
            translation = "Indeed, Allah loves that when any of you does a task, they perform it with mastery and precision (itqan).",
            deeperMeaning = "Itqan means thoroughness, structural integrity, and refusing sloppy shortcuts—making engineering excellence a direct expression of devotion.",
            contemplativeLens = "Craftsmanship is visible love. Polishing edge cases nobody else notices is a quiet act of worship.",
            dailyPractice = "Apply itqan to one craft detail today—leave it cleaner and clearer than you found it.",
            keyRoots = listOf("ت-ق-ن (mastery/precision)", "ع-م-ل (work)")
        ),
        DailyWisdomItem(
            id = "hadith_12",
            kind = WisdomKind.HADITH,
            reference = "Sahih al-Bukhari 7405 · Hadith Qudsi",
            arabic = "أَنَا عِنْدَ ظَنِّ عَبْدِي بِي، وَأَنَا مَعَهُ إِذَا ذَكَرَنِي",
            translation = "I am as My servant thinks of Me, and I am with him whenever he remembers Me.",
            deeperMeaning = "Husn al-zann (holding noble, hopeful expectation of Allah's mercy and wisdom) transforms how we interpret setbacks, delays, and redirections.",
            contemplativeLens = "Rumi echoes this across the Masnavi: cynicism narrows the horizon, while trust in Divine generosity opens doors unseen by calculation alone.",
            dailyPractice = "Replace one cynical assumption today with generous, clear-eyed hope.",
            keyRoots = listOf("ظ-ن-ن (expectation)", "ذ-ك-ر (remembrance)")
        )
    )

    fun ayahForDate(date: LocalDate = LocalDate.now(), offset: Int = 0): DailyWisdomItem {
        val raw = (date.dayOfYear + offset) % ayahs.size
        val idx = if (raw < 0) raw + ayahs.size else raw
        return ayahs[idx]
    }

    fun hadithForDate(date: LocalDate = LocalDate.now(), offset: Int = 0): DailyWisdomItem {
        val raw = (date.dayOfYear + offset) % hadiths.size
        val idx = if (raw < 0) raw + hadiths.size else raw
        return hadiths[idx]
    }
}
