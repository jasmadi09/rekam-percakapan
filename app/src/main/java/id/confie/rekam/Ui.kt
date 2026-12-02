package id.confie.rekam

import android.app.Activity
import android.graphics.Typeface
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Tiny helpers for code-built screens; no XML layouts, no AndroidX.

fun Activity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Activity.page(build: LinearLayout.() -> Unit): LinearLayout {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(32))
        build()
    }
    setContentView(ScrollView(this).apply { addView(box) })
    return box
}

fun LinearLayout.text(s: String, size: Float = 15f, bold: Boolean = false, top: Int = 6): TextView =
    TextView(context).apply {
        text = s
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, (top * resources.displayMetrics.density).toInt(), 0, 0)
    }.also { addView(it) }

fun LinearLayout.button(s: String, onClick: (View) -> Unit): Button =
    Button(context).apply { text = s; isAllCaps = false; setOnClickListener(onClick) }.also { addView(it) }

fun LinearLayout.edit(hint: String = "", value: String = "", multiline: Boolean = false): EditText =
    EditText(context).apply {
        this.hint = hint
        setText(value)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            (if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
        if (multiline) minLines = 3
    }.also { addView(it) }
