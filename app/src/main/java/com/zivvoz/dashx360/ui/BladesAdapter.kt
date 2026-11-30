package com.zivvoz.dashx360.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.zivvoz.dashx360.R
import com.zivvoz.dashx360.data.AppItem

class BladesAdapter(
    private var items: List<AppItem>,
    private val onItemClick: (AppItem) -> Unit,
    private val onItemFocus: (AppItem) -> Unit
) : RecyclerView.Adapter<BladesAdapter.BladeViewHolder>() {

    fun updateItems(newItems: List<AppItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BladeViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_app_card, parent, false)
        return BladeViewHolder(view)
    }

    override fun onBindViewHolder(holder: BladeViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, onItemClick, onItemFocus)
    }

    override fun getItemCount(): Int = items.size

    class BladeViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardContainer: View = itemView.findViewById(R.id.cardContainer)
        private val appIcon: ImageView = itemView.findViewById(R.id.appIcon)
        private val appTitle: TextView = itemView.findViewById(R.id.appTitle)
        private val appSubtitle: TextView = itemView.findViewById(R.id.appSubtitle)
        private val btnIndicator: ImageView = itemView.findViewById(R.id.btnIndicator)

        fun bind(
            item: AppItem,
            onClick: (AppItem) -> Unit,
            onFocus: (AppItem) -> Unit
        ) {
            appTitle.text = item.title
            appSubtitle.text = item.subtitle
            if (item.icon != null) {
                appIcon.setImageDrawable(item.icon)
            } else {
                appIcon.setImageResource(R.drawable.ic_xbox_logo)
            }

            cardContainer.setOnClickListener {
                onClick(item)
            }

            cardContainer.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    btnIndicator.visibility = View.VISIBLE
                    cardContainer.scaleX = 1.03f
                    cardContainer.scaleY = 1.03f
                    onFocus(item)
                } else {
                    btnIndicator.visibility = View.INVISIBLE
                    cardContainer.scaleX = 1.0f
                    cardContainer.scaleY = 1.0f
                }
            }
        }
    }
}
