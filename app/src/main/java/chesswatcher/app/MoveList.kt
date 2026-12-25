package chesswatcher.app

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Moves in two columns, White and Black. Always scrolls to the newest move. */
class MoveList(context: Context, private val onTap: (ply: Int) -> Unit) : ScrollView(context) {
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init { addView(rows) }

    fun show(moves: List<String>) {
        rows.removeAllViews()
        val dp = resources.displayMetrics.density
        fun cell(text: String, color: Int) = TextView(context).apply {
            this.text = text
            textSize = 18f
            setTextColor(color)
            setPadding((4 * dp).toInt(), (3 * dp).toInt(), 0, (3 * dp).toInt())
        }
        for (i in moves.indices step 2) {
            val row = LinearLayout(context)
            row.addView(cell("${i / 2 + 1}.", Color.LTGRAY), LinearLayout.LayoutParams((36 * dp).toInt(), -2))
            for (ply in i..i + 1) {
                val cell = cell(moves.getOrElse(ply) { "" }, Color.WHITE)
                if (ply == moves.lastIndex) cell.setBackgroundColor(Color.argb(90, 255, 214, 0))
                if (ply < moves.size) cell.setOnClickListener { _: View -> onTap(ply) }
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            rows.addView(row)
        }
        post { fullScroll(View.FOCUS_DOWN) }
    }
}
