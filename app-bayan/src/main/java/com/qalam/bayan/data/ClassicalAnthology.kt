package com.qalam.bayan.data

data class SurahMeta(
    val number: Int,
    val englishName: String,
    val arabicName: String,
    val meaning: String,
    val verseCount: Int,
    val place: String
)

data class VerseItem(
    val surahNumber: Int,
    val ayahNumber: Int,
    val verseKey: String,
    val arabicUthmani: String,
    val englishTranslation: String,
    val urduTranslation: String = "",
    val tafsirText: String = "",
    val tafsirIsUrdu: Boolean = false,
    val wordGlossesJson: String = "",
    val tadabburNote: String = ""
)

data class ClassicalWork(
    val id: String,
    val author: String,
    val title: String,
    val era: String,
    val arabicExcerpt: String,
    val englishTranslation: String,
    val commentary: String,
    val isLocalImport: Boolean = false
)

enum class UrduTranslationEdition(val id: Int, val urduName: String, val shortLabel: String) {
    JALANDHARI(234, "فتح محمد جالندھری", "JALANDHARI"),
    BAYAN_UL_QURAN(158, "بیان القرآن (ڈاکٹر اسرار)", "DR. ISRAR"),
    TAFHEEM(97, "تفہیم القرآن (مودودی)", "MAUDUDI"),
    JUNAGARHI(54, "مولانا جوناگڑھی", "JUNAGARHI")
}

enum class TafsirEdition(val id: Int, val label: String, val isUrdu: Boolean) {
    IBN_KATHIR_UR(160, "ابنِ کثیر (اردو)", true),
    BAYAN_UL_QURAN_UR(159, "بیان القرآن (اردو)", true),
    TAZKIRUL_UR(818, "تذکیر القرآن (اردو)", true),
    IBN_KATHIR_EN(169, "Ibn Kathir (EN)", false),
    MAARIF_EN(168, "Ma'arif (EN)", false),
    TAZKIRUL_EN(817, "Tazkirul (EN)", false)
}

object ClassicalAnthology {

