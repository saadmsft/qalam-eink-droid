#!/usr/bin/env python3
"""Builds the complete offline Quranic Arabic Roots & Word-Index JSON for BAYAN
from MIT-licensed quranRoots.json + quran_v2.json (AbstractThinker0/quran-roots & tadabor),
enriched with scholarly English & Urdu meanings for core/high-frequency roots.
"""

import json
import re
from collections import Counter, defaultdict
from pathlib import Path

DIACRITICS = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
NON_ARABIC = re.compile(r"[^\u0621-\u064A]")

TRANSLIT_MAP = {
    "ا": "ʾ", "أ": "ʾ", "إ": "ʾ", "آ": "ʾ", "ء": "ʾ", "ؤ": "ʾ", "ئ": "ʾ",
    "ب": "b", "ت": "t", "ث": "th", "ج": "j", "ح": "ḥ", "خ": "kh",
    "د": "d", "ذ": "dh", "ر": "r", "ز": "z", "س": "s", "ش": "sh",
    "ص": "ṣ", "ض": "ḍ", "ط": "ṭ", "ظ": "ẓ", "ع": "ʿ", "غ": "gh",
    "ف": "f", "ق": "q", "ك": "k", "ل": "l", "م": "m", "ن": "n",
    "ه": "h", "و": "w", "ي": "y", "ى": "y", "ة": "h",
}

