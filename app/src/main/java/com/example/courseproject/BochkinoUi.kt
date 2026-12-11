package com.example.courseproject

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.method.PasswordTransformationMethod
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import coil.load
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import java.util.Locale
import kotlin.math.roundToInt

internal object BochflixColors {
    const val background = 0xFF080809.toInt()
    const val surface = 0xFF131315.toInt()
    const val surfaceRaised = 0xFF1E1E21.toInt()
    const val border = 0xFF303033.toInt()
    const val white = 0xFFF7F7F7.toInt()
    const val muted = 0xFFACACB2.toInt()
    const val green = 0xFFA8D68E.toInt()
    const val amber = 0xFFF3C37C.toInt()
}

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

internal fun AppCompatActivity.installScreen(root: View) {
    val left = root.paddingLeft
    val top = root.paddingTop
    val right = root.paddingRight
    val bottom = root.paddingBottom
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = Color.TRANSPARENT
    window.navigationBarColor = Color.TRANSPARENT
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
    root.setBackgroundColor(BochflixColors.background)
    setContentView(root)
    var imeWasVisible = false
    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
        val bottomInset = maxOf(bars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
        view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bottomInset)

        if (imeVisible && !imeWasVisible) {
            view.post {
                val focused = view.findFocus()
                if (focused is EditText) {
                    focused.requestRectangleOnScreen(Rect(0, 0, focused.width, focused.height), true)
                }
            }
        }
        imeWasVisible = imeVisible
        insets
    }
    ViewCompat.requestApplyInsets(root)
}

internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

internal fun Context.row() = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

internal fun Context.panel(color: Int = BochflixColors.surface, radius: Int = 16, stroke: Int? = null) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

internal fun Context.pressFeedback(radius: Int = 12) = RippleDrawable(
    ColorStateList.valueOf(0x29FFFFFF),
    null,
    panel(Color.WHITE, radius)
)

internal fun Context.label(
    value: CharSequence,
    size: Float = 16f,
    color: Int = BochflixColors.white,
    bold: Boolean = false
) = TextView(this).apply {
    text = value
    textSize = size
    setTextColor(color)
    if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    includeFontPadding = false
}

internal fun Context.wordmark(id: Boolean = false) = ImageView(this).apply {
    setImageResource(if (id) R.drawable.bochflix_id_wordmark else R.drawable.bochflix_wordmark)
    scaleType = ImageView.ScaleType.FIT_CENTER
    contentDescription = if (id) "BOCHFLIX ID" else getString(R.string.app_name)
}

internal fun Context.iconButton(@DrawableRes icon: Int, description: String, action: () -> Unit) =
    ImageButton(this).apply {
        setImageResource(icon)
        setPadding(dp(13), dp(13), dp(13), dp(13))
        scaleType = ImageView.ScaleType.FIT_CENTER
        imageTintList = ColorStateList.valueOf(BochflixColors.white)
        background = pressFeedback()
        contentDescription = description
        TooltipCompat.setTooltipText(this, description)
        setOnClickListener { action() }
    }

internal fun Context.screenHeader(
    @DrawableRes icon: Int,
    description: String,
    trailing: View? = null,
    action: () -> Unit
) = row().apply {
    setPadding(dp(8), 0, dp(8), 0)
    addView(iconButton(icon, description, action), LinearLayout.LayoutParams(dp(48), dp(48)))
    addView(wordmark(), LinearLayout.LayoutParams(dp(98), dp(28)).apply { marginStart = dp(4) })
    addView(View(this@screenHeader), LinearLayout.LayoutParams(0, 1, 1f))
    if (trailing != null) addView(trailing, LinearLayout.LayoutParams(dp(48), dp(48)))
}

internal fun Context.primaryButton(value: String, @DrawableRes icon: Int = 0, action: () -> Unit) =
    actionButton(value, true, icon, action)

internal fun Context.outlineButton(value: String, @DrawableRes icon: Int = 0, action: () -> Unit) =
    actionButton(value, false, icon, action)

private fun Context.actionButton(value: String, primary: Boolean, @DrawableRes icon: Int, action: () -> Unit) =
    MaterialButton(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        cornerRadius = dp(12)
        insetTop = 0
        insetBottom = 0
        val foreground = if (primary) BochflixColors.background else BochflixColors.white
        val fill = if (primary) BochflixColors.white else BochflixColors.surface
        backgroundTintList = ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(BochflixColors.surfaceRaised, fill)
        )
        setTextColor(ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(BochflixColors.muted, foreground)
        ))
        rippleColor = ColorStateList.valueOf(if (primary) 0x25000000 else 0x29FFFFFF)
        if (!primary) {
            strokeWidth = dp(1)
            strokeColor = ColorStateList.valueOf(BochflixColors.border)
        }
        if (icon != 0) {
            setIconResource(icon)
            iconTint = ColorStateList.valueOf(foreground)
            iconSize = dp(18)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        }
        setOnClickListener { action() }
    }

