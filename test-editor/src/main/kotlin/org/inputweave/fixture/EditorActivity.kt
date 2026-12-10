package org.inputweave.fixture

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.*

/** Separate, unshipped app for real cross-process accessibility testing. */
class EditorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 64, 20, 20) }
        root.addView(TextView(this).apply { text = "InputWeave integration fixture · not part of the core APK" })
        val editor = EditText(this).apply { id = R.id.editor; hint = "普通文本 / Normal editor"; minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; isSaveEnabled = false }
        root.addView(editor)
        root.addView(EditText(this).apply { id = R.id.other; hint = "第二输入框 / Second editor"; isSaveEnabled = false })
        root.addView(EditText(this).apply { id = R.id.password; hint = "密码 / Password"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; isSaveEnabled = false })
        root.addView(Button(this).apply { text = "组词测试 / Compose"; isFocusable = false; setOnClickListener { editor.requestFocus(); editor.onCreateInputConnection(EditorInfo())?.setComposingText("wan", 1) } })
        root.addView(Button(this).apply { text = "确认测试 / Commit"; isFocusable = false; setOnClickListener { editor.onCreateInputConnection(EditorInfo())?.commitText("晚安", 1) } })
        setContentView(root)
    }
}
