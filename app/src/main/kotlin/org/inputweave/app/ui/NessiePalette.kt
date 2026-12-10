package org.inputweave.app.ui

import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnAttach
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import org.inputweave.app.R

internal class NessiePalette(context: Context) {
    val seed = readSeed(context)
    private val light = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    private val roles = MaterialColors.getColorRoles(seed, light)
    val primary = roles.accent
    val onPrimary = roles.onAccent
    val container = roles.accentContainer
    val onContainer = roles.onAccentContainer
    private val base = if (light) Color.WHITE else 0xff111412.toInt()
    val ink = if (light) 0xff182019.toInt() else 0xffe3eae3.toInt()
    val background = ColorUtils.blendARGB(base, seed, if (light) 0.05f else 0.04f)
    val surface = ColorUtils.blendARGB(base, seed, if (light) 0.12f else 0.14f)
    val surfaceHigh = ColorUtils.blendARGB(base, seed, 0.22f)
    val outline = ColorUtils.blendARGB(surface, ink, 0.32f)

    fun styleButton(button: MaterialButton) {
        button.backgroundTintList = enabledColors(container, surfaceHigh)
        button.setTextColor(enabledColors(onContainer, ColorUtils.blendARGB(surface, ink, 0.52f)))
    }

    fun styleSwitch(view: MaterialSwitch) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        view.trackTintList = ColorStateList(states, intArrayOf(primary, surfaceHigh))
        view.thumbTintList = ColorStateList(states, intArrayOf(onPrimary, outline))
    }

    fun dialog(context: Context): MaterialAlertDialogBuilder = object : MaterialAlertDialogBuilder(context) {
        override fun create(): AlertDialog {
            background?.let { setBackground(it.mutate().apply { setTint(surface) }) }
            val dialog = super.create()
            dialog.window?.decorView?.doOnAttach {
                for (which in listOf(DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL, DialogInterface.BUTTON_POSITIVE)) {
                    dialog.getButton(which)?.setTextColor(enabledColors(primary, outline))
                }
            }
            return dialog
        }
    }

    private fun enabledColors(enabled: Int, disabled: Int) = ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(disabled, enabled)
    )

    companion object {
        private const val PREFS = "appearance"
        private const val KEY = "theme_seed"
        fun readSeed(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY, context.getColor(R.color.nessie_seed))
        fun saveSeed(context: Context, color: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, color or Color.BLACK).apply()
        }
    }
}
