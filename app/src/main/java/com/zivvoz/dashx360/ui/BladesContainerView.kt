package com.zivvoz.dashx360.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zivvoz.dashx360.R
import com.zivvoz.dashx360.data.AppItem
import com.zivvoz.dashx360.data.BladeType

class BladesContainerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val allBlades = BladeType.entries.toTypedArray()
    var currentBladeIndex = 2 // Default: GAMES
        private set

    private val tabsLayout: LinearLayout
    private val mainBladeCard: FrameLayout
    private val recyclerView: RecyclerView
    private val bladeTitleText: TextView
    private var adapter: BladesAdapter? = null

    var onBladeChangeListener: ((BladeType) -> Unit)? = null

    init {
        // Layout vertical para abas no topo e conteúdo principal
        val contentContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        // Barra horizontal de Abas Chanfradas das Blades
        tabsLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                54.dpToPx()
            ).apply {
                setMargins(24.dpToPx(), 0, 24.dpToPx(), 0)
            }
        }
        contentContainer.addView(tabsLayout)

        // Cartão principal da Blade ativa
        mainBladeCard = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(24.dpToPx(), 0, 24.dpToPx(), 12.dpToPx())
            }
            background = ContextCompat.getDrawable(context, R.drawable.bg_blade_games)
        }

        val cardInner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(16.dpToPx(), 16.dpToPx(), 16.dpToPx(), 16.dpToPx())
        }

        bladeTitleText = TextView(context).apply {
            text = context.getString(R.string.blade_games)
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(8.dpToPx(), 0, 0, 12.dpToPx())
        }
        cardInner.addView(bladeTitleText)

        recyclerView = RecyclerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            layoutManager = LinearLayoutManager(context)
        }
        cardInner.addView(recyclerView)
        mainBladeCard.addView(cardInner)
        contentContainer.addView(mainBladeCard)

        addView(contentContainer)
        setupTabs()
    }

    private fun setupTabs() {
        tabsLayout.removeAllViews()
        for ((index, blade) in allBlades.withIndex()) {
            val tab = TextView(context).apply {
                text = context.getString(blade.titleRes)
                textSize = 14f
                setTextColor(if (index == currentBladeIndex) Color.WHITE else 0x90FFFFFF.toInt())
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(16.dpToPx(), 8.dpToPx(), 16.dpToPx(), 8.dpToPx())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(3.dpToPx(), 0, 3.dpToPx(), 0)
                }
                background = createTabBackground(blade.headerColor, index == currentBladeIndex)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectBlade(index)
                }
            }
            tabsLayout.addView(tab)
        }
    }

    private fun createTabBackground(color: Int, isSelected: Boolean): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(
                16.dpToPx().toFloat(), 16.dpToPx().toFloat(),
                16.dpToPx().toFloat(), 16.dpToPx().toFloat(),
                0f, 0f, 0f, 0f
            )
            setColor(if (isSelected) color else (color and 0x00FFFFFF) or 0x60000000)
            if (isSelected) {
                setStroke(2.dpToPx(), Color.WHITE)
            }
        }
    }

    fun setAdapter(adapter: BladesAdapter) {
        this.adapter = adapter
        recyclerView.adapter = adapter
    }

    fun updateBladeContent(items: List<AppItem>) {
        val currentBlade = allBlades[currentBladeIndex]
        bladeTitleText.text = context.getString(currentBlade.titleRes)
        mainBladeCard.background = ContextCompat.getDrawable(context, currentBlade.bgDrawableRes)
        adapter?.updateItems(items)
        setupTabs()
    }

    fun previousBlade() {
        if (currentBladeIndex > 0) {
            selectBlade(currentBladeIndex - 1)
        }
    }

    fun nextBlade() {
        if (currentBladeIndex < allBlades.size - 1) {
            selectBlade(currentBladeIndex + 1)
        }
    }

    fun selectBlade(newIndex: Int) {
        if (newIndex == currentBladeIndex) return
        val direction = if (newIndex > currentBladeIndex) 1 else -1
        currentBladeIndex = newIndex

        // Animação de deslizamento suave da Blade
        val startTranslation = (direction * 180).dpToPx().toFloat()
        mainBladeCard.translationX = startTranslation
        mainBladeCard.alpha = 0.5f

        mainBladeCard.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(240)
            .setInterpolator(DecelerateInterpolator())
            .start()

        onBladeChangeListener?.invoke(allBlades[currentBladeIndex])
    }

    private fun Int.dpToPx(): Int = (this * context.resources.displayMetrics.density).toInt()
}
