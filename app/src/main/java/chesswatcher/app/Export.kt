package chesswatcher.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

private const val SAVE_REQUEST = 42
private val RESULTS = listOf("*", "1-0", "0-1", "1/2-1/2")

/** Asks for names and result, then sends the game to Lichess, saves it or shares it. */
class Export(private val activity: Activity) {
    private var pending = ""

    fun show(likelyResult: String, pgn: (white: String, black: String, result: String) -> String) {
        val prefs = activity.getSharedPreferences("export", 0)
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        fun field(label: String, key: String) = EditText(activity).apply {
            hint = label
            isSingleLine = true
            setText(prefs.getString(key, ""))
        }
        val white = field("White player", "white")
        val black = field("Black player", "black")
        val result = Spinner(activity)
        result.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, RESULTS)
        result.setSelection(RESULTS.indexOf(likelyResult).coerceAtLeast(0))
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, 0, pad, 0)
            addView(white); addView(black); addView(result)
        }
        fun text(): String {
            prefs.edit().putString("white", white.text.toString()).putString("black", black.text.toString()).apply()
            return pgn(white.text.toString(), black.text.toString(), result.selectedItem as String)
        }
        AlertDialog.Builder(activity).setTitle("Save or send").setView(form)
            .setPositiveButton("Lichess") { _, _ -> sendToLichess(text()) }
            .setNegativeButton("Save file") { _, _ -> save(text()) }
            .setNeutralButton("Share") { _, _ -> share(text()) }
            .show()
    }

    private fun save(pgn: String) {
        pending = pgn
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/x-chess-pgn").putExtra(Intent.EXTRA_TITLE, "game.pgn")
        activity.startActivityForResult(intent, SAVE_REQUEST)
    }

    /** Call from the activity's onActivityResult. */
    fun onResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (requestCode != SAVE_REQUEST || resultCode != Activity.RESULT_OK) return
        try {
            activity.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(pending.toByteArray()) }
            toast("Saved")
        } catch (e: Exception) {
            toast("Could not save: ${e.message}")
        }
    }

    private fun share(pgn: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pgn)
        activity.startActivity(Intent.createChooser(intent, "Share PGN"))
    }

    private fun sendToLichess(pgn: String) {
        toast("Sending to Lichess…")
        thread {
            try {
                val connection = URL("https://lichess.org/api/import").openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { it.write(("pgn=" + URLEncoder.encode(pgn, "UTF-8")).toByteArray()) }
                if (connection.responseCode != 200) error("Lichess answered ${connection.responseCode}")
                val url = JSONObject(connection.inputStream.bufferedReader().readText()).getString("url")
                activity.runOnUiThread { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            } catch (e: Exception) {
                activity.runOnUiThread { toast("Could not send: ${e.message}. Use Save file instead.") }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
