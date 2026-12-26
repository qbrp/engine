package org.lain.engine.client.render.ui.chat

import icyllis.modernui.core.Context
import icyllis.modernui.graphics.drawable.ShapeDrawable
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup
import icyllis.modernui.widget.BaseAdapter
import icyllis.modernui.widget.LinearLayout
import icyllis.modernui.widget.ListView
import icyllis.modernui.widget.TextView
import org.lain.engine.client.chat.ChatField
import org.lain.engine.client.chat.ChatMessage
import org.lain.engine.client.render.ui.modern.bind
import org.lain.engine.client.render.ui.modern.modernUi
import org.lain.engine.client.render.ui.modern.setColor
import org.lain.engine.util.Color

class ChatFieldView(context: Context, private val field: ChatField) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        addView(
            ListView(context).apply {
                adapter = ChatMessageListAdapter(field)
                    .apply {
                        bind(field.messages) { notifyDataSetChanged() }
                    }
            }
        )
    }
}

class ChatMessageListAdapter(private val chatField: ChatField) : BaseAdapter() {
    override fun getCount(): Int = chatField.messages.size

    override fun getItem(position: Int): ChatMessage = chatField.messages.valueAt(position)

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(
        position: Int,
        convertView: View?,
        parent: ViewGroup
    ): View {
        val message = chatField.messages.valueAt(position)
        return ChatMessageView(parent.context, chatField, position, message)
    }
}

class ChatMessageView(
    context: Context,
    private val chatField: ChatField,
    private val index: Int,
    private val message: ChatMessage
) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        background = ShapeDrawable().apply {
            setColor(if (index % 2 == 0) ChatColors.MESSAGE_BG_1 else ChatColors.MESSAGE_BG_2)
        }
        addView(
            TextView(context).apply {
                text = message.text.modernUi()
                bind(message.textState) { text = it.modernUi() }
            }
        )
    }
}

object ChatColors {
    val MESSAGE_BG_1 = Color.BLACK
    val MESSAGE_BG_2 = Color.BLACK.brighter()
}