internal fun Context.secondaryAction(value: String, action: () -> Unit) = label(value, 14f).apply {
    gravity = Gravity.CENTER
    minHeight = dp(48)
    setPadding(dp(10), dp(8), dp(10), dp(8))
    background = pressFeedback()
    isFocusable = true
    setOnClickListener { action() }
}

internal fun Context.inputField(hintText: String, inputType: Int, @DrawableRes icon: Int = 0) =
    EditText(this).apply {
        hint = hintText
        this.inputType = inputType
        textSize = 15f
        setTextColor(BochflixColors.white)
        setHintTextColor(BochflixColors.muted)
        setPaddingRelative(dp(14), 0, dp(14), 0)
        background = panel(BochflixColors.surfaceRaised, 12, BochflixColors.border)
        onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
            background = panel(BochflixColors.surfaceRaised, 12, if (focused) BochflixColors.muted else BochflixColors.border)
        }
        if (icon != 0) {
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(BochflixColors.muted)
            compoundDrawablePadding = dp(10)
        }
    }

internal fun Context.authForm(content: LinearLayout) = ScrollView(this).apply {
    isFillViewport = true
    val availableWidth = resources.configuration.screenWidthDp
    val cardWidth = dp((availableWidth - 48).coerceIn(220, 420))
    addView(FrameLayout(this@authForm).apply {
        setPadding(0, dp(24), 0, dp(24))
        addView(content, FrameLayout.LayoutParams(cardWidth, -2, Gravity.CENTER))
    }, FrameLayout.LayoutParams(-1, -2))
}

internal fun Context.authCard() = column().apply {
    background = panel(BochflixColors.surface, 24, BochflixColors.border)
    setPadding(dp(22), dp(26), dp(22), dp(18))
    addView(wordmark(id = true), LinearLayout.LayoutParams(dp(180), dp(47)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
    })
}

internal fun Context.passwordVisibility(field: EditText) = MaterialCheckBox(this).apply {
    text = "Показать пароль"
    textSize = 13f
    minHeight = dp(48)
    setTextColor(BochflixColors.muted)
    setOnCheckedChangeListener { _, visible ->
        field.transformationMethod = if (visible) null else PasswordTransformationMethod.getInstance()
        field.setSelection(field.text.length)
    }
}

internal fun Film.loadPoster(image: ImageView) {
    if (posterUrl.startsWith("http")) image.load(posterUrl) { crossfade(true) }
    else posterResource(image.context).takeIf { it != 0 }?.let(image::setImageResource)
}

internal fun Film.ratingText(): String? = rating.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }

internal fun Context.artworkShade() = GradientDrawable(
    GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(0x00080809, 0x00080809, 0x74080809, BochflixColors.background)
)

internal fun Context.ratingBadge(rating: String) = label("★ $rating", 12f, BochflixColors.green, bold = true).apply {
    background = panel(0xFF182019.toInt(), 7)
    setPadding(dp(8), dp(5), dp(8), dp(5))
}

internal enum class BochflixTab(val title: String, @DrawableRes val icon: Int) {
    HOME("Главная", R.drawable.ic_bochflix_home),
    CATALOGUE("Каталог", R.drawable.ic_bochflix_catalog),
    PROFILE("Профиль", R.drawable.ic_bochflix_profile)
}

internal fun Context.bottomNavigation(active: BochflixTab?, onSelect: (BochflixTab) -> Unit) = column().apply {
    addView(View(this@bottomNavigation).apply { setBackgroundColor(BochflixColors.border) },
        LinearLayout.LayoutParams(-1, dp(1)))
    addView(row().apply {
        for (tab in BochflixTab.entries) {
            val color = if (tab == active) BochflixColors.white else BochflixColors.muted
            addView(column().apply {
                gravity = Gravity.CENTER
                isSelected = tab == active
                isFocusable = true
                contentDescription = tab.title
                background = pressFeedback()
                addView(ImageView(this@bottomNavigation).apply {
                    setImageResource(tab.icon)
                    imageTintList = ColorStateList.valueOf(color)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(22), dp(22)))
                addView(label(tab.title, 11f, color, bold = tab == active).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) })
                setOnClickListener { onSelect(tab) }
            }, LinearLayout.LayoutParams(0, -1, 1f))
        }
    }, LinearLayout.LayoutParams(-1, dp(57)))
}

internal fun AppCompatActivity.openTab(tab: BochflixTab) {
    if (tab == BochflixTab.PROFILE) {
        startActivity(Intent(this, AccountActivity::class.java))
    } else {
        startActivity(Intent(this, CatalogueActivity::class.java)
            .putExtra(CatalogueActivity.EXTRA_TAB, tab.name)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}
