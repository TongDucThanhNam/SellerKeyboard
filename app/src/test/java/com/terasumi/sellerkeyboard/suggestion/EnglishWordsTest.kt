package com.terasumi.sellerkeyboard.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishWordsTest {
    private val words = TestEnglishWords.words

    @Test
    fun theFile_isInTheOrderTheSearchNeeds() {
        val keys = TestEnglishWords.file.readLines().map { line ->
            line.substringBefore(' ').lowercase().filter { it in 'a'..'z' }
        }
        assertEquals(keys.size, words.size)
        assertTrue(keys.size > 40_000)
        keys.zipWithNext().forEach { (first, second) -> assertTrue("$first $second", first <= second) }
        assertTrue(keys.all { it.length in 2..24 })
    }

    @Test
    fun everyWord_isKnownByItsLetters() {
        TestEnglishWords.file.readLines().forEach { line ->
            val (word, frequency) = line.split(' ')
            val letters = word.filter(Char::isLetter)
            assertTrue(word, words.frequencyOf(letters) >= frequency.toInt())
            assertTrue(word, words.bestFrequencyStartingWith(letters.dropLast(1)) >= frequency.toInt())
        }
        listOf("reccommend", "zzz", "", "giá", "2gether").forEach { assertEquals(0, words.frequencyOf(it)) }
        assertEquals(0, words.bestFrequencyStartingWith("reccom"))
    }

    @Test
    fun commonMisspellings_leadToTheRightWord() {
        val pairs = MISSPELLINGS.trim().split(Regex("\\s*,\\s*")).map { it.split(' ') }
        val found = pairs.map { (typed, meant) -> words.search(typed, 3).indexOfFirst { it.text == meant } }
        val first = found.count { it == 0 }
        val shown = found.count { it >= 0 }
        println("ENGLISH_MISSPELLINGS n=${pairs.size} first=$first shown=$shown")
        assertTrue("$first of ${pairs.size}", first >= pairs.size * 0.9)
        assertTrue("$shown of ${pairs.size}", shown >= pairs.size * 0.97)
    }

    @Test
    fun aMistake_isForgivenBeforeTheWordIsFinished() {
        listOf("reccom" to "recommend", "enviro" to "environment", "neccess" to "necessary", "beautif" to "beautiful")
            .forEach { (typed, meant) -> assertEquals(meant, words.search(typed, 3).first().text) }
    }

    @Test
    fun swappedFirstLetters_areUnderstood() {
        listOf("ebcause" to "because", "rpoduct" to "product").forEach { (typed, meant) ->
            assertTrue(typed, meant in words.search(typed, 3).map { it.text })
        }
    }

    @Test
    fun shortOrStrangeInput_isNotGuessedAt() {
        assertTrue(words.search("zq", 3).isEmpty())
        assertTrue(words.search("nhg", 3).isEmpty())
        assertTrue(words.search("", 3).isEmpty())
        assertTrue(words.search("đơn", 3).isEmpty())
        assertTrue(words.search("a".repeat(60), 3).isEmpty())
        assertTrue(words.search("recommend", 0).isEmpty())
        assertTrue(words.search("reccommend", 3, allowsMistakes = false).isEmpty())
    }

    @Test
    fun aSearch_isFastEnoughForEveryKeyPress() {
        val inputs = listOf("rec", "reccom", "neccessary", "enviromental", "sche", "definately")
        repeat(300) { inputs.forEach { words.search(it, 3) } }
        val start = System.nanoTime()
        repeat(100) { inputs.forEach { words.search(it, 3) } }
        val micros = (System.nanoTime() - start) / 1_000.0 / (100 * inputs.size)
        println("ENGLISH_SEARCH words=${words.size} microsPerSearch=$micros")
        assertTrue("$micros µs", micros < 3_000)
    }

    private companion object {
        /** Typed and meant; the usual slips of learners, sellers and thumbs. */
        const val MISSPELLINGS = """
            reccommend recommend, recomend recommend, neccesary necessary, necesary necessary,
            recieve receive, definately definitely, seperate separate, enviroment environment,
            acommodate accommodate, adress address, beautifull beautiful, restaurent restaurant,
            tomorow tomorrow, succesful successful, proffesional professional, busness business,
            goverment government, knowlege knowledge, convinient convenient, garantee guarantee,
            expensiv expensive, comfotable comfortable, intresting interesting, diffrent different,
            becasue because, maintainance maintenance, shedule schedule, catagory category,
            reciept receipt, quanlity quality, qualty quality, avaiable available, delivary delivery,
            discout discount, promtion promotion, costumer customer, refun refund, warrenty warranty,
            experince experience, suport support, sugest suggest, collegue colleague,
            managment management, marketting marketing, advertisment advertisement,
            infomation information, imformation information, appoinment appointment, confrim confirm,
            comfirm confirm, oppotunity opportunity, feedbak feedback, meetting meeting,
            presentaion presentation, schedul schedule, freind friend, beleive believe, thier their,
            wich which, realy really, truely truly, sincerly sincerely, languge language,
            grammer grammar, resturant restaurant, choclate chocolate, vegatable vegetable,
            pacakge package, packge package, shiping shipping, acount account, pasword password,
            instal install, dowload download, upadte update, notifcation notification,
            conection connection, resolusion resolution, desgin design, fasion fashion,
            accesories accessories, jewlery jewelry, perfum perfume, skincar skincare
        """
    }
}
