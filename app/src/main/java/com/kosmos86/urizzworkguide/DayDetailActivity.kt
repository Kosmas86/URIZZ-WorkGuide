package com.kosmos86.urizzworkguide

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

class DayDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_DATE = "date"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_day_detail)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)


        setTitle("День")

        val date = intent.getStringExtra(EXTRA_DATE) ?: ""
        val db = DbHelper(this)
        val loc = Locale.forLanguageTag("ru")

        val day = db.getDay(date)
        findViewById<TextView>(R.id.text_detail_date).text = date

        if (day != null) {
            val rate = currentRate()
            val shift = shiftHours()
            val normHours = minOf(day.totalHours, shift)
            val normPay = normHours * rate

            val totals = StringBuilder()
            totals.append(String.format(loc, "Часы: %.2f", day.totalHours))
            totals.append(String.format(loc, "\nНорма: %.2f ч из %s — %,.0f ₽", normHours, formatHours(shift), normPay))
            if (day.overtimeHours > 0) {
                totals.append(String.format(loc, "\nПереработка: %.2f ч — +%,.0f ₽", day.overtimeHours, day.overtimeHours * rate))
            }
            totals.append(String.format(loc, "\nИтого: %,.0f ₽", day.earnings))
            findViewById<TextView>(R.id.text_detail_totals).text = totals.toString()

            val note = if (day.note.isBlank()) "Примечаний нет" else day.note
            findViewById<TextView>(R.id.text_detail_note).text = note
        }

        val lines = if (day != null) db.getDayWorks(day.id) else emptyList()
        val recycler = findViewById<RecyclerView>(R.id.recycler_detail)
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = LinesAdapter(lines)

        findViewById<Button>(R.id.button_edit_day).setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("edit_date", date)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
            finish()
        }

        findViewById<Button>(R.id.button_delete_day).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Удалить день")
                .setMessage("Удалить все записи за $date?")
                .setPositiveButton("Удалить") { _, _ ->
                    db.deleteDay(date)
                    Toast.makeText(this, "День удалён", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }

        findViewById<Button>(R.id.button_copy_report).setOnClickListener {
            if (lines.isEmpty()) {
                Toast.makeText(this, "В дне нет работ", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val sb = StringBuilder()
            sb.append(date).append("\n")
            lines.forEach { line ->
                sb.append("• ")
                    .append(line.work.code)
                    .append(" ")
                    .append(line.work.name)
                    .append(" — ")
                    .append(formatQty(line.qty))
                    .append("\n")
            }

            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(
                android.content.ClipData.newPlainText("Отчёт", sb.toString())
            )
            if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.S_V2) {
                Toast.makeText(this, "Отчёт скопирован", Toast.LENGTH_SHORT).show()
            }
        }

    }

    private fun formatQty(value: Double): String {
        val loc = java.util.Locale.forLanguageTag("ru")
        return if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(loc, "%.1f", value)
    }


    private fun currentRate(): Double {
        val prefs = getSharedPreferences(SettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        val salary = prefs.getString(SettingsFragment.KEY_SALARY, "28060")?.replace(',', '.')?.toDoubleOrNull() ?: 28060.0
        val monthHours = prefs.getString(SettingsFragment.KEY_MONTH_HOURS, "164.33")?.replace(',', '.')?.toDoubleOrNull() ?: 164.33
        val multiplier = prefs.getString(SettingsFragment.KEY_MULTIPLIER, "1.35")?.replace(',', '.')?.toDoubleOrNull() ?: 1.35
        return if (monthHours > 0) salary / monthHours * multiplier else 0.0
    }

    private fun shiftHours(): Double {
        val prefs = getSharedPreferences(SettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(SettingsFragment.KEY_SHIFT_HOURS, "8")
            ?.replace(',', '.')?.toDoubleOrNull() ?: 8.0
    }

    private fun formatHours(value: Double): String {
        val loc = Locale.forLanguageTag("ru")
        return if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(loc, "%.2f", value)
    }

    class LinesAdapter(private val items: List<DayWorkLine>) :
        RecyclerView.Adapter<LinesAdapter.LineHolder>() {

        class LineHolder(view: View) : RecyclerView.ViewHolder(view) {
            val code: TextView = view.findViewById(R.id.text_line_code)
            val name: TextView = view.findViewById(R.id.text_line_name)
            val result: TextView = view.findViewById(R.id.text_line_result)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LineHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_day_work, parent, false)
            return LineHolder(view)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: LineHolder, position: Int) {
            val item = items[position]
            val loc = Locale.forLanguageTag("ru")
            holder.code.text = item.work.code
            holder.name.text = item.work.name
            holder.result.text = String.format(
                loc, "×%s = %.2f ч",
                if (item.qty % 1.0 == 0.0) item.qty.toInt().toString()
                else String.format(loc, "%.1f", item.qty),
                item.work.hours * item.qty
            )
        }
    }
}