    val all114Surahs: List<SurahMeta> = listOf(
        SurahMeta(1, "Al-Fatihah", "الفاتحة", "The Opening", 7, "Makkan"),
        SurahMeta(2, "Al-Baqarah", "البقرة", "The Cow", 286, "Madinan"),
        SurahMeta(3, "Ali 'Imran", "آل عمران", "Family of Imran", 200, "Madinan"),
        SurahMeta(4, "An-Nisa", "النساء", "The Women", 176, "Madinan"),
        SurahMeta(5, "Al-Ma'idah", "المائدة", "The Table Spread", 120, "Madinan"),
        SurahMeta(6, "Al-An'am", "الأنعام", "The Cattle", 165, "Makkan"),
        SurahMeta(7, "Al-A'raf", "الأعراف", "The Heights", 206, "Makkan"),
        SurahMeta(8, "Al-Anfal", "الأنفال", "The Spoils of War", 75, "Madinan"),
        SurahMeta(9, "At-Tawbah", "التوبة", "The Repentance", 129, "Madinan"),
        SurahMeta(10, "Yunus", "يونس", "Jonah", 109, "Makkan"),
        SurahMeta(11, "Hud", "هود", "Hud", 123, "Makkan"),
        SurahMeta(12, "Yusuf", "يوسف", "Joseph", 111, "Makkan"),
        SurahMeta(13, "Ar-Ra'd", "الرعد", "The Thunder", 43, "Madinan"),
        SurahMeta(14, "Ibrahim", "إبراهيم", "Abraham", 52, "Makkan"),
        SurahMeta(15, "Al-Hijr", "الحجر", "The Rocky Tract", 99, "Makkan"),
        SurahMeta(16, "An-Nahl", "النحل", "The Bee", 128, "Makkan"),
        SurahMeta(17, "Al-Isra", "الإسراء", "The Night Journey", 111, "Makkan"),
        SurahMeta(18, "Al-Kahf", "الكهف", "The Cave", 110, "Makkan"),
        SurahMeta(19, "Maryam", "مريم", "Mary", 98, "Makkan"),
        SurahMeta(20, "Ta-Ha", "طه", "Ta-Ha", 135, "Makkan"),
        SurahMeta(21, "Al-Anbya", "الأنبياء", "The Prophets", 112, "Makkan"),
        SurahMeta(22, "Al-Hajj", "الحج", "The Pilgrimage", 78, "Madinan"),
        SurahMeta(23, "Al-Mu'minun", "المؤمنون", "The Believers", 118, "Makkan"),
        SurahMeta(24, "An-Nur", "النور", "The Light", 64, "Madinan"),
        SurahMeta(25, "Al-Furqan", "الفرقان", "The Criterion", 77, "Makkan"),
        SurahMeta(26, "Ash-Shu'ara", "الشعراء", "The Poets", 227, "Makkan"),
        SurahMeta(27, "An-Naml", "النمل", "The Ant", 93, "Makkan"),
        SurahMeta(28, "Al-Qasas", "القصص", "The Stories", 88, "Makkan"),
        SurahMeta(29, "Al-'Ankabut", "العنكبوت", "The Spider", 69, "Makkan"),
        SurahMeta(30, "Ar-Rum", "الروم", "The Romans", 60, "Makkan"),
        SurahMeta(31, "Luqman", "لقمان", "Luqman", 34, "Makkan"),
        SurahMeta(32, "As-Sajdah", "السجدة", "The Prostration", 30, "Makkan"),
        SurahMeta(33, "Al-Ahzab", "الأحزاب", "The Combined Forces", 73, "Madinan"),
        SurahMeta(34, "Saba", "سبإ", "Sheba", 54, "Makkan"),
        SurahMeta(35, "Fatir", "فاطر", "Originator", 45, "Makkan"),
        SurahMeta(36, "Ya-Sin", "يس", "Ya-Sin", 83, "Makkan"),
        SurahMeta(37, "As-Saffat", "الصافات", "Those Ranged in Ranks", 182, "Makkan"),
        SurahMeta(38, "Sad", "ص", "The Letter Sad", 88, "Makkan"),
        SurahMeta(39, "Az-Zumar", "الزمر", "The Troops", 75, "Makkan"),
        SurahMeta(40, "Ghafir", "غافر", "The Forgiver", 85, "Makkan"),
        SurahMeta(41, "Fussilat", "فصلت", "Explained in Detail", 54, "Makkan"),
        SurahMeta(42, "Ash-Shuraa", "الشورى", "Consultation", 53, "Makkan"),
        SurahMeta(43, "Az-Zukhruf", "الزخرف", "Ornaments of Gold", 89, "Makkan"),
        SurahMeta(44, "Ad-Dukhan", "الدخان", "The Smoke", 59, "Makkan"),
        SurahMeta(45, "Al-Jathiyah", "الجاثية", "The Crouching", 37, "Makkan"),
        SurahMeta(46, "Al-Ahqaf", "الأحقاف", "The Wind-Curved Sandhills", 35, "Makkan"),
        SurahMeta(47, "Muhammad", "محمد", "Muhammad", 38, "Madinan"),
        SurahMeta(48, "Al-Fath", "الفتح", "The Victory", 29, "Madinan"),
        SurahMeta(49, "Al-Hujurat", "الحجرات", "The Rooms", 18, "Madinan"),
        SurahMeta(50, "Qaf", "ق", "The Letter Qaf", 45, "Makkan"),
        SurahMeta(51, "Adh-Dhariyat", "الذاريات", "The Winnowing Winds", 60, "Makkan"),
        SurahMeta(52, "At-Tur", "الطور", "The Mount", 49, "Makkan"),
        SurahMeta(53, "An-Najm", "النجم", "The Star", 62, "Makkan"),
        SurahMeta(54, "Al-Qamar", "القمر", "The Moon", 55, "Makkan"),
        SurahMeta(55, "Ar-Rahman", "الرحمن", "The Beneficent", 78, "Madinan"),
        SurahMeta(56, "Al-Waqi'ah", "الواقعة", "The Inevitable", 96, "Makkan"),
        SurahMeta(57, "Al-Hadid", "الحديد", "The Iron", 29, "Madinan"),
        SurahMeta(58, "Al-Mujadila", "المجادلة", "The Pleading Woman", 22, "Madinan"),
        SurahMeta(59, "Al-Hashr", "الحشر", "The Exile", 24, "Madinan"),
        SurahMeta(60, "Al-Mumtahanah", "الممتحنة", "She That Is Examined", 13, "Madinan"),
        SurahMeta(61, "As-Saf", "الصف", "The Ranks", 14, "Madinan"),
        SurahMeta(62, "Al-Jumu'ah", "الجمعة", "The Congregation", 11, "Madinan"),
        SurahMeta(63, "Al-Munafiqun", "المنافقون", "The Hypocrites", 11, "Madinan"),
        SurahMeta(64, "At-Taghabun", "التغابن", "The Mutual Disillusion", 18, "Madinan"),
        SurahMeta(65, "At-Talaq", "الطلاق", "The Divorce", 12, "Madinan"),
        SurahMeta(66, "At-Tahrim", "التحريم", "The Prohibition", 12, "Madinan"),
        SurahMeta(67, "Al-Mulk", "الملك", "The Sovereignty", 30, "Makkan"),
        SurahMeta(68, "Al-Qalam", "القلم", "The Pen", 52, "Makkan"),
        SurahMeta(69, "Al-Haqqah", "الحاقة", "The Reality", 52, "Makkan"),
        SurahMeta(70, "Al-Ma'arij", "المعارج", "The Ascending Stairways", 44, "Makkan"),
        SurahMeta(71, "Nuh", "نوح", "Noah", 28, "Makkan"),
        SurahMeta(72, "Al-Jinn", "الجن", "The Jinn", 28, "Makkan"),
        SurahMeta(73, "Al-Muzzammil", "المزمل", "The Enshrouded One", 20, "Makkan"),
        SurahMeta(74, "Al-Muddaththir", "المدثر", "The Cloaked One", 56, "Makkan"),
        SurahMeta(75, "Al-Qiyamah", "القيامة", "The Resurrection", 40, "Makkan"),
        SurahMeta(76, "Al-Insan", "الإنسان", "The Human", 31, "Madinan"),
        SurahMeta(77, "Al-Mursalat", "المرسلات", "The Emissaries", 50, "Makkan"),
        SurahMeta(78, "An-Naba", "النبإ", "The Tidings", 40, "Makkan"),
        SurahMeta(79, "An-Nazi'at", "النازعات", "Those Who Drag Forth", 46, "Makkan"),
        SurahMeta(80, "'Abasa", "عبس", "He Frowned", 42, "Makkan"),
        SurahMeta(81, "At-Takwir", "التكوير", "The Overthrowing", 29, "Makkan"),
        SurahMeta(82, "Al-Infitar", "الإنفطار", "The Cleaving", 19, "Makkan"),
        SurahMeta(83, "Al-Mutaffifin", "المطففين", "The Defrauding", 36, "Makkan"),
        SurahMeta(84, "Al-Inshiqaq", "الإنشقاق", "The Sundering", 25, "Makkan"),
        SurahMeta(85, "Al-Buruj", "البروج", "The Mansions of the Stars", 22, "Makkan"),
        SurahMeta(86, "At-Tariq", "الطارق", "The Nightcomer", 17, "Makkan"),
        SurahMeta(87, "Al-A'la", "الأعلى", "The Most High", 19, "Makkan"),
        SurahMeta(88, "Al-Ghashiyah", "الغاشية", "The Overwhelming", 26, "Makkan"),
        SurahMeta(89, "Al-Fajr", "الفجر", "The Dawn", 30, "Makkan"),
        SurahMeta(90, "Al-Balad", "البلد", "The City", 20, "Makkan"),
        SurahMeta(91, "Ash-Shams", "الشمس", "The Sun", 15, "Makkan"),
        SurahMeta(92, "Al-Layl", "الليل", "The Night", 21, "Makkan"),
        SurahMeta(93, "Ad-Duhaa", "الضحى", "The Morning Hours", 11, "Makkan"),
        SurahMeta(94, "Ash-Sharh", "الشرح", "The Relief", 8, "Makkan"),
        SurahMeta(95, "At-Tin", "التين", "The Fig", 8, "Makkan"),
        SurahMeta(96, "Al-'Alaq", "العلق", "The Clot", 19, "Makkan"),
        SurahMeta(97, "Al-Qadr", "القدر", "The Power", 5, "Makkan"),
        SurahMeta(98, "Al-Bayyinah", "البينة", "The Clear Proof", 8, "Madinan"),
        SurahMeta(99, "Az-Zalzalah", "الزلزلة", "The Earthquake", 8, "Madinan"),
        SurahMeta(100, "Al-'Adiyat", "العاديات", "The Courser", 11, "Makkan"),
        SurahMeta(101, "Al-Qari'ah", "القارعة", "The Calamity", 11, "Makkan"),
        SurahMeta(102, "At-Takathur", "التكاثر", "Rivalry in Worldly Increase", 8, "Makkan"),
        SurahMeta(103, "Al-'Asr", "العصر", "The Declining Day", 3, "Makkan"),
        SurahMeta(104, "Al-Humazah", "الهمزة", "The Traducer", 9, "Makkan"),
        SurahMeta(105, "Al-Fil", "الفيل", "The Elephant", 5, "Makkan"),
        SurahMeta(106, "Quraysh", "قريش", "Quraysh", 4, "Makkan"),
        SurahMeta(107, "Al-Ma'un", "الماعون", "The Small Kindnesses", 7, "Makkan"),
        SurahMeta(108, "Al-Kawthar", "الكوثر", "The Abundance", 3, "Makkan"),
        SurahMeta(109, "Al-Kafirun", "الكافرون", "The Disbelievers", 6, "Makkan"),
        SurahMeta(110, "An-Nasr", "النصر", "The Divine Support", 3, "Madinan"),
        SurahMeta(111, "Al-Masad", "المسد", "The Palm Fiber", 5, "Makkan"),
        SurahMeta(112, "Al-Ikhlas", "الإخلاص", "The Sincerity", 4, "Makkan"),
        SurahMeta(113, "Al-Falaq", "الفلق", "The Daybreak", 5, "Makkan"),
        SurahMeta(114, "An-Nas", "الناس", "Mankind", 6, "Makkan")
    )

