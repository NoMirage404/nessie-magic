package org.inputweave.app.ui

import android.view.View
import android.widget.TextView

internal fun TextView.bindExpansion(title: String, group: View) {
    fun update() {
        val expanded = group.visibility == View.VISIBLE
        text = "$title ${if (expanded) "▴" else "▾"}"
        contentDescription = "$title，${if (expanded) "折叠" else "展开"}"
    }
    update()
    setOnClickListener {
        group.visibility = if (group.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        update()
    }
}
