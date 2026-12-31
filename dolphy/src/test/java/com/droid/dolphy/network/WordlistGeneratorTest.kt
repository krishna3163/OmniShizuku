package com.droid.dolphy.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordlistGeneratorTest {

    @Test
    fun `numeric recipe stops at its limit and keeps every candidate distinct`() {
        val recipe = WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d", limit = 1_000)
        val candidates = WordlistGenerator.generate(recipe).toList()

        assertEquals(1_000, candidates.size)
        assertEquals(1_000, candidates.toSet().size)
        assertTrue(candidates.all { candidate -> candidate.length == 8 && candidate.all { it.isDigit() } })
    }

    @Test
    fun `word plus year starts with the first word and the first year`() {
        val recipe = WordlistGenerator.Recipe("years", "?w?Y", limit = 4)
        assertEquals(
            listOf("password1990", "password1991", "password1992", "password1993"),
            WordlistGenerator.generate(recipe).toList(),
        )
    }

    @Test
    fun `generation is bounded by the recipe limit`() {
        WordlistGenerator.recipes.forEach { recipe ->
            val small = recipe.copy(limit = 50)
            assertEquals(50, WordlistGenerator.generate(small).count())
        }
    }

    @Test
    fun `unknown recipe emits nothing`() {
        val unknown = WordlistGenerator.Recipe("does-not-exist", "?d")
        assertEquals(0, WordlistGenerator.generate(unknown).count())
    }
}
