package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulePropValidationTest {

    @Test
    fun parsesValidStandardAndUnicodeMetadataWithBomAndComments() {
        val raw = "\uFEFF# comment\r\n\r\n  id = simple_perf  \r\nname = 极致性能 Simple\r\nversion = 10.3.8\r\nversionCode = 1038\r\naxeronPlugin = 13100\r\nminSdk = 34\r\n"
        val res = ModuleProp.parseDetailed(raw)
        assertTrue(res is ModulePropParseResult.Valid)
        val prop = (res as ModulePropParseResult.Valid).prop
        assertEquals("simple_perf", prop.id)
        assertEquals("极致性能 Simple", prop.name)
        assertEquals("10.3.8", prop.version)
        assertEquals(1038L, prop.versionCode)
        assertEquals(13100L, prop.axeronPlugin)
        assertEquals(34, prop.minSdk)
        assertTrue(prop.isAxManagerPlugin)
    }

    @Test
    fun handlesDuplicateKeysDeterministicallyLastWriteWins() {
        val raw = """
            id=first_id
            id=second_id
            name=First Name
            name=Second Name
        """.trimIndent()
        val prop = ModuleProp.parse(raw)
        assertNotNull(prop)
        assertEquals("second_id", prop!!.id)
        assertEquals("Second Name", prop.name)
    }

    @Test
    fun rejectsMissingIdMissingNamePathTraversalAndMalformedAction() {
        assertTrue(ModuleProp.parseDetailed("name=OnlyName") is ModulePropParseResult.Invalid)
        assertTrue(ModuleProp.parseDetailed("id=only_id") is ModulePropParseResult.Invalid)
        assertTrue(ModuleProp.parseDetailed("id=../escape\nname=Bad") is ModulePropParseResult.Invalid)
        assertTrue(ModuleProp.parseDetailed("id=foo/bar\nname=Bad") is ModulePropParseResult.Invalid)
        assertTrue(ModuleProp.parseDetailed("id=valid_id\nname=Bad\naction=../evil.sh") is ModulePropParseResult.Invalid)
        assertNull(ModuleProp.parse("id=123bad\nname=Bad"))
    }

    @Test
    fun handlesVeryLongFieldsEmptyValuesAndMalformedLinesSafely() {
        val longDesc = "a".repeat(5000)
        val longId = "a".repeat(80)
        assertTrue(ModuleProp.parseDetailed("id=$longId\nname=TooLong") is ModulePropParseResult.Invalid)

        val prop = ModuleProp.parse("no_equals_here\n=empty_key\nid=ok_mod\nname=Ok\ndescription=$longDesc\nauthor=   ")
        assertNotNull(prop)
        assertEquals(ModuleProp.MAX_FIELD_LENGTH, prop!!.description!!.length)
        assertNull(prop.author)
    }
}
