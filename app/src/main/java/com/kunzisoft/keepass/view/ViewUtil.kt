/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package com.kunzisoft.keepass.view

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.Selection
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.method.PasswordTransformationMethod
import android.text.style.ClickableSpan
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.menu.ActionMenuItemView
import androidx.appcompat.widget.ActionMenuView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.forEach
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import com.google.android.material.appbar.CollapsingToolbarLayout
import com.google.android.material.snackbar.Snackbar
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.credentialprovider.passkey.data.AndroidPrivilegedApp
import com.kunzisoft.keepass.database.exception.LocalizedException
import com.kunzisoft.keepass.database.helper.getLocalizedMessage
import com.kunzisoft.keepass.settings.PreferencesUtil
import com.kunzisoft.keepass.tasks.ActionRunnable
import java.util.EnumSet


/**
 * Replace font by monospace, must be called after setText()
 */
fun TextView.applyFontVisibility() {
    val typeFace = Typeface.createFromAsset(context.assets, "fonts/FiraMono-Regular.ttf")
    typeface = typeFace
}

fun TextView.applyHiddenStyle(apply: Boolean, changeMaxLines: Boolean = true) {
    if (apply) {
        transformationMethod = PasswordTransformationMethod.getInstance()
        if (changeMaxLines)
            maxLines = 1
    } else {
        transformationMethod = null
        if (changeMaxLines)
            maxLines = 800
    }
}

fun TextView.setTextSize(unit: Int, defaultSize: Float, multiplier: Float) {
    if (multiplier > 0.0F)
        setTextSize(unit, defaultSize * multiplier)
}

fun TextView.strikeOut(strikeOut: Boolean) {
    paintFlags = if (strikeOut)
        paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
    else
        paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
}

fun TextView.underline(underline: Boolean) {
    paintFlags = if (underline)
        paintFlags or Paint.UNDERLINE_TEXT_FLAG
    else
        paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
}

/**
 * To fix crash on poorly old OS implementation #2524
 * Must be used instead of "setText(value, 0, value.size)"
 */
fun TextView.setCharArray(value: CharArray) {
    val spannableStringBuilder = SpannableStringBuilder()
    value.forEach { char ->
        spannableStringBuilder.append(char)
    }
    this.text = spannableStringBuilder
}

fun TextView.customLink(listener: (View) -> Unit) {
    val spannableString = SpannableString(this.text)
    val clickableSpan = object : ClickableSpan() {
        override fun onClick(view: View) {
            Selection.setSelection((view as TextView).text as Spannable, 0)
            view.invalidate()
            listener.invoke(view)
        }
    }
    spannableString.setSpan(clickableSpan, 0, text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    this.movementMethod = LinkMovementMethod.getInstance() // without LinkMovementMethod, link can not click
    this.setText(spannableString, TextView.BufferType.SPANNABLE)
}

fun Snackbar.asError(): Snackbar {
    this.view.apply {
        setBackgroundColor(Color.RED)
        findViewById<TextView>(R.id.snackbar_text).setTextColor(Color.WHITE)
    }
    return this
}

fun View.collapse(animate: Boolean = true,
                  onCollapseFinished: (() -> Unit)? = null) {
    val recordViewHeight = layoutParams.height
    val slideAnimator = ValueAnimator.ofInt(height, 0)
    slideAnimator.duration = if (animate) 300L else 0L
    slideAnimator.addUpdateListener { animation ->
        layoutParams.height = animation.animatedValue as Int
        requestLayout()
    }
    AnimatorSet().apply {
        play(slideAnimator)
        interpolator = AccelerateDecelerateInterpolator()
        addListener(object: Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {
            }
            override fun onAnimationRepeat(animation: Animator) {}
            override fun onAnimationEnd(animation: Animator) {
                visibility = View.GONE
                layoutParams.height = recordViewHeight
                onCollapseFinished?.invoke()
            }
            override fun onAnimationCancel(animation: Animator) {}
        })
    }.start()
}

fun View.expand(animate: Boolean = true,
                defaultHeight: Int? = null,
                onExpandFinished: (() -> Unit)? = null)  {
    val viewHeight = defaultHeight ?: layoutParams.height
    layoutParams.height = 0
    val slideAnimator = ValueAnimator
            .ofInt(0, viewHeight)
    slideAnimator.duration = if (animate) 300L else 0L
    var alreadyVisible = false
    slideAnimator.addUpdateListener { animation ->
        layoutParams.height = animation.animatedValue as Int
        if (!alreadyVisible && layoutParams.height > 0) {
            visibility = View.VISIBLE
            alreadyVisible = true
        }
        requestLayout()
    }
    AnimatorSet().apply {
        play(slideAnimator)
        interpolator = AccelerateDecelerateInterpolator()
        addListener(object: Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {}
            override fun onAnimationRepeat(animation: Animator) {}
            override fun onAnimationEnd(animation: Animator) {
                onExpandFinished?.invoke()
            }
            override fun onAnimationCancel(animation: Animator) {}
        })
    }.start()
}

