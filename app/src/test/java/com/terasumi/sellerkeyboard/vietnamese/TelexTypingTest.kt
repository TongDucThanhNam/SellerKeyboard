package com.terasumi.sellerkeyboard.vietnamese

import com.terasumi.sellerkeyboard.suggestion.SellerLexicon
import com.terasumi.sellerkeyboard.suggestion.TestEnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelexTypingTest {
    private val engine = TelexEngine()
    private val modern = TelexEngine { TonePlacement.MODERN }

    @Test
    fun everydayWords_acceptAnyKeyOrder() {
        val words = (
            "được người giúp gió gì giá giờ giữa giữ giặt giết giếng gửi địa nữa vừa chứa sữa cửa mưa " +
                "mua phía nghĩa nghiêng quý quá quên quyền quyết quần quốc quở quặng việt tiếng trường đường " +
                "hướng rượu hươu mười muốn chuyện khuyến khuỷu khuya thuở huơ thuê huệ tuần tuấn luật " +
                "xoăn hoặc hoàng loại ngoại ngoèo xoáy yêu yếu yếm yên ý cứu lưu hưu bưởi " +
                "tươi nước lược bước mượn ngượng cảm ơn ạ ừ ờ à ăn uống ấm ôm ông áo ốm ướt ĐƯỢC Đặt Ừ Ơi " +
                "không còn hàng nhận chuyển khoản sỉ lẻ đắk lắk dấu nhầm kiểu dáng kích cỡ thước bệnh " +
                "nhanh xanh chếch ếch ích lịch huỳnh huých huýt suýt tuyệt zậy zô bnhiêu kbiết"
            ).split(' ')
        words.forEach { word ->
            typingOrders(word).forEach { raw ->
                assertEquals("raw=$raw", word, engine.transform(raw))
                assertEquals("raw=$raw", word, engine.complete(raw))
            }
        }
    }

    @Test
    fun tonePlacement_followsTheChosenStyleOnOpenRimes() {
        assertEquals("hòa", engine.transform("hoaf"))
        assertEquals("khỏe", engine.transform("khoer"))
        assertEquals("thúy", engine.transform("thuys"))
        assertEquals("hoà", modern.transform("hoaf"))
        assertEquals("khoẻ", modern.transform("khoer"))
        assertEquals("thuý", modern.transform("thuys"))
        // Both styles agree once there is a coda, or when the u belongs to "qu".
        listOf(engine, modern).forEach {
            assertEquals("hoàn", it.transform("hoafn"))
            assertEquals("huỳnh", it.transform("huynhf"))
            assertEquals("quý", it.transform("quys"))
        }
    }

    @Test
    fun repeatedKey_cancelsTheMarkAndKeepsTheRestLiteral() {
        mapOf(
            "aaa" to "aa", "eee" to "ee", "ooo" to "oo", "ddd" to "dd", "aww" to "aw", "oww" to "ow",
            "uww" to "uw", "ww" to "w", "nhww" to "nhw", "ddww" to "đw", "ass" to "as",
            "tesst" to "test", "baff" to "baf", "xooong" to "xoong", "dduowww" to "đuoww"
        ).forEach { (raw, expected) -> assertEquals("raw=$raw", expected, engine.transform(raw)) }
    }

    @Test
    fun bareW_isTheLetterUHorn() {
        mapOf(
            "w" to "ư", "tw" to "tư", "nhw" to "như", "twf" to "từ", "chwa" to "chưa", "W" to "Ư",
            "dwowcj" to "dược", "ddwowcj" to "được"
        ).forEach { (raw, expected) -> assertEquals("raw=$raw", expected, engine.transform(raw)) }
    }

    @Test
    fun textThatIsNotVietnamese_staysAsTyped() {
        (
            "order good next free facebook shop ship size form fix web website when what with want " +
                "sale sales email feedback color code video hotel canada google iphone center glass class " +
                "text cart part add odd buddy book zalo tiktok shopee lazada livestream inbox freeship " +
                "messenger samsung window ok"
            ).split(' ').forEach { word -> assertEquals(word, engine.complete(word)) }
    }

    @Test
    fun finishedLoanwords_areRestoredButTheVietnameseSpellingStillWins() {
        listOf(
            "test", "best", "pass", "boss", "meet", "keep", "momo", "data", "photo", "wow", "www", "Test"
        ).forEach { word -> assertEquals(word, engine.complete(word)) }
        assertEquals("tét", engine.complete("tets"))
        assertEquals("viêt", engine.complete("vieet"))
        assertEquals("việt", engine.complete("vietej"))
    }

    @Test
    fun englishWords_areNotMisspeltByTelex() {
        val withEnglish = TelexEngine({ TestEnglishWords.words })
        (
            "different necessary coffee tomorrow expression officer office offer password expensive " +
                "success correct difficult traffic session mission horse major terms virus sofa queue " +
                "more down soon town those does goes rose nose taxi sorry arrive agree"
            ).split(' ').forEach { word -> assertEquals(word, withEnglish.complete(word)) }
        // While typing as well, so that the word does not jump at the space.
        listOf("diff", "differ", "coff", "coffee", "tomorr").forEach { keys ->
            assertEquals(keys, withEnglish.transform(keys))
        }
    }

    @Test
    fun aRepeatedKey_stillGetsAnEnglishWordPastTelex() {
        val withEnglish = TelexEngine({ TestEnglishWords.words })
        mapOf("hiss" to "his", "tesst" to "test", "lisst" to "list", "hass" to "has", "buss" to "bus")
            .forEach { (keys, word) -> assertEquals(word, withEnglish.complete(keys)) }
    }

    @Test
    fun everyVietnameseSyllable_isTypedAsWithoutTheEnglishWords() {
        val withEnglish = TelexEngine({ TestEnglishWords.words })
        val syllables = SellerLexicon.words.keys.filter { word -> word.all(Char::isLetter) }
        assertTrue(syllables.size > 900)
        syllables.forEach { word ->
            val keys = engine.decompose(word) ?: return@forEach
            assertEquals(keys, engine.transform(keys), withEnglish.transform(keys))
            assertEquals(keys, engine.complete(keys), withEnglish.complete(keys))
        }
    }

    @Test
    fun aToneCorrectedAtOnce_isStillVietnamese() {
        val withEnglish = TelexEngine({ TestEnglishWords.words })
        assertEquals("cá", withEnglish.complete("cars"))
        assertEquals("mà", withEnglish.complete("masf"))
        assertEquals("cái", withEnglish.complete("carsi"))
    }

    @Test
    fun chatAbbreviations_keepTheirStroke() {
        mapOf(
            "ddc" to "đc", "sddt" to "sđt", "ddt" to "đt", "ddh" to "đh", "ddag" to "đag",
            "ddthoaij" to "đthoại", "ddawsk" to "đắk", "ko" to "ko", "k" to "k", "vs" to "vs", "trc" to "trc"
        ).forEach { (raw, expected) -> assertEquals("raw=$raw", expected, engine.complete(raw)) }
    }

    @Test
    fun stopCodas_rejectTonesTheyCannotCarry_andAcceptACorrection() {
        assertEquals("matf", engine.transform("matf"))
        assertEquals("mát", engine.transform("matfs"))
        assertEquals("mạch", engine.transform("machj"))
    }

    @Test
    fun decompose_roundTripsVietnameseWordsAndRefusesTheRest() {
        listOf("việt", "Đường", "ĐƯỢC", "thuở", "hòa", "người", "order", "đ", "ừ").forEach { word ->
            val raw = requireNotNull(engine.decompose(word)) { word }
            assertEquals(word, engine.transform(raw))
        }
        // The other tone style is still editable; it is rewritten in the chosen style.
        assertEquals("hòa", engine.transform(requireNotNull(engine.decompose("hoà"))))
        listOf("", "test", "a1", "日本", "áá", "ship.").forEach { word ->
            assertEquals(word, null, engine.decompose(word))
        }
    }

    @Test
    fun everyViableSyllable_survivesEveryTypingOrder() {
        val initials = "b c ch d đ g gh gi h k kh l m n ng ngh nh ph qu r s t th tr v x".split(' ') + ""
        val rimes = (
            "a ai ao au ay âu ây e eo ê êu i ia iu iêu o oi oa oai oay oe ô ôi ơ ơi u ua ui uê uơ uy uôi ư ưa " +
                "ưi ưu ươi ươu ac ach am an ang anh ap at ăc ăm ăn ăng ăp ăt âc âm ân âng âp ât em en eng ep et " +
                "êch êm ên ênh êp êt ich im in inh ip it iêc iêm iên iêng iêp iêt oc om on ong op ot ôc ôm ôn " +
                "ông ôp ôt ơm ơn ơp ơt oan oang oat oăn oăt uc um un ung up ut uân uât uôc uôm uôn uông uôt " +
                "uyên uyêt uynh uyt ưc ưng ưt ươc ươm ươn ương ươp ươt"
            ).split(' ')
        var checked = 0
        initials.forEach { initial ->
            rimes.filter {
                // An open "uơ" is only written after these initials, and g + ia is read as gi + a.
                VietnameseOrthography.isViable(initial, it) &&
                    (it != "uơ" || initial in listOf("h", "kh", "th")) &&
                    !(initial == "g" && it.length > 1 && VietnameseOrthography.isVowel(it[1]))
            }.forEach { rime ->
                val stop = VietnameseOrthography.isStopCoda(rime)
                VietnameseTone.entries.filter { !stop || it.fitsStopCoda }.forEach { tone ->
                    val toneIndex = VietnameseOrthography.toneIndex(rime, TonePlacement.CLASSIC)
                    val word = initial + rime.mapIndexed { index, letter ->
                        if (index == toneIndex) VietnameseOrthography.withTone(letter, tone) else letter
                    }.joinToString("")
                    typingOrders(word).forEach { raw ->
                        assertEquals("raw=$raw", word, engine.transform(raw))
                    }
                    checked++
                }
            }
        }
        println("telex_syllables_checked=$checked")
        assertTrue("checked=$checked", checked > 5_000)
    }

    /** The word typed mark by mark, with the tone right after the vowels, and with marks last. */
    private fun typingOrders(word: String): List<String> {
        val inline = StringBuilder()
        val toneEarly = StringBuilder()
        val plain = StringBuilder()
        val shapes = StringBuilder()
        var tone = ""
        val letters = word.map { char ->
            val (letter, letterTone) = VietnameseOrthography.withoutTone(char.lowercaseChar())
            letterTone?.let { tone = it.command.withCaseOf(char).toString() }
            letter to char
        }
        val lastVowel = letters.indexOfLast { VietnameseOrthography.isVowel(it.first) }
        letters.forEachIndexed { index, (letter, source) ->
            val base = VietnameseOrthography.baseOf(letter).withCaseOf(source)
            val key = when (letter) {
                'â' -> "a"
                'ê' -> "e"
                'ô' -> "o"
                'đ' -> "d"
                'ă', 'ơ', 'ư' -> "w"
                else -> ""
            }.let { if (source.isUpperCase()) it.uppercase() else it }
            inline.append(base).append(key)
            toneEarly.append(base).append(key)
            plain.append(base)
            when {
                // đ is normally typed as "dd" up front, and a single w is enough for ươ.
                letter == 'đ' -> plain.append(key)
                key.lowercase() == "w" && shapes.contains("w", ignoreCase = true) -> Unit
                else -> shapes.append(key)
            }
            if (index == lastVowel) toneEarly.append(tone)
        }
        return listOf("$inline$tone", "$toneEarly", "$plain$shapes$tone", "$plain$tone$shapes")
    }
}