# Rich curated English + Urdu meanings & contemplative nuances for foundational & high-frequency roots
ENRICHED = {
    "اله": ("God, divinity, worship, ultimate devotion", "معبود، الوہیت، عبادت، یکتائی", "Al-Ilah / Allah — the Sole Reality worthy of love, awe, and surrender."),
    "ربب": ("Nurturing Lord, Sustainer, gradual cultivation (tarbiyah)", "پروردگار، پالنے والا، تربیت فرمانے والا", "Rabb is never a distant ruler—it signifies tender, continuous nurturing toward perfection."),
    "رحم": ("Mercy, womb (rahim), enveloping compassion", "رحمت، مہربانی، شفقت، رحم", "Ibn Arabi emphasizes that Divine Mercy precedes and encompasses all existence."),
    "علم": ("Knowledge, sign/landmark ('alamah), cosmos ('alam)", "علم، جاننا، نشانی، جہان (عالم)", "The cosmos ('alam) shares the exact root of 'alamah (sign): creation itself is a readable book."),
    "قول": ("Speech, word, articulate utterance, declaration", "کہنا، بات، قول، فرمان", "Revealed speech (Qawl) brings meaning from unseen thought into luminous clarity."),
    "كون": ("Being, coming into existence, 'Kun' (Be!)", "ہونا، وجود، کائنات، حکمِ کُن", "All contingency unfolds from the Divine command 'Kun fa-yakun'."),
    "امن": ("Faith, inner security, trustworthiness (amanah)", "ایمان، امن، امانت، اطمینان", "Iman shares its root with amn (safety/peace): true faith anchors the heart in serenity."),
    "قلب": ("Heart, innermost core, turning/transforming", "دل، قلب، پلٹنا، باطن", "Al-Ghazali notes the heart is called 'qalb' because it constantly turns; dhikr steadies its axis."),
    "حمد": ("Praise fused with love, gratitude, and recognition of beauty", "حمد، تعریف، شکر گزاری", "Distinct from flattery, hamd recognizes willing beauty and generosity."),
    "هدي": ("Gentle guidance, illuminating the path, gift", "ہدایت، رہنمائی، سیدھا راستہ دکھانا", "Hidayah carries tenderness—illuminating the trail without coercion."),
    "عبد": ("Servitude, devotion, humble belonging ('ubudiyyah)", "بندگی، عبادت، عبدیت", "In classical Tasawwuf, 'ubudiyyah is total freedom from false masters."),
    "نور": ("Light, radiance, clarity disclosing truth", "نور، روشنی، بصیرت، اجالا", "Al-Ghazali's Mishkat al-Anwar distinguishes physical light from the Light of discernment."),
    "ذكر": ("Remembrance, mindful presence, honor, reminder", "ذکر، یادِ الٰہی، نصیحت، حضورِ قلب", "The opposite of dhikr is ghaflah (heedless autopilot). Dhikr awakens presence."),
    "حقق": ("Truth, reality, right, what is firm and undeniable", "حق، سچائی، حقیقت، ثابت ہونا", "Al-Haqq names God as Ultimate Reality—grounding both truth and justice."),
    "صبر": ("Steadfastness, composure under pressure, perseverance", "صبر، ثابت قدمی، برداشت، استقامت", "Active moral stability—holding one's compass true when storms hit."),
    "شكر": ("Gratitude, visible flourishing in response to blessing", "شکر، قدر دانی، احسان مندی", "Al-Ghazali defines shukr in knowledge of the Giver, joy of heart, and service."),
    "حسن": ("Beauty, excellence, craftsmanship, benevolence (ihsan)", "احسان، خوبصورتی، عمدگی، بھلائی", "Unites ethics, aesthetics, and devotion into luminous excellence."),
    "قلم": ("Reed pen, precision cutting/shaping for writing", "قلم، لکھنا، علم کی حفاظت", "The earliest revelation honors teaching by the Pen—preserving wisdom across ages."),
    "شرح": ("Expanding, opening wide, clarifying commentary", "شرح، کھولنا، کشادگی، انشراحِ صدر", "Denotes both expansion of the heart (94:1) and unfolding compressed meaning."),
    "يسر": ("Ease, flow, gentle accessibility", "آسانی، سہولت، یُسر", "With every definite hardship ('usr) are paired two eases ('yusran')."),
    "عسر": ("Hardship, constriction, narrow passage", "تنگی، دشواری، مشکل", "Paired with ease in Surah Ash-Sharh to reveal grace inside difficulty."),
    "عصر": ("Declining afternoon, epoch/time, pressing out essence", "زمانہ، عصر، نچوڑ نکالنا", "Time presses life like a harvest press—only faith, truth, and patience endure."),
    "احد": ("Absolute, indivisible Oneness", "یکتا، اکیلا، احدیت", "Utter uniqueness beyond numerical counting, with no peer or parts."),
    "صمد": ("Eternal Refuge, Uncaused Support", "بے نیاز، سب کا سہارا، الصمد", "Every contingent system depends on another; Al-Samad sustains all."),
    "سكن": ("Stillness, tranquility, dwelling, sakinah", "سکون، سکینت، اطمینان، مسکن", "Sakinah is the calm serenity descending on a heart anchored in trust."),
    "وكل": ("Entrusting an affair, active reliance (tawakkul)", "توکل، بھروسہ، کارساز، وکیل", "Tie your camel with mastery, then surrender anxiety to the Disposer of Affairs."),
    "عرف": ("Experiential recognition, gnosis (ma'rifah), goodness", "معرفت، پہچان، نیکی (معروف)", "Tasted, lived knowing that transforms the knower."),
    "فني": ("Passing away of transient ego before the Enduring", "فنا، مٹ جانا، ناپائیداری", "Paired with baqa' (subsistence in the Real)."),
    "نفس": ("Self/soul (nafs), breath (nafas), preciousness", "نفس، جان، روح، سانس", "Refined from reactive impulse to serene mutma'innah."),
    "صرط": ("Clear, wide highway leading straight to the goal", "سیدھا راستہ، صراطِ مستقیم", "Prayed seventeen times daily as a living calibration of balance."),
    "ملك": ("Sovereignty, rightful dominion, unseen realm (malakut)", "بادشاہی، ملکیت، ملکوت", "Al-Ghazali contrasts visible mulk with the intelligible spiritual malakut."),
    "خلق": ("Creating with exact measure, inner character (khuluq)", "تخلیق، پیدا کرنا، اخلاق، خُلق", "Outer creation (khalq) and inner character (khuluq) share one root."),
    "عمل": ("Purposeful action, craft, embodied deed", "عمل، کام، کردار، نیک عمل", "Faith in the Qur'an is consistently wedded to constructive righteous action."),
    "حبب": ("Love, seed (habbah) holding living potential", "محبت، عشق، دانہ، بیج", "Love is the seed from which courage, mercy, and wisdom sprout."),
    "فلق": ("Cleaving open—splitting dawn from night or seed to shoot", "پھاڑنا، صبح کا پھوٹنا، فلق", "Every breakthrough belongs to the Lord of Daybreak."),
    "سمو": ("Name (ism), elevation, sky/heavens (sama')", "نام (اسم)، بلندی، آسمان (سماء)", "To name a thing truly is to elevate it into conscious recognition."),
    "كتب": ("Writing, binding together, Scripture (Kitab), decree", "لکھنا، کتاب، فرض، نوشتہ", "Al-Kitab gathers scattered revelations into unified enduring guidance."),
    "قرأ": ("Reciting, gathering together, reading (Qur'an)", "پڑھنا، تلاوت، جمع کرنا، قرآن", "The very first imperative of revelation: Iqra'—read in the Name of your Lord."),
    "صلي": ("Prayer (salah), connection, turning closely toward", "نماز، صلوٰۃ، دعا، رحمت", "Salah re-aligns human rhythm five times daily with the solar arc."),
    "زكو": ("Purification, growth, nourishing charity (zakah)", "پاکیزگی، تزکیہ، نشوونما، زکوٰۃ", "Purifying wealth and heart (tazkiyah) unlocks genuine spiritual growth."),
    "وقي": ("Mindful protection, God-consciousness, shielding (taqwa)", "تقویٰ، پرہیزگاری، بچاؤ، احتیاط", "Walking through thorny terrain with awake, careful grace."),
    "غفر": ("Covering over, forgiving, protective shield (maghfirah)", "مغفرت، بخشش، ڈھانپ لینا", "Al-Ghaffar conceals faults with mercy and heals their root."),
    "توب": ("Turning back, repentance, returning to alignment (tawbah)", "توبہ، پلٹنا، رجوع کرنا", "Human tawbah is turning back; Divine tawbah is turning toward the servant with grace."),
    "رضي": ("Contentment, serene pleasure, harmony (rida)", "رضا، خوشنودی، راضی ہونا", "The highest peaceful station: the soul pleased with its Lord and He with it."),
    "خشع": ("Humble stillness, awe-filled presence (khushu')", "خشوع، عاجزی، دل کا جھک جانا", "When awareness becomes so still that distraction drops away."),
    "فكر": ("Deep reflection, contemplative thought (tafakkur)", "غور و فکر، تفکر، سوچنا", "An hour of sincere tafakkur is praised by the sages as luminous worship."),
    "عقل": ("Intellect, binding/discerning reason, tether ('aql)", "عقل، سمجھ بوجھ، باندھنا", "Reason that restrains impulse and discerns coherence in creation's signs."),
    "بصر": ("Sight, penetrating inner insight (basirah)", "بصیرت، دیکھنا، بینائی", "Seeing past surface appearances into deeper structural reality."),
    "سمع": ("Hearing, attentive listening, responsiveness", "سننا، سماعت، توجہ سے سننا", "True listening precedes true understanding."),
    "سلم": ("Peace, wholeness, safety, surrender (Islam / Salam)", "سلامتی، امن، اسلام، تسلیم", "Wholeness of heart (qalb salim) born from aligning with Truth."),
    "صدق": ("Truthfulness, alignment of word and deed, charity (sadaqah)", "سچائی، صدق، تصدیق، صدقہ", "Sincere alignment between inward conviction and outward action."),
    "عدل": ("Justice, equilibrium, fair balance ('adl)", "عدل، انصاف، توازن، برابری", "Placing every right in its proper proportion."),
    "حكم": ("Wisdom (hikmah), sound judgment, restraint from folly", "حکمت، دانائی، فیصلہ، حکم", "Putting the right word and action in the right place at the right time."),
    "خير": ("Goodness, choiceworthy excellence, benefit", "خیر، بھلائی، بہتری", "Enduring benefit that uplifts creation."),
    "نعم": ("Blessing, grace, soft ease (ni'mah)", "نعمت، احسان، آسودگی", "Every breath and faculty is an unmerited grace."),
    "دعو": ("Calling out, supplication (du'a), invitation (da'wah)", "دعا، پکارنا، دعوت دینا", "The intimate dialogue of the needy heart with the All-Near."),
    "قرب": ("Nearness, intimacy, offering drawn close (qurb)", "قرب، نزدیکی، تقرب", "He is nearer to the human being than their own jugular vein (50:16)."),
    "حيي": ("Life, vitality, living reality (Al-Hayy), modesty (haya')", "زندگی، حیات، زندہ، حیا", "True life is spiritual wakefulness, not merely biological pulse."),
    "موت": ("Death, stillness, transition beyond temporal form", "موت، وفات، فنائیت", "Remembering mortality clarifies what genuinely matters today."),
    "جعل": ("Making, appointing, transforming state", "بنانا، مقرر کرنا، قرار دینا", "Shaping raw potential into purposeful order."),
    "نظر": ("Looking attentively, contemplating, awaiting", "دیکھنا، غور کرنا، نظر", "Invites scientific and spiritual observation of horizons and selves."),
    "ايه": ("Sign, miracle, verse (ayah)", "آیت، نشانی، علامت", "Both verses of scripture and phenomena of nature are called ayat—signs."),
    "سبح": ("Glorifying, swimming smoothly in orbit (tasbih)", "تسبیح، پاکی بیان کرنا، تیرنا", "Celestial bodies 'swim' in orbit (36:40) just as creation glorifies the Transcendent."),
    "سجد": ("Prostration, utter humility before the Real (sujud)", "سجدہ، جھکنا، عاجزی", "The posture of maximum nearness to Allah."),
    "جود": ("Generosity, excellence, nobility", "سخاوت، عمدگی، جود", "Overflowing goodness without stinginess."),
    "فتح": ("Opening, breakthrough, decisive clarity (fath)", "فتح، کھولنا، کشادگی، کامیابی", "Al-Fattah opens closed horizons in knowledge and life."),
    "رزق": ("Sustenance, provision—material, intellectual, and spiritual", "رزق، روزی، عطا، فراہمی", "Includes food, clarity, wisdom, and noble companionship."),
    "شفي": ("Healing, restoration, clarity (shifa')", "شفا، تندرستی، دل کا علاج", "The Qur'an describes itself as healing for what lies within the breasts."),
    "بشر": ("Glad tidings (bushra), human skin/presence", "خوشخبری، بشارت، انسان", "Hope-giving good news that brightens the countenance."),
    "نذر": ("Gentle warning, awakening from heedlessness, vow", "تنبیہ، خبردار کرنا، نذر", "Compassionate caution before preventable harm."),
    "ولي": ("Close friend, guardian, protector (wali / awliya')", "دوست، ولی، سرپرست، قریب", "Intimate loyalty and guardianship in faith."),
    "نصر": ("Help, decisive support, victory (nasr)", "مدد، نصرت، فتح", "Divine assistance accompanying steadfast effort."),
    "عزز": ("Dignity, honor, invulnerable strength ('izzah)", "عزت، غلبہ، وقار، عزیز", "True dignity flows from connection to Al-Aziz, never from ego."),
    "قدر": ("Measure, exact proportion, power, Night of Decree (Qadr)", "قدر، اندازہ، قدرت، تقدیر", "Everything in the cosmos is created in precise mathematical measure."),
    "سير": ("Journeying, traveling across earth and inner horizons", "سفر، چلنا، سیرت", "Travel through the earth and observe how laws of history unfold."),
    "طهر": ("Purity, cleanliness of body, speech, and heart (taharah)", "پاکیزگی، طہارت، صفائی", "Outward cleanliness mirrors inward clarity."),
    "يقن": ("Settled certainty (yaqin), clear water coming to rest", "یقین، پختہ اعتماد، عین الیقین", "Stages of certainty: 'ilm al-yaqin, 'ayn al-yaqin, haqq al-yaqin."),
    "اخو": ("Brotherhood, kinship, solidarity (ukhuwwah)", "بھائی چارہ، اخوت، رشتہ", "Faith weaves diverse peoples into a compassionate family."),
    "أرض": ("Earth, grounded humility, habitable world", "زمین، ارض", "Stewardship (khilafah) calls us to care for the earth responsibly."),
    "شمس": ("Sun, clarity, radiant daylight", "سورج، شمس، آفتاب", "A visible sign of ordered celestial rhythm."),
    "قمر": ("Moon, reflected luminous serenity, lunar months", "چاند، قمر، مہتاب", "Governs the Hijri contemplative calendar."),
    "ليل": ("Night, quiet sanctuary for reflection and tahajjud", "رات، لیل، شبِ عبادت", "Stillness of night softens distraction and opens the heart."),
    "نهار": ("Daytime, flowing light for purposeful livelihood", "دن، نہار، روشنی کا وقت", "Balances nocturnal stillness with constructive daytime service."),
    "بحر": ("Vast ocean, deep expansiveness", "سمندر، بحر، وسعت", "Metaphor for inexhaustible Divine words and wisdom (18:109)."),
    "ماء": ("Water, source of all physical and spiritual life", "پانی، آب، زندگی کا سرچشمہ", "Revelation revives barren hearts as rain revives barren earth."),
    "شجر": ("Tree, branching growth, rootedness", "درخت، شجر", "A good word is like a firm-rooted tree whose branches reach the sky (14:24)."),
    "جنن": ("Garden (jannah), hidden/veiled, unseen", "جنت، باغ، ڈھکا ہوا", "Dense shade, flowing rivers, and peaceful communion."),
    "نبي": ("Prophet (nabi), elevated tidings from the Unseen", "نبی، پیغمبر، خبر دینے والا", "Bringer of transformative guidance and mercy."),
    "رسل": ("Messenger (rasul), sending forth with purpose (risalah)", "رسول، بھیجنا، پیغامِ حق", "Entrusted with delivering clarity faithfully."),
    "وحي": ("Subtle swift revelation, inspiration (wahy)", "وحی، الہام، خفیہ اشارہ", "Direct, clear communication from the Divine."),
    "روح": ("Spirit (ruh), gentle breeze, relief/mercy (rawh)", "روح، تازگی، رحمت، سکون", "Shares its root with rawh (soothing breeze) and rayhan (fragrance)."),
    "ملا": ("Angels (mala'ikah), council, filling", "فرشتے (ملائکہ)، مجلس، بھرنا", "Luminous messengers executing cosmic order."),
    "سأل": ("Asking, inquiring, accountability (mas'ul)", "سوال کرنا، پوچھنا، بازپرس", "Sincere inquiry opens knowledge; every faculty is accountable."),
    "جوب": ("Answering, responding cleanly (istijabah)", "جواب دینا، قبول کرنا، لبیک", "Al-Mujib responds to the sincere call."),
    "وجد": ("Finding, encountering, existential presence (wujud)", "پانا، وجود، وجد", "Used by classical philosophers for being (wujud) and by Sufis for ecstatic finding."),
    "شهد": ("Witnessing, direct presence (shuhud), testimony", "گواہی، مشاہدہ، حاضر ہونا", "Al-Shahid is Witness over every moment; shahadah is conscious testimony."),
    "غيب": ("The Unseen realm (ghayb), beyond sensory grasp", "غیب، پوشیدہ حقیقت", "Faith honors reality beyond what instruments alone can measure."),
    "وحد": ("Oneness, unity, integration (tawhid)", "وحدت، توحید، یکتائی", "Unifying scattered aims under one transcendent purpose."),
    "فرق": ("Distinguishing truth from falsehood (furqan), parting", "فرق کرنا، فرقان، تمیز", "Discernment—the criterion separating signal from noise."),
    "جمع": ("Gathering, synthesizing, Friday assembly (Jumu'ah)", "جمع کرنا، اجتماع، جمعہ", "Bringing scattered hearts and insights into harmony."),
    "قصد": ("Balanced middle way, clear intent (qasd / maqasid)", "قصد، ارادہ، میانہ روی، مقاصد", "Walk with moderation and clear purpose (31:19)."),
    "سعي": ("Diligent striving, purposeful walk (sa'y)", "کوشش، سعی، جدوجہد", "A person has only that for which they sincerely strive (53:39)."),
    "فلح": ("Thriving, cleaving soil to cultivate lasting success (falah)", "فلاح، کامیابی، کاشت کرنا", "True success is cultivated patiently like a living harvest."),
    "فوز": ("Ultimate triumph, attaining safety and joy (fawz)", "کامیابی، فوزِ عظیم، نجات", "Enduring fulfillment beyond fleeting applause."),
    "أدب": ("Refinement, spiritual courtesy, disciplined grace", "ادب، شائستگی، تہذیب", "The Sufi masters say: the entire path is adab."),
    "خوف": ("Reverent awe, protective caution", "خوف، خشیت، ڈر", "Paired with raja' (hope) like two wings of a bird."),
    "رجو": ("Luminous hope, noble expectation (raja')", "امید، رجا، توقع", "Hope in Divine mercy fuels tireless constructive effort."),
    "حزن": ("Grief, sorrow, rough ground", "غم، حزن، اداسی", "La tahzan—do not grieve, indeed Allah is with us (9:40)."),
    "فرح": ("Joy, delight—in grace rather than arrogance", "خوشی، فرحت، مسرت", "Rejoice in Allah's grace and mercy—that is better than all they accumulate (10:58)."),
    "أمن": ("Trust, peace, faithfulness", "امن، ایمان، امانت", "Safety of heart rooted in truthfulness."),
    "برر": ("Spacious righteousness, filial kindness (birr)", "نیکی، بِر، وسعت، بھلائی", "Deep, expansive goodness toward God and creation (2:177)."),
    "نفع": ("Genuine benefit, usefulness (naf')", "نفع، فائدہ، افادیت", "The best of people are those most beneficial to people."),
    "صلح": ("Soundness, repair, reconciliation, peace-making (islah)", "اصلاح، صلح، نیکی، درستگی", "Constructive healing of self, systems, and community."),
    "فسد": ("Corruption, decay, imbalance (fasad)", "فساد، بگاڑ، خرابی", "What happens when stewardship and justice are abandoned."),
    "ظلم": ("Darkness, placing a thing out of its rightful place (zulm)", "ظلم، اندھیرا، ناانصافی", "Injustice is literally putting something where it does not belong."),
    "نور": ("Light, radiance, clarity disclosing truth", "نور، روشنی، بصیرت، اجالا", "Al-Ghazali's Mishkat al-Anwar distinguishes physical light from the Light of discernment."),
    "حمل": ("Carrying a trust or responsibility", "اٹھانا، بارِ امانت، حمل", "Humanity accepted the Trust (amanah) of moral agency."),
    "عهد": ("Covenant, solemn promise, fidelity ('ahd)", "عہد، وعدہ، پیمان", "Keeping covenants is a hallmark of integrity."),
    "وفي": ("Fulfilling completely, loyalty, faithfulness (wafa')", "وفا، پورا کرنا، ایفائے عہد", "Completing commitments cleanly without cutting corners."),
    "بني": ("Building, structural architecture (bunyan), children", "تعمیر، عمارت، بنیاد", "Like a solid, interlocking structure (bunyanun marsus, 61:4)."),
    "وزن": ("Balance, scale, calibrated proportion (mizan)", "وزن، میزان، توازن، ترازو", "Do not transgress the cosmic balance (55:8)."),
    "مشي": ("Walking humbly, steady gait", "چلنا، عاجزی سے چلنا", "The servants of Al-Rahman walk upon the earth gently (25:63)."),
    "صمت": ("Dignified silence, reflective restraint", "خاموشی، سکوت، وقار", "Silence before hasty words guards wisdom."),
    "شوق": ("Yearning, deep spiritual longing", "شوق، تڑپ، اشتیاق", "The pull of the heart toward its Origin."),
    "زهد": ("Detachment, holding the world in the hand not the heart", "زہد، بے رغبتی، قناعت", "Freedom from being owned by what you own."),
    "قوم": ("Standing firm, uprightness, sustaining (Al-Qayyum), people/nation", "کھڑا ہونا، استقامت، قائم رہنا، قوم", "Al-Qayyum sustains the entire cosmos; istiqamah is steady uprightness."),
    "طمن": ("Deep settled serenity, tranquil heart (itmi'nan)", "اطمینان، دل کا قرار، سکون", "Stillness of heart attained through remembrance of Allah (13:28)."),
    "اتي": ("Coming, bringing, giving cleanly (ita' al-zakah)", "آنا، عطا کرنا، لانا", "Used both for revelation arriving and giving charity faithfully."),
    "راي": ("Seeing, perceiving, inner vision (ru'yah)", "دیکھنا، بصیرت، رائے", "Seeing signs outwardly and perceiving meaning inwardly."),
    "كفر": ("Covering over truth, ingratitude, rejecting clear signs", "کفر، چھپانا، ناشکری، انکار", "Originally means a farmer covering seed with soil—hiding gratitude and truth."),
    "نزل": ("Sending down gently in stages (tanzil / nuzul)", "نازل کرنا، اتارنا، تنزیل", "Revelation descended gradually across 23 years to nurture real lives."),
    "ضلل": ("Wandering off path, losing bearings", "بھٹک جانا، گمراہی، راستہ کھو دینا", "Losing orientation—cured by returning to Al-Hadi (The Guide)."),
    "يوم": ("Day, epoch, decisive era (Yawm al-Din)", "دن، یوم، زمانہ", "Marks both daily time and the Day of ultimate clarity."),
    "دين": ("Way of life, faithful reckoning, debt/accountability (Din)", "دین، نظامِ حیات، جزا و سزا", "Connects daily worship, ethics, and ultimate accountability."),
    "عظم": ("Greatness, majesty, awe-inspiring depth ('azim)", "عظمت، بڑائی، جلال", "Subhana Rabbiyal-'Azim—recognizing transcendence beyond ego."),
    "كبر": ("Grandeur, majesty (Al-Kabir), or false human pride (kibr)", "کبریائی، بزرگی، یا تکبر", "Greatness belongs solely to Allah; humility adorns the human soul."),
    "صوم": ("Fasting, mindful abstention and self-mastery (sawm)", "روزہ، صوم، رک جانا، ضبطِ نفس", "Restrains appetite to awaken empathy, clarity, and taqwa."),
    "حجج": ("Pilgrimage (Hajj), decisive proof/argument (hujjah)", "حج، قصد کرنا، دلیل، حجت", "Journeying toward the Center of Tawhid."),
    "نفق": ("Spending generously in goodness (infaq), or hidden hypocrisy (nifaq)", "خرچ کرنا (انفاق)، یا منافقت (نفاق)", "Generosity opens the heart; hypocrisy hollows it."),
    "وعد": ("Solemn promise, appointed fulfillment (wa'd)", "وعدہ، اقرار، مقررہ وقت", "Allah never breaks His promise (3:9)."),
    "قضي": ("Decreeing completely, fulfilling, judging fairly (qada')", "فیصلہ کرنا، پورا کرنا، قضا", "Brings matters to wise completion."),
    "شرك": ("Associating rivals with the One (shirk), partnership", "شرک، شریک ٹھہرانا، شراکت", "Divided loyalties fragment the heart; Tawhid unifies it."),
    "ذنب": ("Fault, trailing consequence of misdeed (dhanb)", "گناہ، خطا، لغزش", "Erased cleanly by sincere tawbah and istighfar."),
    "كسب": ("Earning, moral/material acquisition (kasb)", "کمائی، کسب، عمل کا پھل", "Each soul reaps what it earnestly earns (2:286)."),
    "خرج": ("Emerging, bringing forth light from darkness (makhraj)", "نکلنا، باہر لانا، نجات کی راہ (مخرج)", "Whoever has taqwa—Allah makes for them a way out (makhraj, 65:2)."),
    "دخل": ("Entering cleanly with truthfulness and peace", "داخل ہونا، اندر جانا", "My Lord, cause me to enter a sound entrance (17:80)."),
    "امر": ("Command, affair, purposeful governance (amr)", "حکم، امر، معاملہ", "The realm of Divine command ('alam al-amr) operates beyond slow material friction."),
    "اهل": ("Family, worthy people, custodians (ahl)", "اہل، گھر والے، حقدار", "Ahl al-Dhikr, Ahl al-Kitab—stewards of a trust."),
    "صدر": ("Breast/chest (sadr), forefront, point of origin", "سینہ، صدر، آغاز", "Where constriction or spacious inshirah is felt."),
    "لسن": ("Tongue, articulate language (lisan)", "زبان، لسان، بیان", "Diversity of tongues and colors is a sign of Allah (30:22)."),
    "عين": ("Eye, flowing spring ('ayn), direct essence", "آنکھ، چشمہ، عینِ حقیقت", "Unites seeing and living water—insight nourishes like a spring."),
    "بيت": ("House, sacred sanctuary (Bayt Allah), verse of poetry", "گھر، بیت، خانہ کعبہ", "A house of stillness and hospitality."),
    "مسجد": ("Place of prostration (masjid)", "مسجد، سجدہ گاہ", "Wherever the heart bows in sincerity."),
    "نجم": ("Star, emerging in measured stages", "ستارہ، نجم", "Stars guide travelers across night deserts and oceans (16:16)."),
    "جبل": ("Mountain, firm rootedness, innate disposition", "پہاڑ، جبل، مضبوطی", "Steadfastness rooted deep beneath the surface."),
    "حبل": ("Rope, bond, covenant lifeline (habl Allah)", "رسی، حبلِ الٰہی، مضبوط تعلق", "Hold fast all together to the rope of Allah (3:103)."),
    "نعم": ("Blessing, grace, soft ease (ni'mah)", "نعمت، احسان، آسودگی", "Every breath and faculty is an unmerited grace."),
    "شكر": ("Gratitude, visible flourishing in response to blessing", "شکر، قدر دانی، احسان مندی", "Al-Ghazali defines shukr in knowledge of the Giver, joy of heart, and service."),
    "فقه": ("Deep nuanced understanding (fiqh)", "فقہ، گہری سمجھ، بصیرت", "Penetrating comprehension beyond surface literalism."),
    "دبر": ("Pondering ultimate consequences, deep contemplation (tadabbur)", "تدبر، غور و خوض، انجام سوچنا", "Will they not then ponder (yatadabbarun) the Qur'an? (47:24)."),
    "تلو": ("Following closely, reciting reflectively (tilawah)", "تلاوت، پیروی کرنا، پڑھنا", "Reciting scripture while following its guidance in life."),
    "نصح": ("Sincere counsel, pure unmixed goodwill (nasihah)", "نصیحت، خیر خواہی، خلوص", "The religion is sincere goodwill (al-din al-nasihah)."),
    "عفو": ("Pardoning completely, effacing without trace ('afw)", "عفو، درگزر، معاف کر دینا", "Al-'Afuww loves to pardon and erase faults completely."),
    "لطف": ("Subtle gentleness, unseen intricate kindness (lutf / Al-Latif)", "لطف، باریک بینی، پوشیدہ مہربانی", "Al-Latif weaves mercy through subtle causes we notice only in hindsight."),
    "ودد": ("Warm affectionate love, tender bond (wudd / Al-Wadud)", "محبت، دوستی، الودود", "Al-Wadud is the Loving One who places affection between sincere hearts."),
}


