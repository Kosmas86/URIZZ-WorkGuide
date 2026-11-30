package com.kosmos86.urizzworkguide

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import java.util.Locale

class SettingsFragment : Fragment() {

    companion object {
        const val PREFS_NAME = "app_settings"
        const val KEY_SALARY = "salary"
        const val KEY_MONTH_HOURS = "month_hours"
        const val KEY_MULTIPLIER = "multiplier"
        const val KEY_SHIFT_HOURS = "shift_hours"
    }

    private lateinit var editSalary: EditText
    private lateinit var editMonthHours: EditText
    private lateinit var editMultiplier: EditText
    private lateinit var editShiftHours: EditText
    private lateinit var textHourRate: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        editSalary = view.findViewById(R.id.edit_salary)
        editMonthHours = view.findViewById(R.id.edit_month_hours)
        editMultiplier = view.findViewById(R.id.edit_multiplier)
        editShiftHours = view.findViewById(R.id.edit_shift_hours)
        textHourRate = view.findViewById(R.id.text_hour_rate)

        val prefs = requireActivity()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Заполняем поля сохранёнными значениями или подсказками
        editSalary.setText(prefs.getString(KEY_SALARY, "28060"))
        editMonthHours.setText(prefs.getString(KEY_MONTH_HOURS, "164,33"))
        editMultiplier.setText(prefs.getString(KEY_MULTIPLIER, "1,35"))
        editShiftHours.setText(prefs.getString(KEY_SHIFT_HOURS, "8"))

        // Живой пересчёт ставки при любом изменении полей
        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { updateRate() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        }
        listOf(editSalary, editMonthHours, editMultiplier, editShiftHours)
            .forEach { it.addTextChangedListener(watcher) }

        updateRate()

        view.findViewById<Button>(R.id.button_save_settings).setOnClickListener {
            saveSettings(prefs)
        }
    }

    private fun parseDouble(text: String): Double? {
        return text.replace(',', '.').trim().toDoubleOrNull()
    }

    private fun updateRate() {
        val salary = parseDouble(editSalary.text.toString())
        val hours = parseDouble(editMonthHours.text.toString())
        val multiplier = parseDouble(editMultiplier.text.toString())

        val rate = if (salary != null && hours != null && multiplier != null && hours > 0) {
            salary / hours * multiplier
        } else null

        textHourRate.text = if (rate != null) {
            String.format(Locale.forLanguageTag("ru"), "%,.2f ₽/ч", rate)
        } else {
            "0 ₽/ч"
        }
    }

    private fun saveSettings(prefs: android.content.SharedPreferences) {
        val salary = parseDouble(editSalary.text.toString())
        val hours = parseDouble(editMonthHours.text.toString())
        val multiplier = parseDouble(editMultiplier.text.toString())
        val shift = parseDouble(editShiftHours.text.toString())

        if (salary == null || hours == null || multiplier == null || shift == null) {
            Toast.makeText(requireContext(), "Заполните все поля числами", Toast.LENGTH_SHORT).show()
            return
        }

        prefs.edit()
            .putString(KEY_SALARY, formatForSave(salary))
            .putString(KEY_MONTH_HOURS, formatForSave(hours))
            .putString(KEY_MULTIPLIER, formatForSave(multiplier))
            .putString(KEY_SHIFT_HOURS, formatForSave(shift))
            .apply()

        Toast.makeText(requireContext(), "Настройки сохранены", Toast.LENGTH_SHORT).show()
    }

    private fun formatForSave(value: Double): String {
        return String.format(Locale.US, "%.2f", value)
    }
}
