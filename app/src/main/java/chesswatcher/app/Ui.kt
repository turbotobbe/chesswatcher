package chesswatcher.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout

/** A colourful button with an icon above its text. */
fun Context.actionButton(label: String, icon: Int, color: String, action: () -> Unit) = Button(this).apply {
    val dp = resources.displayMetrics.density
    text = label
    textSize = 13f
    isAllCaps = false
    setTextColor(Color.WHITE)
    gravity = Gravity.CENTER
    setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0)
    setPadding((4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt())
    minWidth = 0
    minimumWidth = 0
    stateListAnimator = null
    val shape = GradientDrawable().apply { setColor(Color.parseColor(color)); cornerRadius = 14 * dp }
    background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape, null)
    setOnClickListener { action() }
}

/** A round button with only an icon; [description] is read by screen readers. */
fun Context.iconButton(description: String, icon: Int, color: String, action: () -> Unit) = ImageButton(this).apply {
    contentDescription = description
    setImageResource(icon)
    val shape = GradientDrawable().apply { this.shape = GradientDrawable.OVAL; setColor(Color.parseColor(color)) }
    background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape, null)
    setOnClickListener { action() }
}

/** Buttons side by side, sharing the width equally. */
fun Context.buttonRow(vararg buttons: Button) = LinearLayout(this).apply {
    val gap = (4 * resources.displayMetrics.density).toInt()
    for (b in buttons) {
        addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(gap, gap, gap, gap) })
    }
}