    val offlineSeedVerses: Map<Int, List<VerseItem>> = mapOf(
        1 to listOf(
            VerseItem(1, 1, "1:1", "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", "In the name of Allah, the Entirely Merciful, the Especially Merciful.", "شروع اللہ کے نام سے جو بڑا مہربان نہایت رحم والا ہے۔", "ہر نیک کام کا آغاز اللہ کی رحمت کے نام سے کرنا بندے کی نیت کو حق سے جوڑ دیتا ہے۔", true),
            VerseItem(1, 2, "1:2", "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", "All praise is due to Allah, Lord of all the worlds.", "سب تعریفیں اللہ ہی کے لیے ہیں جو تمام جہانوں کا پروردگار ہے۔", "حمد میں تعریف اور محبت و شکر دونوں شامل ہیں؛ رب وہ ہے جو درجہ بدرجہ کمال تک پرورش فرمائے۔", true),
            VerseItem(1, 3, "1:3", "الرَّحْمَٰنِ الرَّحِيمِ", "The Entirely Merciful, the Especially Merciful,", "بڑا مہربان نہایت رحم والا۔", "الرحمن کی رحمت تمام مخلوقات کے لیے عام ہے اور الرحیم کی رحمت مومنین کے لیے خاص اور دائمی ہے۔", true),
            VerseItem(1, 4, "1:4", "مَالِكِ يَوْمِ الدِّينِ", "Sovereign of the Day of Recompense.", "جزا کے دن کا مالک۔", "یومِ جزا کی یاد انسان کو دنیاوی ظواہر سے بلند کر کے حقیقی جوابدہی کا شعور دیتی ہے۔", true),
            VerseItem(1, 5, "1:5", "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "You alone we worship, and You alone we ask for help.", "ہم تیری ہی عبادت کرتے ہیں اور تجھی سے مدد مانگتے ہیں۔", "یہ آیت قرآن کا مرکز ہے: عبادت میں اخلاص اور مدد طلبی میں خالص توکل کا حسین امتزاج۔", true),
            VerseItem(1, 6, "1:6", "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ", "Guide us to the straight path —", "ہمیں سیدھے راستے پر چلا۔", "ہدایت ہر لمحے کی ضرورت ہے—اعتدال، سچائی اور بصیرت کی مسلسل طلب۔", true),
            VerseItem(1, 7, "1:7", "صِرَاطَ الَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ الْمَغْضُوبِ عَلَيْهِمْ وَلَا الضَّالِّينَ", "The path of those upon whom You have bestowed favor, not of those who have evoked anger or of those who are astray.", "ان لوگوں کا راستہ جن پر تو نے انعام فرمایا، نہ کہ ان کا جن پر غضب ہوا اور نہ گمراہوں کا۔", "نورِ علم اور عملِ صالح کا امتزاج ہی انعام یافتہ بندوں کی راہ ہے۔", true)
        ),
        94 to listOf(
            VerseItem(94, 1, "94:1", "أَلَمْ نَشْرَحْ لَكَ صَدْرَكَ", "Did We not expand for you your breast,", "کیا ہم نے آپ کا سینہ کشادہ نہیں کر دیا؟", "شرحِ صدر یعنی دل کی وہ کشادگی جو بڑی ذمہ داریوں میں سکون اور بصیرت عطا کرتی ہے۔", true),
            VerseItem(94, 2, "94:2", "وَوَضَعْنَا عَنكَ وِزْرَكَ", "And We removed from you your burden", "اور ہم نے آپ سے آپ کا بوجھ اتار دیا۔", "جب مقصد اللہ کی نصرت کے سپرد ہو جائے تو قلبی بوجھ ہلکا ہو جاتا ہے۔", true),
            VerseItem(94, 3, "94:3", "الَّذِي أَنقَضَ ظَهْرَكَ", "Which had weighed upon your back", "جس نے آپ کی کمر جھکا دی تھی۔", "نبوت اور امانت کی عظیم ذمہ داری کی حقیقی انسانی کیفیت کا بیان۔", true),
            VerseItem(94, 4, "94:4", "وَرَفَعْنَا لَكَ ذِكْرَكَ", "And raised high for you your repute.", "اور ہم نے آپ کا ذکر بلند کر دیا۔", "حقیقی بلندی اور عزت اللہ کی عطا ہے، نمود و نمائش سے نہیں۔", true),
            VerseItem(94, 5, "94:5", "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا", "For indeed, with hardship comes ease.", "پس بے شک مشکل کے ساتھ آسانی ہے۔", "آسانی مشکل کے بعد ہی نہیں بلکہ اس کے 'ساتھ' (مع) پوشیدہ ہوتی ہے۔", true),
            VerseItem(94, 6, "94:6", "إِنَّ مَعَ الْعُسْرِ يُسْرًا", "Indeed, with hardship comes ease.", "بے شک مشکل کے ساتھ آسانی ہے۔", "مفسرین فرماتے ہیں: ایک معرفہ مشکل دو نکرہ آسانیوں پر کبھی غالب نہیں آ سکتی۔", true),
            VerseItem(94, 7, "94:7", "فَإِذَا فَرَغْتَ فَانصَبْ", "So when you have finished your duty, stand up for devotion,", "پس جب آپ فارغ ہوں تو عبادت میں محنت کریں۔", "ظاہری مصروفیت کے بعد باطنی حضور اور ذکر کی طرف متوجہ ہونا۔", true),
            VerseItem(94, 8, "94:8", "وَإِلَىٰ رَبِّكَ فَارْغَب", "And to your Lord direct your longing.", "اور اپنے رب ہی کی طرف رغبت رکھیں۔", "دل کی تمام امیدیں اور توجہ صرف پروردگار کی جانب مرکوز رکھنا۔", true)
        ),
        103 to listOf(
            VerseItem(103, 1, "103:1", "وَالْعَصْرِ", "By time,", "زمانے کی قسم!", "امام شافعی فرماتے ہیں کہ اگر لوگ صرف اسی سورت پر تدبر کر لیں تو ان کے لیے کافی ہو۔", true),
            VerseItem(103, 2, "103:2", "إِنَّ الْإِنسَانَ لَفِي خُسْرٍ", "Indeed, humanity is in loss,", "بے شک انسان گھاٹے میں ہے۔", "غفلت میں گزرتا وقت برف کی طرح پگھل رہا ہے۔", true),
            VerseItem(103, 3, "103:3", "إِلَّا الَّذِينَ آمَنُوا وَعَمِلُوا الصَّالِحَاتِ وَتَوَاصَوْا بِالْحَقِّ وَتَوَاصَوْا بِالصَّبْرِ", "Except for those who have believed, done righteous deeds, and advised each other to truth and advised each other to patience.", "سوائے ان لوگوں کے جو ایمان لائے اور نیک عمل کیے اور ایک دوسرے کو حق کی اور صبر کی وصیت کی۔", "نجات کے چار ستون: پختہ ایمان، نیک عمل، حق کی تلقین اور صبر و استقامت۔", true)
        ),
        112 to listOf(
            VerseItem(112, 1, "112:1", "قُلْ هُوَ اللَّهُ أَحَدٌ", "Say: He is Allah, the Indivisible One.", "کہہ دیجیے کہ وہ اللہ ایک (یکتا) ہے۔", "خالص توحید — حدیث کے مطابق یہ سورت ثلثِ قرآن کے برابر ہے۔", true),
            VerseItem(112, 2, "112:2", "اللَّهُ الصَّمَدُ", "Allah, the Eternal Refuge.", "اللہ بے نیاز (سب کا سہارا) ہے۔", "ہر مخلوق اس کی محتاج ہے اور وہ کسی کا محتاج نہیں۔", true),
            VerseItem(112, 3, "112:3", "لَمْ يَلِدْ وَلَمْ يُولَدْ", "He neither begets nor is born,", "نہ اس سے کوئی پیدا ہوا اور نہ وہ کسی سے پیدا ہوا۔", "اللہ تعالیٰ تمام مادی و زمانی حدود سے پاک ہے۔", true),
            VerseItem(112, 4, "112:4", "وَلَمْ يَكُن لَّهُ كُفُوًا أَحَدٌ", "Nor is there to Him any equivalent.", "اور اس کا کوئی ہمسر نہیں۔", "کمالِ تنزیہ کے ساتھ بندے کے دل سے بے پناہ قرب۔", true)
        )
    )

    val classicalWorks: List<ClassicalWork> = listOf(
        ClassicalWork(
            id = "ghazali_heart",
            author = "Imam Abu Hamid al-Ghazali (d. 1111)",
            title = "Ihya Ulum al-Din — The Mirror of the Heart",
            era = "5th/11th Century · Baghdad & Tus",
            arabicExcerpt = "اعْلَمْ أَنَّ مِثَالَ الْقَلْبِ كَالْمِرْآةِ، وَمِثَالَ الْعُلُومِ كَالصُّوَرِ، فَلَا تَتَجَلَّى حَقَائِقُ الْعُلُومِ فِي الْقَلْبِ إِلَّا إِذَا صُقِلَتْ مِرْآتُهُ بِالذِّكْرِ وَالصِّدْقِ وَتَرْكِ الْغَفْلَةِ.",
            englishTranslation = "Know that the heart is like a polished mirror, and true forms of knowledge are like reflections within it. The realities of knowledge do not shine clearly in the heart until its mirror is polished through remembrance (dhikr), truthfulness (sidq), and abandoning heedlessness.",
            commentary = "Al-Ghazali frames epistemology and spiritual purification as one unified discipline. Tap any Arabic word above to inspect its Qur'anic root."
        ),
        ClassicalWork(
            id = "ghazali_mishkat",
            author = "Imam Abu Hamid al-Ghazali (d. 1111)",
            title = "Mishkat al-Anwar — The Niche of Lights",
            era = "5th/11th Century",
            arabicExcerpt = "النُّورُ الْحَقِيقِيُّ هُوَ مَا يَظْهَرُ بِنَفْسِهِ وَيُظْهِرُ غَيْرَهُ، وَبَصِيرَةُ الْقَلْبِ أَعْلَى مِنَ الْبَصَرِ الظَّاهِرِ لِأَنَّهَا تُدْرِكُ الْمَعَانِيَ وَالْحَقَائِقَ.",
            englishTranslation = "True light (nur) is that which is manifest in itself and makes other things manifest. The inner vision of the heart (basirah) surpasses physical sight, because physical sight sees only surfaces while inner vision perceives meanings and enduring realities.",
            commentary = "A classic reflection for systems thinkers: seeing beyond surface symptoms into underlying structure and meaning."
        ),
        ClassicalWork(
            id = "ibn_arabi_heart",
            author = "Muhyiddin Ibn Arabi (d. 1240)",
            title = "Al-Futuhat al-Makkiyya — Spaciousness of the Heart",
            era = "6th–7th/12th–13th Century · Andalusia & Damascus",
            arabicExcerpt = "لَقَدْ صَارَ قَلْبِي قَابِلًا كُلَّ صُورَةٍ، وَالْمَعْرِفَةُ تَتَّسِعُ بِقَدْرِ صَفَاءِ الْقَلْبِ وَتَحَقُّقِهِ بِالْعُبُودِيَّةِ وَالْحَقِّ.",
            englishTranslation = "My heart has become capable of receiving every form; direct recognition (ma'rifah) expands in proportion to the clarity of the heart and its grounding in humble servanthood ('ubudiyyah) and Truth (Al-Haqq).",
            commentary = "In Akbarian scholarship, intellectual humility and receptivity allow the intellect to witness new horizons cleanly."
        ),
        ClassicalWork(
            id = "ibn_ataillah_hikam",
            author = "Ibn Ata'illah al-Iskandari (d. 1309)",
            title = "Al-Hikam — Aphorisms on Trust & Striving",
            era = "7th–8th/13th–14th Century · Alexandria & Cairo",
            arabicExcerpt = "مِنْ عَلَامَاتِ الِاعْتِمَادِ عَلَى الْعَمَلِ نُقْصَانُ الرَّجَاءِ عِنْدَ وُجُودِ الزَّلَلِ. أَرِحْ نَفْسَكَ مِنَ التَّدْبِيرِ، فَمَا قَامَ بِهِ غَيْرُكَ عَنْكَ لَا تَقُمْ بِهِ لِنَفْسِكَ.",
            englishTranslation = "One of the signs of relying upon your own deeds rather than Divine grace is losing hope whenever you stumble. Rest your soul from anxious self-management; what Another has undertaken for you, do not exhaust yourself trying to control.",
            commentary = "Shadhili commentators clarify: Ibn Ata'illah heals anxious obsession with controlling outcomes beyond human agency."
        ),
        ClassicalWork(
            id = "rumi_masnavi",
            author = "Mawlana Jalal al-Din Rumi (d. 1273)",
            title = "Masnavi-ye Ma'navi — Book I: Listening & Stillness",
            era = "7th/13th Century · Konya",
            arabicExcerpt = "اسْتَمِعْ إِلَى حِكْمَةِ الصَّمْتِ وَالْحُبِّ؛ فَإِنَّ الْعِلْمَ بِغَيْرِ حُبٍّ وَصَبْرٍ قِشْرٌ بِلَا لُبٍّ، وَالْقَلْبُ السَّكِينُ يَسْمَعُ نِدَاءَ الْحَقِّ.",
            englishTranslation = "Listen to the wisdom of stillness and love: knowledge without love and steadfastness is a shell without a kernel. Only the tranquil heart (qalb sakin) hears the subtle call of the Real amidst the noise of the world.",
            commentary = "Rumi bridges scholarly reason ('aql juz'i) with luminous spiritual intelligence ('aql kulli) grounded in presence and compassion."
        )
    )
}
