package com.example.orderreminders.utils

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import android.widget.TextView
import com.example.orderreminders.R

/** About 45,000 medicine names for autocomplete, loaded once and only when first needed. */
object DrugNames {
    private class Index(val names: List<String>, val normalized: List<String>)

    @Volatile private var index: Index? = null

    /** Reads a file: call from a background thread. */
    @Synchronized
    private fun load(context: Context): Index = index ?: runCatching {
        val names = context.assets.open("drug_names.txt").bufferedReader().readLines()
        Index(names, names.map(ArabicSearch::normalize))
    }.getOrElse { Index(emptyList(), emptyList()) }.also { index = it }

    class Adapter(context: Context) : BaseAdapter(), Filterable {
        private val appContext = context.applicationContext
        private val inflater = LayoutInflater.from(context)
        private var results = emptyList<String>()

        override fun getCount() = results.size
        override fun getItem(position: Int) = results[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            (convertView ?: inflater.inflate(R.layout.item_suggestion, parent, false)).also {
                (it as TextView).text = results[position]
            }

        // Android runs performFiltering on its own background thread.
        override fun getFilter() = object : Filter() {
            override fun performFiltering(query: CharSequence?) = FilterResults().apply {
                val loaded = load(appContext)
                val found = ArabicSearch.search(loaded.names, loaded.normalized, query?.toString().orEmpty(), 25)
                values = found
                count = found.size
            }

            @Suppress("UNCHECKED_CAST")
            override fun publishResults(query: CharSequence?, found: FilterResults?) {
                results = found?.values as? List<String> ?: emptyList()
                notifyDataSetChanged()
            }
        }
    }
}