/***
 * This function returns the actual height the layout.
 * The getHeight() function returns the current height which might be zero if
 * the layout's visibility is GONE
 */
fun ViewGroup.getFullHeight(): Int {
    val initialVisibility = visibility
    visibility = View.VISIBLE
    val widthSpec = View.MeasureSpec.makeMeasureSpec(
        if (width > 0) width else (parent as? View)?.width ?: resources.displayMetrics.widthPixels,
        View.MeasureSpec.AT_MOST
    )
    measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
    val totalHeight = measuredHeight
    visibility = initialVisibility
    return totalHeight
}

fun View.hideByFading() {
    alpha = 1f
    animate()
            .alpha(0f)
            .setDuration(140)
            .setListener(object: Animator.AnimatorListener {
                override fun onAnimationStart(p0: Animator) {}
                override fun onAnimationEnd(p0: Animator) {
                    isVisible = false
                }
                override fun onAnimationCancel(p0: Animator) {}
                override fun onAnimationRepeat(p0: Animator) {}
            })
}

fun View.showByFading() {
    if (!isVisible) {
        isVisible = true
        // Trick to keep the focus
        alpha = 0.0001f
        animate()
            .alpha(1f)
            .setDuration(140)
            .setListener(null)
    }
}

fun View.updateButtonPaddingStart() {
    resources.getDimensionPixelSize(
        if (PreferencesUtil.showLockDatabaseButton(context)) {
            R.dimen.actionbar_button_size
        } else {
            R.dimen.hidden_actionbar_button_size
        }
    ).let { lockPadding ->
        updatePaddingRelative(start = lockPadding)
    }
}

fun View.updateButtonPaddingEnd() {
    updatePaddingRelative(end = resources.getDimensionPixelSize(
        R.dimen.actionbar_button_big_size))
}

@DrawableRes
private fun safetyImageResource(isSafe: Boolean): Int {
    return if (isSafe)
        R.drawable.ic_safety_check_white_24dp
    else
        R.drawable.ic_safety_check_off_white_24dp
}

fun Context.safetyImageDrawable(isSafe: Boolean, defaultBackground: Boolean = true): Drawable? {
    val drawableRes = safetyImageResource(isSafe)
    val colorRes = if (isSafe) {
        if (defaultBackground) {
            R.color.green
        } else {
            R.color.white
        }
    } else {
        R.color.orange
    }
    ContextCompat.getDrawable(this, drawableRes)?.let { drawable ->
        val mutated = drawable.mutate()
        DrawableCompat.setTint(mutated, ContextCompat.getColor(this, colorRes))
        return mutated
    }
    return null
}

fun Context.safetyImageBitmap(isSafe: Boolean, defaultBackground: Boolean = true): Bitmap? {
    return safetyImageDrawable(isSafe, defaultBackground)?.toBitmap()
}

fun Context.toastError(e: Throwable?) {
    val message = if (e is LocalizedException)
        e.getLocalizedMessage(resources)
    else e?.localizedMessage
    message?.let {
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }
}

fun Context.showActionErrorIfNeeded(result: ActionRunnable.Result) {
    if (!result.isSuccess) {
        result.exception?.getLocalizedMessage(resources)?.let { errorMessage ->
            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show()
        } ?: result.message?.let { message ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }
}

fun View.showError(error: Throwable?, anchorViewId: Int? = null) {
    val message = if (error is LocalizedException) {
        error.getLocalizedMessage(resources) ?: error.message
    } else error?.message
    message?.let {
        Snackbar.make(this, message, Snackbar.LENGTH_LONG).asError()
            .apply {
                anchorViewId?.let { setAnchorView(it) }
            }.show()
    }
}

fun View.showActionErrorIfNeeded(result: ActionRunnable.Result) {
    if (!result.isSuccess) {
        val message = result.exception?.getLocalizedMessage(resources) ?: result.message
        message?.let {
            Snackbar.make(this, it, Snackbar.LENGTH_LONG).asError().show()
        }
    }
}

fun Activity.showActionErrorIfNeeded(result: ActionRunnable.Result) {
    if (!result.isSuccess) {
        findViewById<View>(android.R.id.content)?.showActionErrorIfNeeded(result)
    }
}

fun Toolbar.changeControlColor(color: Int) {
    val colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP);
    for (i in 0 until childCount) {
        val view: View = getChildAt(i)
        // Change the color of back button (or open drawer button).
        if (view is ImageView) {
            //Action Bar back button
            view.drawable.colorFilter = colorFilter
        }
        if (view is ActionMenuView) {
            view.post {
                for (j in 0 until view.childCount) {
                    // Change the color of any ActionMenuViews - icons that
                    // are not back button, nor text, nor overflow menu icon.
                    val innerView: View = view.getChildAt(j)
                    if (innerView is ActionMenuItemView) {
                        innerView.compoundDrawables.forEach { drawable ->
                            //Important to set the color filter in separate thread,
                            //by adding it to the message queue
                            //Won't work otherwise.
                            drawable?.colorFilter = colorFilter
                        }
                    }
                }
            }
        }
    }
    // Change the color of title and subtitle.
    setTitleTextColor(color)
    setSubtitleTextColor(color)
    // Change the color of the Overflow Menu icon.
    var drawable: Drawable? = overflowIcon
    if (drawable != null) {
        drawable = DrawableCompat.wrap(drawable)
        DrawableCompat.setTint(drawable.mutate(), color)
        overflowIcon = drawable
    }
    invalidate()
}

