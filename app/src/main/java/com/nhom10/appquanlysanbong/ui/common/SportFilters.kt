package com.nhom10.appquanlysanbong.ui.common

import android.view.LayoutInflater
import android.widget.LinearLayout
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.databinding.ItemChipBinding

internal fun LinearLayout.sportFilters(sports: List<ReceptionSport>, selected: String?, includeAll: Boolean = true, select: (String?) -> Unit) =
    catalogFilters(sports.map { it.maMon to it.tenMon }, selected, "Mọi môn".takeIf { includeAll }, select)

internal fun LinearLayout.catalogFilters(
    items: List<Pair<String, String>>, selected: String?, all: String?, select: (String?) -> Unit
) {
    removeAllViews()
    val inflater = LayoutInflater.from(context)
    fun chip(code: String?, label: String) {
        val view = ItemChipBinding.inflate(inflater, this, false).root
        view.text = label
        view.setChipSelected(code == selected)
        (view.layoutParams as LinearLayout.LayoutParams).marginEnd = resources.getDimensionPixelSize(R.dimen.space_s)
        view.setOnClickListener { select(code) }
        addView(view)
    }
    if (all != null) chip(null, all)
    items.forEach { (code, label) -> chip(code, label) }
}
