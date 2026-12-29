package com.terasumi.sellerkeyboard.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCandidateEngineTest {
    private val dictionary = mapOf(
        "shipping" to 100,
        "shop" to 90,
        "cảm" to 100,
        "ơn" to 90,
        "đơn" to 80,
        "hàng" to 70,
        "price" to 60
    )
    private val engine = LocalCandidateEngine(
        dictionary = dictionary,
        nextWords = mapOf("cảm" to listOf("ơn"), "đơn" to listOf("hàng"))
    )

    @Test
    fun prefixAndMixedLanguageCandidates_areRankedLocally() {
        val suggestions = engine.suggest(CandidateQuery(currentToken = "sh", maxResults = 3))
        assertTrue(suggestions.any { it.text == "shipping" })
        assertTrue(suggestions.any { it.text == "shop" })
    }

    @Test
    fun protectedSellerTokens_areNeverCorrected() {
        val tokens = listOf(
            "ORD-12345", "SKU_99", "https://shop.example/p/ao", "seller@example.com",
            "+84901234567", "125.000₫", "#khuyenmai", "@customer"
        )
        tokens.forEach { token ->
            val suggestions = engine.suggest(CandidateQuery(currentToken = token))
            assertEquals(CandidateKind.PROTECTED_TOKEN, suggestions.single().kind)
            assertEquals(token, suggestions.single().text)
        }
    }

    @Test
    fun sensitiveQuery_returnsNoCandidates() {
        val query = CandidateQuery(currentToken = "shipipng", isSensitive = true)
        assertTrue(engine.suggest(query).isEmpty())
    }

    @Test
    fun previousToken_producesDeterministicNextWord() {
        val suggestions = engine.suggest(CandidateQuery(currentToken = "", previousToken = "cảm"))
        assertEquals("ơn", suggestions.single().text)
        assertEquals(CandidateKind.NEXT_WORD, suggestions.single().kind)
    }

    @Test
    fun unmarkedLetters_findMarkedWords_butTypedMarksAreRespected() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        assertTrue("giá" in lexicon.texts("gia"))
        assertTrue("được" in lexicon.texts("duoc"))
        assertTrue("đơn" in lexicon.texts("đơ"))
        assertTrue(lexicon.texts("giá").none { it.startsWith("giao") || it.startsWith("giảm") })
        assertTrue(lexicon.texts("đ").all { it.startsWith("đ") })
    }

    @Test
    fun thePreviousWord_decidesBetweenWordsWithTheSameLetters() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        assertEquals("giá", lexicon.texts("gia", previous = "giảm").first())
        assertEquals("khoản", lexicon.texts("khoa", previous = "chuyển").first())
        assertEquals("nhiêu", lexicon.texts("nh", previous = "bao").first())
        assertEquals("hàng", lexicon.texts("ha", previous = "Đơn").first())
    }

    @Test
    fun suggestions_followTheCapitalsOfTheTypedWord() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        assertTrue("Không" in lexicon.texts("K"))
        assertTrue("Giá" in lexicon.texts("Gia"))
        assertTrue("GIÁ" in lexicon.texts("GIA"))
    }

    @Test
    fun aFinishedVietnameseWord_staysTheFirstChoice() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        listOf("bạn", "giá", "được", "hàng", "chuyển").forEach { word ->
            assertEquals(word, lexicon.texts(word).first())
        }
    }

    @Test
    fun theTypedText_isAlwaysOnOffer() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        listOf("nghiem", "Zxq", "ngoằn", "lan").forEach { word ->
            assertTrue(word, word in lexicon.texts(word))
        }
    }

    @Test
    fun aMisspeltEnglishWord_isAnsweredWithTheRightOneFirst() {
        val expected = mapOf(
            "reccommend" to "recommend", "neccesary" to "necessary", "enviroment" to "environment",
            "Definately" to "Definitely", "RECIEVE" to "RECEIVE", "iphon" to "iPhone", "tiktk" to "TikTok"
        )
        expected.forEach { (typed, meant) ->
            assertEquals(meant, engineWithEnglish.texts(typed).first())
            assertEquals(typed.length, engineWithEnglish.suggest(CandidateQuery(typed)).first().replaceBeforeUtf16)
        }
    }

    @Test
    fun anEnglishWord_isFoundBeforeItIsFinished() {
        assertEquals("recommend", engineWithEnglish.texts("reccom").first())
        assertTrue("schedule" in engineWithEnglish.texts("sche"))
        assertTrue("shop" in engineWithEnglish.texts("sh"))
    }

    @Test
    fun lettersThatMayBeVietnamese_keepOnePlaceForEnglish() {
        // Telex shows "mót", "hót" and "lít" for these keys.
        assertEquals("most", engineWithEnglish.texts("mót", raw = "most").first())
        assertTrue("mót" in engineWithEnglish.texts("mót", raw = "most"))
        assertEquals(listOf("cả", "car"), engineWithEnglish.texts("cả", raw = "car").let { listOf(it.first(), it.last()) })
        assertEquals("month", engineWithEnglish.texts("mont").first())
        assertEquals("money", engineWithEnglish.texts("mon").last())
        assertTrue("their" in engineWithEnglish.texts("thiẻ", raw = "thier"))
    }

    @Test
    fun vietnameseWords_areNotDisturbedByUnlikelyEnglish() {
        listOf("bạn" to "banj", "giá" to "gias", "nhé" to "nhes", "được" to "dduowcj", "gửi" to "guiwr").forEach { (word, keys) ->
            val texts = engineWithEnglish.texts(word, raw = keys)
            assertEquals(word, texts.first())
            assertTrue("$texts", texts.none { text -> text.length > 2 && text.all { it in 'a'..'z' } })
        }
    }

    @Test
    fun withVietnameseOff_everyPlaceIsForEnglish() {
        val query = CandidateQuery(currentToken = "mont", isEnglish = true)
        assertTrue(engineWithEnglish.suggest(query).map { it.text }.containsAll(listOf("month", "months")))
    }

    @Test
    fun aSlipInAVietnameseWord_isStillSuggested() {
        assertTrue("hàng" in engineWithEnglish.texts("hnag"))
    }

    @Test
    fun suggestionsWorkBeforeTheEnglishWordsAreLoaded() {
        val engine = LocalCandidateEngine(englishWords = { null })
        assertEquals(listOf("reccommend"), engine.texts("reccommend"))
        assertTrue("không" in engine.texts("k"))
    }

    @Test
    fun aWordWithoutKnownFollowers_getsTheCommonOnes() {
        val lexicon = LocalCandidateEngine(commonNextWords = SellerLexicon.commonNextWords)
        assertEquals(listOf("hàng", "này", "ạ"), lexicon.nextTexts("đơn"))
        assertEquals(SellerLexicon.commonNextWords, lexicon.nextTexts("Lan"))
        assertTrue(lexicon.suggest(CandidateQuery(currentToken = "", previousToken = null)).isEmpty())
    }

    @Test
    fun aQuery_isFastEnoughForEveryKeyPress() {
        val lexicon = LocalCandidateEngine(englishWords = { TestEnglishWords.words })
        val prefixes = listOf("k", "gi", "hàn", "chuy", "ngh", "deliv", "zzzz")
        repeat(300) { prefixes.forEach { lexicon.texts(it, previous = "đơn") } }
        val start = System.nanoTime()
        repeat(100) { prefixes.forEach { lexicon.texts(it, previous = "đơn") } }
        val microsPerQuery = (System.nanoTime() - start) / 1_000.0 / (100 * prefixes.size)
        println("CANDIDATE_QUERY words=${SellerLexicon.words.size} pairs=${SellerLexicon.nextWords.values.sumOf { it.size }} microsPerQuery=$microsPerQuery")
        assertTrue("$microsPerQuery µs", microsPerQuery < 2_000)
    }

    private val engineWithEnglish = LocalCandidateEngine(englishWords = { TestEnglishWords.words })

    private fun LocalCandidateEngine.texts(token: String, previous: String? = null, raw: String? = null) =
        suggest(CandidateQuery(currentToken = token, previousToken = previous, rawTelexToken = raw)).map { it.text }

    private fun LocalCandidateEngine.nextTexts(previous: String) = texts("", previous)
}
