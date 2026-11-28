package com.ctmhod.islamify

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar

class AdhkarActivity : AppCompatActivity() {
    private lateinit var type: String
    private lateinit var items: List<Dhikr>
    private lateinit var adapter: Adapter
    private lateinit var progress: ProgressBar
    private lateinit var list: RecyclerView
    private lateinit var summary: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = intent.getStringExtra("type") ?: "morning"
        items = Store.load(this)[type]!!

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(col(R.color.bg))
        }
        val tb = MaterialToolbar(this).apply {
            setBackgroundColor(col(R.color.bg))
            setTitleTextColor(col(R.color.text))
            title = if (type == "morning") "Morning Adhkar" else "Evening Adhkar"
        }
        root.addView(tb)
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        tb.navigationIcon?.setTint(col(R.color.text))

        summary = text("", 13f, R.color.text_dim).apply { setPadding(dp(20), 0, dp(20), dp(6)) }
        root.addView(summary)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = items.size
            progressTintList = ColorStateList.valueOf(col(R.color.accent))
            progressBackgroundTintList = ColorStateList.valueOf(col(R.color.track))
        }
        root.addView(progress, lp(h = dp(4)).apply { leftMargin = dp(20); rightMargin = dp(20) })

        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@AdhkarActivity)
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(24))
        }
        adapter = Adapter()
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refreshHeader()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "Reset").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        if (item.itemId == 1) {
            AlertDialog.Builder(this)
                .setTitle("Reset counters?")
                .setMessage("Start this list again from the beginning.")
                .setPositiveButton("Reset") { _, _ ->
                    Store.reset(this, type); adapter.notifyDataSetChanged(); refreshHeader()
                }
                .setNegativeButton("Cancel", null).show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun refreshHeader() {
        val done = Store.doneCount(this, type)
        progress.progress = done
        summary.text = if (done == items.size) "All done. May Allah accept it." else "$done of ${items.size} done"
    }

    private inner class VH(val card: LinearLayout, val index: TextView, val ar: TextView, val note: TextView, val pill: TextView, val btn: TextView) : RecyclerView.ViewHolder(card)

    private inner class Adapter : RecyclerView.Adapter<VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(this@AdhkarActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(16), dp(18), dp(16))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
                pressable()
            }
            val index = text("", 12f, R.color.text_dim)
            val ar = text("", 24f, R.color.text).apply {
                textDirection = View.TEXT_DIRECTION_RTL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setLineSpacing(0f, 1.5f)
            }
            val note = text("", 13f, R.color.text_dim).apply { visibility = View.GONE }
            val pill = text("", 13f, R.color.on_accent, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(6), dp(14), dp(6))
            }
            val top = LinearLayout(this@AdhkarActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(index, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(pill)
            card.addView(top)
            card.addView(ar, lp(top = 10))
            card.addView(note, lp(top = 8))
            val btn = text("", 15f, R.color.on_accent, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            card.addView(btn, lp(top = 14))
            return VH(card, index, ar, note, pill, btn)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, position: Int) {
            val d = items[position]
            val rem = Store.remaining(this@AdhkarActivity, type, d)
            val done = rem == 0
            h.index.text = "${position + 1} of ${items.size}"
            h.ar.text = d.ar
            h.ar.textSize = Store.arabicSp(this@AdhkarActivity)
            h.ar.setTextColor(col(if (done) R.color.text_dim else R.color.text))
            if (d.note != null) { h.note.text = d.note; h.note.visibility = View.VISIBLE } else h.note.visibility = View.GONE
            h.card.background = rounded(col(if (done) R.color.surface_done else R.color.surface), 20)
            h.pill.background = rounded(col(if (done) R.color.track else R.color.accent), 20)
            h.pill.setTextColor(col(if (done) R.color.text_dim else R.color.on_accent))
            h.pill.text = if (done) "Done" else if (d.count == 1) "Tap when done" else "$rem left"
            h.btn.background = rounded(col(if (done) R.color.track else R.color.accent), 14)
            h.btn.setTextColor(col(if (done) R.color.text_dim else R.color.on_accent))
            h.btn.text = if (done) "Done" else if (d.count == 1) "Tap when done" else "Tap to count  ·  $rem left"
            h.card.setOnClickListener {
                val p = h.bindingAdapterPosition
                if (p == RecyclerView.NO_POSITION) return@setOnClickListener
                val cur = Store.remaining(this@AdhkarActivity, type, items[p])
                if (cur <= 0) {
                    return@setOnClickListener
                }
                Store.setRemaining(this@AdhkarActivity, type, items[p], cur - 1)
                h.card.performHapticFeedback(if (cur - 1 == 0) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
                notifyItemChanged(p)
                refreshHeader()
                if (cur - 1 == 0) {
                    val next = (p + 1 until items.size).firstOrNull { Store.remaining(this@AdhkarActivity, type, items[it]) > 0 }
                    if (next != null) list.postDelayed({
                        val sm = object : androidx.recyclerview.widget.LinearSmoothScroller(this@AdhkarActivity) {
                            override fun getVerticalSnapPreference() = SNAP_TO_START
                        }
                        sm.targetPosition = next
                        list.layoutManager?.startSmoothScroll(sm)
                    }, 250)
                }
            }
            h.card.setOnLongClickListener {
                val p = h.bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) {
                    Store.setRemaining(this@AdhkarActivity, type, items[p], items[p].count)
                    notifyItemChanged(p); refreshHeader()
                }
                true
            }
        }
    }
}
