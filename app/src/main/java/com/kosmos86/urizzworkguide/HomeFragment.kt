package com.kosmos86.urizzworkguide

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.fragment.app.Fragment
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment() {

    private lateinit var db: DbHelper

    private lateinit var textIncome: TextView
    private lateinit var textRange: TextView
    private lateinit var textLoss: TextView
    private lateinit var textResult: TextView
    private lateinit var textOvertime: TextView
    private lateinit var textDaysCount: TextView
    private lateinit var layoutCustom: LinearLayout
    private lateinit var textFrom: TextView
    private lateinit var textTo: TextView

    private val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val ru = SimpleDateFormat("dd.MM.yyyy", Locale.forLanguageTag("ru"))

    private var mode = 0 // 0 — текущий месяц, 1 — прошлый, 2 — произвольный
    private var customFrom = iso.format(Calendar.getInstance().time)
    private var customTo = customFrom

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        db = DbHelper(requireContext())

        textIncome = view.findViewById(R.id.text_income)
        textRange = view.findViewById(R.id.text_range)
        textLoss = view.findViewById(R.id.text_loss)
        textResult = view.findViewById(R.id.text_result)
        textOvertime = view.findViewById(R.id.text_overtime)
        textDaysCount = view.findViewById(R.id.text_days_count)
        layoutCustom = view.findViewById(R.id.layout_custom)
        textFrom = view.findViewById(R.id.text_from)
        textTo = view.findViewById(R.id.text_to)

        val spinner = view.findViewById<Spinner>(R.id.spinner_period)
        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Текущий месяц", "Прошлый месяц", "Произвольный период")
        )
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
                mode = pos
                if (mode == 2) {
                    val cal = Calendar.getInstance()
                    customTo = iso.format(cal.time)
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    customFrom = iso.format(cal.time)
                    updateCustomLabels()
                }
                layoutCustom.visibility = if (mode == 2) View.VISIBLE else View.GONE
                render()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        textFrom.setOnClickListener { pickDate(true) }
        textTo.setOnClickListener { pickDate(false) }
        view.findViewById<Button>(R.id.button_show_period).setOnClickListener { render() }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun pickDate(isFrom: Boolean) {
        val current = iso.parse(if (isFrom) customFrom else customTo)
        val cal = Calendar.getInstance()
        if (current != null) cal.time = current
        DatePickerDialog(requireContext(), { _, y, m, d ->
            cal.set(y, m, d)
            if (isFrom) customFrom = iso.format(cal.time) else customTo = iso.format(cal.time)
            updateCustomLabels()
            render()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun updateCustomLabels() {
        textFrom.text = ru.format(iso.parse(customFrom)!!)
        textTo.text = ru.format(iso.parse(customTo)!!)
    }

    private fun rangeFor(mode: Int): Pair<String, String> {
        val cal = Calendar.getInstance()
        return when (mode) {
            1 -> {
                cal.add(Calendar.MONTH, -1)
                val lastDay = cal.clone() as Calendar
                lastDay.set(Calendar.DAY_OF_MONTH, lastDay.getActualMaximum(Calendar.DAY_OF_MONTH))
                Pair(
                    iso.format(cal.time).substring(0, 8) + "01",
                    iso.format(lastDay.time)
                )
            }
            2 -> Pair(customFrom, customTo)
            else -> {
                val from = iso.format(cal.time).substring(0, 8) + "01"
                val to = iso.format(cal.time)
                Pair(from, to)
            }
        }
    }

    private fun settingsPrefs() =
        requireActivity().getSharedPreferences(SettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)

    private fun currentRate(): Double {
        val prefs = settingsPrefs()
        val salary = prefs.getString(SettingsFragment.KEY_SALARY, "28060")?.replace(',', '.')?.toDoubleOrNull() ?: 28060.0
        val monthHours = prefs.getString(SettingsFragment.KEY_MONTH_HOURS, "164.33")?.replace(',', '.')?.toDoubleOrNull() ?: 164.33
        val multiplier = prefs.getString(SettingsFragment.KEY_MULTIPLIER, "1.35")?.replace(',', '.')?.toDoubleOrNull() ?: 1.35
        return if (monthHours > 0) salary / monthHours * multiplier else 0.0
    }

    private fun shiftHours(): Double {
        val value = settingsPrefs()
            .getString(SettingsFragment.KEY_SHIFT_HOURS, "8")?.replace(',', '.')?.toDoubleOrNull()
        return if (value != null && value > 0) value else 8.0
    }

    private fun render() {
        val loc = Locale.forLanguageTag("ru")
        val (from, to) = rangeFor(mode)
        val days = db.getAllDays().filter { it.date >= from && it.date <= to }
        textRange.text = "${ru.format(iso.parse(from)!!)} — ${ru.format(iso.parse(to)!!)}"

        if (days.isEmpty()) {
            textIncome.text = "0 ₽"
            textLoss.text = "0 ₽"
            textLoss.setTextColor(0xFF9AA3B5.toInt())
            textResult.text = "+0 ₽"
            textResult.setTextColor(0xFF9AA3B5.toInt())
            textOvertime.text = "0 ч"
            textDaysCount.text = "0"
            return
        }

        val rate = currentRate()
        val shift = shiftHours()

        val income = days.sumOf { it.earnings }
        val overtime = days.sumOf { (it.totalHours - shift).coerceAtLeast(0.0) }
        val deficit = days.sumOf { (shift - it.totalHours).coerceAtLeast(0.0) }
        val loss = deficit * rate
        val result = income - shift * days.size * rate

        textIncome.text = String.format(loc, "%,.0f ₽", income)
        textLoss.text = String.format(loc, "%,.0f ₽", loss)
        textLoss.setTextColor(if (loss > 0) 0xFFF87171.toInt() else 0xFF9AA3B5.toInt())
        textResult.text = String.format(
            loc, "%s%,.0f ₽",
            if (result >= 0) "+" else "−", kotlin.math.abs(result)
        )
        textResult.setTextColor(
            when {
                result > 0 -> 0xFF4ADE80.toInt()
                result < 0 -> 0xFFF87171.toInt()
                else -> 0xFF9AA3B5.toInt()
            }
        )
        textOvertime.text = String.format(loc, "%.2f ч", overtime)
        textDaysCount.text = days.size.toString()
    }
}