fun CollapsingToolbarLayout.changeTitleColor(color: Int) {
    setCollapsedTitleTextColor(color)
    setExpandedTitleColor(color)
    invalidate()
}

@Suppress("DEPRECATION")
fun Activity.setTransparentNavigationBar(applyToStatusBar: Boolean = false, applyWindowInsets: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.surface_selector)
        if (applyToStatusBar) {
            obtainStyledAttributes(intArrayOf(R.attr.colorSurface)).apply {
                window.statusBarColor = getColor(0, Color.GRAY)
                recycle()
            }
        }
        applyWindowInsets.invoke()
    }
}

/**
 * Apply a margin to a view to fix the window inset
 */
fun View.applyWindowInsets(positions: EnumSet<WindowInsetPosition>) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        var consumed = false

        // To fix listener in API 27
        if (view is ViewGroup) {
            view.forEach { child ->
                // Dispatch the insets to the child
                val childResult = ViewCompat.dispatchApplyWindowInsets(child, windowInsets)
                // If the child consumed the insets, record it
                if (childResult.isConsumed) {
                    consumed = true
                }
            }
        }

        val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                or WindowInsetsCompat.Type.displayCutout()
                or WindowInsetsCompat.Type.ime())

        val isRtl = layoutDirection == View.LAYOUT_DIRECTION_RTL

        val wantTopMargins = positions.contains(WindowInsetPosition.TOP_MARGINS)
        val wantBottomMargins = positions.contains(WindowInsetPosition.BOTTOM_MARGINS)
        val wantStartMargins = positions.contains(WindowInsetPosition.START_MARGINS)
        val wantEndMargins = positions.contains(WindowInsetPosition.END_MARGINS)

        if (view.layoutParams is ViewGroup.MarginLayoutParams
                && (wantTopMargins || wantBottomMargins || wantStartMargins || wantEndMargins)) {
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                if (wantTopMargins) {
                    topMargin = insets.top
                }
                if (wantBottomMargins) {
                    bottomMargin = insets.bottom
                }
                if (wantStartMargins) {
                    if (isRtl) {
                        rightMargin = insets.right
                    } else {
                        leftMargin = insets.left
                    }
                }
                if (wantEndMargins) {
                    if (isRtl) {
                        leftMargin = insets.left
                    } else {
                        rightMargin = insets.right
                    }
                }
            }
        }

        val wantTopPadding = positions.contains(WindowInsetPosition.TOP_PADDING)
        val wantBottomPadding = positions.contains(WindowInsetPosition.BOTTOM_PADDING)
        val wantStartPadding = positions.contains(WindowInsetPosition.START_PADDING)
        val wantEndPadding = positions.contains(WindowInsetPosition.END_PADDING)

        if (wantTopPadding || wantBottomPadding || wantStartPadding || wantEndPadding) {
            val topPadding = if (wantTopPadding) insets.top else 0
            val bottomPadding = if (wantBottomPadding) insets.bottom else 0
            var leftPadding = 0
            var rightPadding = 0

            if (wantStartPadding) {
                if (isRtl) {
                    rightPadding = insets.right
                } else {
                    leftPadding = insets.left
                }
            }
            if (wantEndPadding) {
                if (isRtl) {
                    leftPadding = insets.left
                } else {
                    rightPadding = insets.right
                }
            }

            setPadding(leftPadding, topPadding, rightPadding, bottomPadding)
        }

        // If any of the children consumed the insets, return an appropriate value
        if (consumed) WindowInsetsCompat.CONSUMED else windowInsets
    }
}

enum class WindowInsetPosition {
    TOP_MARGINS, BOTTOM_MARGINS, START_MARGINS, END_MARGINS,
    TOP_PADDING, BOTTOM_PADDING, START_PADDING, END_PADDING,
}

/**
 * Display a dialog that asks the user to add an app to the list of privileged apps.
 */
fun Activity.showAppPrivilegedDialog(
    temptingApp: AndroidPrivilegedApp,
    onAccept: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog.Builder(this).apply {
        setTitle(getString(R.string.privileged_apps_ask_title))
        setMessage(
            StringBuilder()
                .append(
                    getString(
                        R.string.privileged_apps_ask_message,
                        temptingApp.toString()
                    )
                )
                .append("\n\n")
                .append(getString(R.string.privileged_apps_explanation))
                .toString()
        )
        setPositiveButton(android.R.string.ok) { _, _ ->
            onAccept()
        }
        setNegativeButton(android.R.string.cancel) { _, _ ->
            onCancel()
        }
        setOnCancelListener {
            onCancel()
        }
        show()
    }
}
