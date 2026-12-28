package com.terasumi.sellerkeyboard.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        nextWords = mapOf("cảm" to listOf("ơn"), "đơn" to listOf("hàng")),
        correctionThreshold = 0.70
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
            assertNull(engine.autoCorrection(CandidateQuery(currentToken = token)))
        }
    }

    @Test
    fun transpositionCorrection_meetsConfidenceThreshold() {
        val decision = engine.autoCorrection(CandidateQuery(currentToken = "shipipng"))
        assertEquals("shipping", decision?.replacement)
        assertTrue((decision?.confidence ?: 0.0) >= 0.70)
    }

    @Test
    fun validWordsOutsideSmallSellerLexicon_areNotAggressivelyCorrected() {
        val engineWithNextWords = LocalCandidateEngine(
            dictionary = dictionary,
            nextWords = mapOf("thank" to listOf("you")),
            correctionThreshold = 0.70
        )

        assertNull(engineWithNextWords.autoCorrection(CandidateQuery(currentToken = "thank")))
        assertNull(engineWithNextWords.autoCorrection(CandidateQuery(currentToken = "shopping")))
    }

    @Test
    fun sensitiveQuery_returnsNoCandidatesOrCorrection() {
        val query = CandidateQuery(currentToken = "shipipng", isSensitive = true)
        assertTrue(engine.suggest(query).isEmpty())
        assertNull(engine.autoCorrection(query))
    }

    @Test
    fun previousToken_producesDeterministicNextWord() {
        val suggestions = engine.suggest(CandidateQuery(currentToken = "", previousToken = "cảm"))
        assertEquals("ơn", suggestions.single().text)
        assertEquals(CandidateKind.NEXT_WORD, suggestions.single().kind)
    }

    @Test
    fun unmarkedLetters_findMarkedWords_butTypedMarksAreRespected() {
        val lexicon = LocalCandidateEngine()
        assertTrue("giá" in lexicon.texts("gia"))
        assertTrue("được" in lexicon.texts("duoc"))
        assertTrue("đơn" in lexicon.texts("đơ"))
        assertTrue(lexicon.texts("giá").none { it.startsWith("giao") || it.startsWith("giảm") })
        assertTrue(lexicon.texts("đ").all { it.startsWith("đ") })
    }

    @Test
    fun thePreviousWord_decidesBetweenWordsWithTheSameLetters() {
        val lexicon = LocalCandidateEngine()
        assertEquals("giá", lexicon.texts("gia", previous = "giảm").first())
        assertEquals("khoản", lexicon.texts("khoa", previous = "chuyển").first())
        assertEquals("nhiêu", lexicon.texts("nh", previous = "bao").first())
        assertEquals("hàng", lexicon.texts("ha", previous = "Đơn").first())
    }

    @Test
    fun suggestions_followTheCapitalsOfTheTypedWord() {
        val lexicon = LocalCandidateEngine()
        assertTrue("Không" in lexicon.texts("K"))
        assertTrue("Giá" in lexicon.texts("Gia"))
        assertTrue("GIÁ" in lexicon.texts("GIA"))
    }

    @Test
    fun aFinishedVietnameseWord_staysTheFirstChoice() {
        val lexicon = LocalCandidateEngine()
        listOf("bạn", "giá", "được", "hàng", "chuyển").forEach { word ->
            assertEquals(word, lexicon.texts(word).first())
        }
    }

    @Test
    fun theTypedText_isAlwaysOnOffer() {
        val lexicon = LocalCandidateEngine()
        listOf("nghiem", "Zxq", "ngoằn", "lan").forEach { word ->
            assertTrue(word, word in lexicon.texts(word))
        }
    }

    @Test
    fun anEnglishWordThatTelexChanged_isOfferedAsTyped() {
        val suggestions = LocalCandidateEngine()
            .suggest(CandidateQuery(currentToken = "oder", rawTelexToken = "order"))
        assertEquals("order", suggestions.first().text)
        assertEquals(4, suggestions.first().replaceBeforeUtf16)
    }

    @Test
    fun aSlipOfTheFinger_isSuggestedButNeverAppliedToVietnamese() {
        val lexicon = LocalCandidateEngine()
        assertTrue("hàng" in lexicon.texts("hnag"))
        val vietnamese = listOf(
            "hnag", "khong", "duoc", "nghieng", "thuong", "nguyen", "form", "text", "nghiêgn", "toán", "Trang"
        )
        vietnamese.forEach { word ->
            assertNull(word, lexicon.autoCorrection(CandidateQuery(currentToken = word)))
        }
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
        val lexicon = LocalCandidateEngine()
        val prefixes = listOf("k", "gi", "hàn", "chuy", "ngh", "deliv", "zzzz")
        repeat(300) { prefixes.forEach { lexicon.texts(it, previous = "đơn") } }
        val start = System.nanoTime()
        repeat(100) { prefixes.forEach { lexicon.texts(it, previous = "đơn") } }
        val microsPerQuery = (System.nanoTime() - start) / 1_000.0 / (100 * prefixes.size)
        println("CANDIDATE_QUERY words=${SellerLexicon.words.size} pairs=${SellerLexicon.nextWords.values.sumOf { it.size }} microsPerQuery=$microsPerQuery")
        assertTrue("$microsPerQuery µs", microsPerQuery < 2_000)
    }

    private fun LocalCandidateEngine.texts(token: String, previous: String? = null) =
        suggest(CandidateQuery(currentToken = token, previousToken = previous)).map { it.text }

    private fun LocalCandidateEngine.nextTexts(previous: String) = texts("", previous)
}
