package com.xploitwizer.deskwizer.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class TypingSyncTest {
    private var desktop = ""
    private var writes = 0
    private val sync = TypingSync({ desktop = desktop.dropLast(it) }, { desktop += it; writes++ })

    @Test fun lettersAppearOneByOne() {
        for (text in listOf("h", "he", "hel")) sync.update(text, unfinished = true)
        assertEquals("hel", desktop)
        assertEquals(3, writes)
    }

    @Test fun autocorrectionReplacesTheWord() {
        sync.update("teh", unfinished = true)
        sync.update("the ", unfinished = false)
        assertEquals("the ", desktop)
    }

    @Test fun deletingErases() {
        sync.update("hello", unfinished = true)
        sync.update("he", unfinished = true)
        assertEquals("he", desktop)
    }

    @Test fun hindiArrivesAsWholeWords() {
        for (text in listOf("न", "नम", "नमस", "नमस्ते")) sync.update(text, unfinished = true)
        assertEquals("", desktop)
        sync.update("नमस्ते", unfinished = false)
        sync.update("नमस्ते ", unfinished = false)
        assertEquals("नमस्ते ", desktop)
        assertEquals(2, writes)
    }

    @Test fun startsAgainAfterForgetting() {
        sync.update("one", unfinished = false)
        sync.forget()
        sync.update("two", unfinished = false)
        assertEquals("onetwo", desktop)
    }
}
