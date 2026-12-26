package org.lain.engine.client.render.ui.modern

import icyllis.modernui.text.Spannable
import icyllis.modernui.text.SpannableStringBuilder
import icyllis.modernui.text.Typeface
import icyllis.modernui.text.style.ClickableSpan
import icyllis.modernui.text.style.ForegroundColorSpan
import icyllis.modernui.text.style.StrikethroughSpan
import icyllis.modernui.text.style.StyleSpan
import icyllis.modernui.text.style.UnderlineSpan
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextSpan

fun SpannedText.modernUi(): SpannableStringBuilder {
    val builder = SpannableStringBuilder(this)
    spans.forEach { span ->
        val mSpan = when(span) {
            is TextSpan.Bold -> StyleSpan(Typeface.BOLD)
            is TextSpan.Italic -> StyleSpan(Typeface.ITALIC)
            is TextSpan.Underlined -> UnderlineSpan()
            is TextSpan.Colored -> ForegroundColorSpan(span.value.integer)
            is TextSpan.Strikethrough -> StrikethroughSpan()
            else -> return@forEach
        }
        builder.setSpan(mSpan, getSpanStart(span), getSpanEnd(span), Spannable.SPAN_INCLUSIVE_INCLUSIVE)
    }
    return builder
}