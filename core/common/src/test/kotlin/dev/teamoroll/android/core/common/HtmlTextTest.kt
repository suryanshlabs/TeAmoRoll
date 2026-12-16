package dev.teamoroll.android.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class HtmlTextTest {

    @Test
    fun paragraphsAndBreaksBecomeReadableText() {
        val html = "<p>Hello<br><br>World &amp; &quot;friends&quot;</p>"
        assertEquals("Hello\n\nWorld & \"friends\"", HtmlText.toPlainText(html))
    }

    @Test
    fun numericEntitiesAreDecoded() {
        assertEquals("It's fine", HtmlText.toPlainText("It&#039;s fine"))
        assertEquals("A B", HtmlText.toPlainText("A&nbsp;B"))
        assertEquals("😀", HtmlText.toPlainText("&#x1F600;"))
    }

    @Test
    fun tagsAreRemoved() {
        assertEquals("One\n• Two", HtmlText.toPlainText("<div><b>One</b><ul><li>Two</li></ul></div>").trim())
    }

    @Test
    fun blankInputGivesEmptyString() {
        assertEquals("", HtmlText.toPlainText(null))
        assertEquals("", HtmlText.toPlainText("   "))
    }

    @Test
    fun networkErrorsGetFriendlyMessage() {
        val message = IOException("connection reset").toUserMessage()
        assertTrue(message.contains("internet", ignoreCase = true))
    }
}