def norm_ar(text: str) -> str:
    s = DIACRITICS.sub("", text)
    s = (s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
          .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي"))
    return NON_ARABIC.sub("", s)


def translit_root(root_ar: str) -> str:
    chars = [TRANSLIT_MAP.get(ch, ch) for ch in root_ar if ch.strip()]
    return "-".join(chars)


def main():
    roots_raw = json.load(open("/tmp/quranRoots.json", encoding="utf-8"))
    quran = json.load(open("/tmp/quran_v2.json", encoding="utf-8"))

    flat_verses = []
    for surah in quran:
        for v in surah["verses"]:
            flat_verses.append((int(v["suraid"]), int(v["verseid"]), v["versetext"].split()))

    print(f"Loaded {len(roots_raw)} raw roots across {len(flat_verses)} verses")

    entries = []
    # Track normalized word -> (root_idx, count) to pick canonical root for each inflected surface form
    word_root_votes = defaultdict(Counter)

    for raw in roots_raw:
        r_name = raw["name"].strip()
        if not r_name or len(r_name) < 2:
            # Skip single-letter particles like 'ب', 'و', 'ا' from the root dictionary browse list
            continue

        occ_list = raw.get("occurences", [])
        total_count = int(raw.get("count", len(occ_list)))

        deriv_counter = Counter()
        sample_refs = []
        seen_ref_keys = set()

        for occ in occ_list:
            if ":" not in occ:
                continue
            v_str, w_str = occ.split(":", 1)
            vi = int(v_str)
            if vi < 0 or vi >= len(flat_verses):
                continue
            sura_no, ayah_no, words = flat_verses[vi]
            ref_key = f"{sura_no}:{ayah_no}"
            if len(sample_refs) < 6 and ref_key not in seen_ref_keys:
                sample_refs.append(ref_key)
                seen_ref_keys.add(ref_key)

            for w_part in w_str.split(","):
                w_part = w_part.strip()
                if not w_part.isdigit():
                    continue
                wi = int(w_part) - 1  # 1-based word index
                if 0 <= wi < len(words):
                    surface = words[wi].strip("۝۞ۚۖۗۘۙ،؛.:")
                    if surface:
                        deriv_counter[surface] += 1

        top_derivs = [w for w, _ in deriv_counter.most_common(6)]
        norm_key = norm_ar(r_name)
        enriched = ENRICHED.get(r_name) or ENRICHED.get(norm_key)

        idx = len(entries)
        for surface, cnt in deriv_counter.items():
            nw = norm_ar(surface)
            if len(nw) >= 2:
                word_root_votes[nw][idx] += cnt

        entry = {
            "r": " · ".join(list(r_name)),
            "k": r_name,
            "t": translit_root(r_name),
            "c": total_count,
            "d": top_derivs,
            "refs": sample_refs,
        }
        if enriched:
            entry["en"] = enriched[0]
            entry["ur"] = enriched[1]
            entry["n"] = enriched[2]
        entries.append(entry)

    # Sort entries by enriched + frequency descending so the most essential roots appear first,
    # while keeping ALL ~1,800+ Quranic roots searchable!
    order = sorted(range(len(entries)), key=lambda i: (0 if "en" in entries[i] else 1, -entries[i]["c"], entries[i]["k"]))
    old_to_new = {old: new for new, old in enumerate(order)}
    sorted_entries = [entries[i] for i in order]

    # Build final compact wordIndex: normalized_arabic_word -> new_root_index
    word_index = {}
    for nw, counter in word_root_votes.items():
        best_old = counter.most_common(1)[0][0]
        word_index[nw] = old_to_new[best_old]

    payload = {
        "version": 2,
        "source": "AbstractThinker0/quran-roots + tadabor (MIT) enriched with Urdu & English",
        "totalRoots": len(sorted_entries),
        "totalIndexedWords": len(word_index),
        "roots": sorted_entries,
        "wordIndex": word_index,
    }

    out_android = Path("qalam-eink-droid/app-bayan/src/main/assets/quran_roots_all.json")
    out_android.parent.mkdir(parents=True, exist_ok=True)
    out_android.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

    out_web = Path("qalam-eink-droid/docs/app/roots-data.js")
    out_web.write_text("window.QALAM_ALL_ROOTS=" + json.dumps(payload, ensure_ascii=False, separators=(",", ":")) + ";\n", encoding="utf-8")

    print(f"SUCCESS: {len(sorted_entries)} total Quranic roots, {len(word_index)} indexed inflected words")
    print(f"  Android asset: {out_android} ({out_android.stat().st_size // 1024} KB)")
    print(f"  Web/Mac asset: {out_web} ({out_web.stat().st_size // 1024} KB)")
    # Spot check
    for test_w in ["بِسْمِ", "الْحَمْدُ", "الرَّحْمَـٰنِ", "الْعَالَمِينَ", "الْمُسْتَقِيمَ", "الْقُلُوبُ", "تَطْمَئِنُّ", "وَالشَّمْسِ"]:
        nw = norm_ar(test_w)
        ri = word_index.get(nw)
        if ri is not None:
            e = sorted_entries[ri]
            print(f"  Spot check {test_w} -> {e['r']} ({e['t']}) count={e['c']} ur={e.get('ur','')}")
        else:
            print(f"  Spot check {test_w} (norm={nw}) -> NOT DIRECT")


if __name__ == "__main__":
    main()
