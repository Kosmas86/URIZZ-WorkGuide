package com.kosmos86.urizzworkguide

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class WorkInfoActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_WORK_ID = "work_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_work_info)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)


        setTitle("Инструкция")

        val workId = intent.getLongExtra(EXTRA_WORK_ID, -1L)
        val db = DbHelper(this)

        val work = db.getWorkById(workId)
        findViewById<TextView>(R.id.text_work_name).text =
            if (work != null) "${work.code} ${work.name}" else "Работа не найдена"

        val instruction = db.getInstruction(workId)
        findViewById<TextView>(R.id.text_instruction).text =
            if (instruction.isNullOrBlank()) "Инструкция пока не добавлена" else instruction
    }
}

