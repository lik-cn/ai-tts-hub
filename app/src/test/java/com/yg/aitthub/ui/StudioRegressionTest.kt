package com.yg.aitthub.ui

import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.dialogue.ArrangementParser
import com.yg.aitthub.tts.dialogue.AudioJoiner
import com.yg.aitthub.tts.dialogue.TextChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioRegressionTest {
    @Test fun mixedHeadingsPreservePreambleAndLineEndings() {
        val source = "序言\r\n第一章 海\r\n风。\nChapter 2\n尾声。  "
        val chapters = splitStudioChapters(source, "海")
        assertEquals(listOf("序章", "第一章 海", "Chapter 2"), chapters.map { it.title })
        assertEquals(source, chapters.joinToString("") { it.text })
    }

    @Test fun noHeadingKeepsEntireSource() {
        val source = "  这是完整的一章。\n"
        assertEquals(StudioChapter("短篇", source), splitStudioChapters(source, "短篇").single())
    }

    @Test fun sourceRemainsLocalAndSurrogatePairsStayIntact() {
        val text = "  海🌊\r\n风。  你好！\n"
        val chunks = TextChunker.splitForArrangement(text, maxChars = 4)
        assertTrue(chunks.none { it.text.last().isHighSurrogate() || it.text.first().isLowSurrogate() })
        val decisions = chunks.map { ArrangementParser.Arrangement(it.index, "旁白", null, null, "sync", "替换文本") }
        val lines = TextChunker.buildLines(chunks, decisions, "旁白")
        assertEquals(text, lines.joinToString("") { it.text })
        assertTrue(runCatching { TextChunker.buildLines(chunks, decisions.drop(1), "旁白") }.isFailure)
        assertTrue(runCatching { TextChunker.buildLines(chunks, decisions.map { it.copy(index = 0) }, "旁白") }.isFailure)
    }

    @Test fun invalidWavMustNotBeSilentlySkipped() {
        val valid = TtsAudio(AudioJoiner.wrapWav(ByteArray(240), 24000, 1, 16), "audio/wav")
        val invalid = TtsAudio(byteArrayOf(1, 2), "audio/wav")
        assertTrue(AudioJoiner.joinWithResult(listOf(valid)).isSuccess)
        assertTrue(AudioJoiner.joinWithResult(listOf(valid, invalid)).isFailure)
    }
}
