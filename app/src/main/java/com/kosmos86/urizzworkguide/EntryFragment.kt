package com.kosmos86.urizzworkguide

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class EntryFragment : Fragment(), WorkAdapter.Listener {

    companion object {
        // Варианты статуса дня: пока пусто — добавим позже одним списком
        val STATUS_OPTIONS = listOf<String>()
        const val STATUS_PLACEHOLDER = "Не выбран"
    }

    private lateinit var db: DbHelper
    private lateinit var adapter: WorkAdapter

    private lateinit var textDate: TextView
    private lateinit var editSearch: EditText
    private lateinit var editNote: EditText
    private lateinit var textTotalHours: TextView
    private lateinit var textTotalEarnings: TextView

    private val dateIso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dateRu = SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru"))

    private var selectedDate: String = dateIso.format(Calendar.getInstance().time)
    private var groupFilter = 0
    private val quantities = mutableMapOf<Long, Double>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_entry, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        db = DbHelper(requireContext())

        textDate = view.findViewById(R.id.text_date)
        editSearch = view.findViewById(R.id.edit_search)
        editNote = view.findViewById(R.id.edit_note)
        textTotalHours = view.findViewById(R.id.text_total_hours)
        textTotalEarnings = view.findViewById(R.id.text_total_earnings)

        val recycler = view.findViewById<RecyclerView>(R.id.recycler_works)
        adapter = WorkAdapter(this)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        setupStatusSpinner(view)
        setupGroupSpinner(view)

        view.findViewById<Button>(R.id.button_pick_date).setOnClickListener { pickDate() }
        view.findViewById<Button>(R.id.button_save_day).setOnClickListener { saveDay() }

        editSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = rebuild()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        loadDay()
        rebuild()
    }

    private fun setupStatusSpinner(view: View) {
        val spinner = view.findViewById<Spinner>(R.id.spinner_status)
        // Пока список пуст — показываем только заглушку. Когда STATUS_OPTIONS
        // наполнится, заглушка останется первым пунктом
        val items = listOf(STATUS_PLACEHOLDER) + STATUS_OPTIONS
        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            items
        )
    }

    private fun setupGroupSpinner(view: View) {
        val spinner = view.findViewById<Spinner>(R.id.spinner_group)
        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Все работы", "Юридические лица", "Физические лица", "Производственный участок")
        )
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
                groupFilter = pos
                rebuild()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
    }

    private fun pickDate() {
        val cal = Calendar.getInstance()
        cal.time = dateIso.parse(selectedDate) ?: return
        DatePickerDialog(requireContext(), { _, y, m, d ->
            cal.set(y, m, d)
            selectedDate = dateIso.format(cal.time)
            loadDay()
            rebuild()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun loadDay() {
        quantities.clear()
        editNote.setText("")
        quantities.putAll(db.getDayQuantities(selectedDate))
        db.getDay(selectedDate)?.let { editNote.setText(it.note) }
        updateDateLabel()
    }

    private fun updateDateLabel() {
        val today = dateIso.format(Calendar.getInstance().time)
        val label = dateRu.format(dateIso.parse(selectedDate)!!)
        textDate.text = if (selectedDate == today) "Сегодня, $label" else label
    }

    private fun groupName(code: String): String = when {
        code.startsWith("ЮЛ") -> "Юридические лица"
        code.startsWith("ФЛ") -> "Физические лица"
        else -> "Производственный участок"
    }

    private fun rebuild() {
        val query = editSearch.text.toString().trim().lowercase(Locale.forLanguageTag("ru"))
        val all = db.getAllWorks()
        var filtered = when (groupFilter) {
            1 -> all.filter { it.code.startsWith("ЮЛ") }
            2 -> all.filter { it.code.startsWith("ФЛ") }
            3 -> all.filter { it.code.startsWith("ПУ") }
            else -> all
        }
        if (query.isNotEmpty()) {
            filtered = filtered.filter {
                it.name.lowercase(Locale.forLanguageTag("ru")).contains(query) ||
                        it.code.lowercase(Locale.forLanguageTag("ru")).contains(query)
            }
        }

        val rows = mutableListOf<Row>()

        // В режиме «Все работы» без поиска — блок избранного сверху
        if (groupFilter == 0 && query.isEmpty()) {
            val favorites = filtered.filter { it.isFavorite }
            if (favorites.isNotEmpty()) {
                rows.add(Row.Header("★ ИЗБРАННЫЕ"))
                favorites.forEach { rows.add(Row.WorkRow(it, quantities[it.id] ?: 0.0)) }
            }
        }

        val order = listOf("Юридические лица", "Физические лица", "Производственный участок")
        val groups = filtered.groupBy { groupName(it.code) }
        order.forEach { group ->
            groups[group]?.forEach { rows.add(Row.WorkRow(it, quantities[it.id] ?: 0.0)) }
        }

        adapter.submit(rows)
        view?.findViewById<TextView>(R.id.text_empty)?.visibility =
            if (rows.isEmpty()) View.VISIBLE else View.GONE
        updateTotals()
    }

    private fun updateTotals() {
        var totalHours = 0.0
        db.getAllWorks().forEach { work ->
            totalHours += work.hours * (quantities[work.id] ?: 0.0)
        }

        textTotalHours.text = String.format(Locale.forLanguageTag("ru"), "Часы: %.2f", totalHours)

        val prefs = requireActivity()
            .getSharedPreferences(SettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        val salary = prefs.getString(SettingsFragment.KEY_SALARY, "28060")?.replace(',', '.')?.toDoubleOrNull() ?: 28060.0
        val monthHours = prefs.getString(SettingsFragment.KEY_MONTH_HOURS, "164.33")?.replace(',', '.')?.toDoubleOrNull() ?: 164.33
        val multiplier = prefs.getString(SettingsFragment.KEY_MULTIPLIER, "1.35")?.replace(',', '.')?.toDoubleOrNull() ?: 1.35
        val rate = if (monthHours > 0) salary / monthHours * multiplier else 0.0

        textTotalEarnings.text =
            String.format(Locale.forLanguageTag("ru"), "Заработок: %,.0f ₽", totalHours * rate)
    }

    override fun onQtyClicked(workId: Long, delta: Int) {
        val newValue = ((quantities[workId] ?: 0.0) + delta).coerceAtLeast(0.0)
        quantities[workId] = newValue
        rebuild()
    }

    override fun onFavoriteClicked(workId: Long) {
        val work = db.getAllWorks().firstOrNull { it.id == workId } ?: return
        db.setFavorite(workId, !work.isFavorite)
        rebuild()
    }

    private fun saveDay() {
        var totalHours = 0.0
        db.getAllWorks().forEach { work ->
            totalHours += work.hours * (quantities[work.id] ?: 0.0)
        }

        val prefs = requireActivity()
            .getSharedPreferences(SettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        val salary = prefs.getString(SettingsFragment.KEY_SALARY, "28060")?.replace(',', '.')?.toDoubleOrNull() ?: 28060.0
        val monthHours = prefs.getString(SettingsFragment.KEY_MONTH_HOURS, "164.33")?.replace(',', '.')?.toDoubleOrNull() ?: 164.33
        val multiplier = prefs.getString(SettingsFragment.KEY_MULTIPLIER, "1.35")?.replace(',', '.')?.toDoubleOrNull() ?: 1.35
        val rate = if (monthHours > 0) salary / monthHours * multiplier else 0.0

        val hasAny = quantities.values.any { it > 0.0 }
        if (!hasAny) {
            Toast.makeText(requireContext(), "Отметьте хотя бы одну работу", Toast.LENGTH_SHORT).show()
            return
        }

        val status = if (STATUS_OPTIONS.isEmpty()) "" else
            view?.findViewById<Spinner>(R.id.spinner_status)?.selectedItem?.toString() ?: ""

        db.saveDay(
            date = selectedDate,
            status = status,
            note = editNote.text.toString(),
            quantities = quantities,
            totalHours = totalHours,
            earnings = totalHours * rate
        )

        Toast.makeText(requireContext(), "День сохранён", Toast.LENGTH_SHORT).show()
    }
}

/*
Что здесь как работает
Счётчики «−» и «+» меняют количество повторений работы; часы и заработок внизу пересчитываются
сразу, ставка берётся из ваших настроек. Сохранение поверх: если день с этой датой уже сохранён —
новая запись заменит старую, а не задублируется. Повторное открытие того же дня подгружает всё,
что в него внесено. Избранное: звёздочка сохраняется в базе, в режиме «Все работы» избранные
поднимаются наверх под заголовком «★ ИЗБРАННЫЕ». Статус дня: спиннер есть, хранится в базе,
но вариантов пока нет — потом просто впишете их в STATUS_OPTIONS, и всё заработает без правок elsewhere.
Поиск работает и по названию, и по коду (можно набрать «ФЛ.05»)
*/