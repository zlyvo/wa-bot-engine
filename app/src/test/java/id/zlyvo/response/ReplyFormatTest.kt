package id.zlyvo.response

import org.junit.Assert.*
import org.junit.Test

class ReplyFormatTest {
    @Test fun defaultFooterAndPlainLocalReply() {
        assertEquals("*hai*\n\n> Response by WA Bot Engine",formatReply("**hai**",Watermark(),false))
        assertEquals("*hai*",formatReply("*hai*",Watermark(false),false))
        assertEquals("*hai*\n\n> Team", formatReply("**hai**\n\n> Team",Watermark(text="> Team"),true))
    }

    @Test fun markdown() {
        assertEquals("*Title*\n- _text_ ~old~ *bold* *_both_*\nSite (https://neoxr.eu)",
            formatReply("## Title\n- *text* ~~old~~ __bold__ ***both***\n[Site](https://neoxr.eu)", Watermark(false),true))
    }

    @Test fun preserveCodeAndUrls() {
        val raw = "`**sample**`\n```\n**code**\n```\nhttps://example.org/__ok__"
        assertEquals(raw, formatReply(raw, Watermark(false),true))
    }

    @Test fun reserveSpaceForFooter() {
        val result = formatReply("😄".repeat(5000),Watermark(),true)
        assertTrue(result.length <= 4096)
        assertTrue(result.endsWith("…\n\n> Response by WA Bot Engine"))
    }
}
