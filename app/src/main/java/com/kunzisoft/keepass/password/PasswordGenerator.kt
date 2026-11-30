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
package com.kunzisoft.keepass.password

import android.content.res.Resources
import android.graphics.Color
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import com.kunzisoft.keepass.R
import java.security.SecureRandom
import java.util.Random

class PasswordGenerator(private val resources: Resources) {

    @Throws(IllegalArgumentException::class)
    fun generatePassword(
        length: Int,
        upperCase: Boolean,
        lowerCase: Boolean,
        digits: Boolean,
        minus: Boolean,
        underline: Boolean,
        space: Boolean,
        specials: Boolean,
        brackets: Boolean,
        extended: Boolean,
        considerChars: String,
        ignoreChars: String,
        atLeastOneFromEach: Boolean,
        excludeAmbiguousChar: Boolean
    ): CharArray {
        // Desired password length is 0 or less
        if (length <= 0) {
            throw IllegalArgumentException(resources.getString(R.string.error_wrong_length))
        }

        // No option has been checked
        if (!upperCase
            && !lowerCase
            && !digits
            && !minus
            && !underline
            && !space
            && !specials
            && !brackets
            && !extended
            && considerChars.isEmpty()) {
            throw IllegalArgumentException(resources.getString(R.string.error_pass_gen_type))
        }

        // Filter builder
        val passwordFilters = PasswordFilters().apply {
            this.length = length
            this.ignoreChars = ignoreChars
            if (excludeAmbiguousChar)
                this.ignoreChars += AMBIGUOUS_CHARS
            if (upperCase) {
                addFilter(
                    UPPERCASE_CHARS,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (lowerCase) {
                addFilter(
                    LOWERCASE_CHARS,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (digits) {
                addFilter(
                    DIGIT_CHARS,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (minus) {
                addFilter(
                    MINUS_CHAR,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (underline) {
                addFilter(
                    UNDERLINE_CHAR,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (space) {
                addFilter(
                    SPACE_CHAR,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (specials) {
                addFilter(
                    SPECIAL_CHARS,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (brackets) {
                addFilter(
                    BRACKET_CHARS,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (extended) {
                addFilter(
                    extendedChars(),
                    if (atLeastOneFromEach) 1 else 0
                )
            }
            if (considerChars.isNotEmpty()) {
                addFilter(
                    considerChars,
                    if (atLeastOneFromEach) 1 else 0
                )
            }
        }

        val random = SecureRandom()
        if (atLeastOneFromEach) {
            val activeNeededFilters = passwordFilters.filters.filter { filter ->
                filter.minCharsNeeded > 0 && filter.getUsableChars(passwordFilters.ignoreChars).isNotEmpty()
            }
            if (activeNeededFilters.size > length) {
                val selectedFilters = activeNeededFilters.shuffled(random).take(length).toSet()
                activeNeededFilters.forEach { filter ->
                    if (filter !in selectedFilters) {
                        filter.minCharsNeeded = 0
                    }
                }
            }
        }

        return generateRandomCharArray(random, passwordFilters)
    }

    private fun generateRandomCharArray(
        random: Random,
        passwordFilters: PasswordFilters
    ): CharArray {
        val randomCharArray = CharArray(passwordFilters.length)
        val positions = (0 until passwordFilters.length).toMutableList()

        // Allocate appropriate memory for the password.
        var requiredCharactersLeft = passwordFilters.getRequiredCharactersLeft()

        // Build the password.
        for (i in 0 until passwordFilters.length) {
            val needingFilters = if (requiredCharactersLeft >= passwordFilters.length - i) {
                passwordFilters.filters.filter { filter ->
                    filter.minCharsNeeded > 0 && filter.getUsableChars(passwordFilters.ignoreChars).isNotEmpty()
                }
            } else {
                emptyList()
            }

            val nextChar: Char
            if (needingFilters.isNotEmpty()) {
                val chosenFilter = needingFilters[random.nextInt(needingFilters.size)]
                val usableChars = chosenFilter.getUsableChars(passwordFilters.ignoreChars)
                nextChar = usableChars[random.nextInt(usableChars.length)]

                chosenFilter.minCharsNeeded--
                requiredCharactersLeft--
            } else {
                val selectableChars = passwordFilters.getSelectableChars()
                if (selectableChars.isEmpty()) {
                    throw IllegalArgumentException(resources.getString(R.string.error_pass_gen_type))
                }
                nextChar = selectableChars[random.nextInt(selectableChars.length)]

                passwordFilters.getFilterThatContainsChar(nextChar)?.let { filter ->
                    if (filter.minCharsNeeded > 0) {
                        filter.minCharsNeeded--
                        requiredCharactersLeft--
                    }
                }
            }

            // Put at random position
            val posIndex = random.nextInt(positions.size)
            val randomStringIndex = positions.removeAt(posIndex)
            randomCharArray[randomStringIndex] = nextChar
        }
        return randomCharArray
    }

    private data class Filter(
        var chars: String,
        var minCharsNeeded: Int
    ) {
        fun getUsableChars(ignoreChars: String): String {
            var result = chars
            ignoreChars.forEach { char ->
                result = result.replace(char.toString(), "")
            }
            return result
        }
    }

    private class PasswordFilters {
        var length: Int = 0
        var ignoreChars = ""
        val filters = mutableListOf<Filter>()

        fun addFilter(
            chars: String,
            minCharsNeeded: Int
        ) {
            filters.add(Filter(chars, minCharsNeeded))
        }

        fun getRequiredCharactersLeft(): Int {
            var charsRequired = 0
            filters.forEach { filter ->
                charsRequired += filter.minCharsNeeded
            }
            return charsRequired
        }

        fun getSelectableChars(): String {
            val stringBuilder = StringBuilder()
            filters.forEach { filter ->
                stringBuilder.append(filter.getUsableChars(ignoreChars))
            }
            return stringBuilder.toString()
        }

        fun getFilterThatContainsChar(char: Char): Filter? {
            return filters.find { filter ->
                filter.getUsableChars(ignoreChars).contains(char)
            }
        }
    }

    companion object {
        private const val UPPERCASE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private const val LOWERCASE_CHARS = "abcdefghijklmnopqrstuvwxyz"
        private const val DIGIT_CHARS = "0123456789"
        private const val MINUS_CHAR = "-"
        private const val UNDERLINE_CHAR = "_"
        private const val SPACE_CHAR = " "
        private const val SPECIAL_CHARS = "&/,^@.#:%\\='$!?*`;+\"|~"
        private const val BRACKET_CHARS = "[]{}()<>"
        private const val AMBIGUOUS_CHARS = "iI|lLoO01"

        // From KeePassXC code https://github.com/keepassxreboot/keepassxc/pull/538
        private fun extendedChars(): String {
            val charSet = StringBuilder()
            // [U+0080, U+009F] are C1 control characters,
            // U+00A0 is non-breaking space
            run {
                var ch = '\u00A1'
                while (ch <= '\u00AC') {
                    charSet.append(ch)
                    ++ch
                }
            }
            // U+00AD is soft hyphen (format character)
            var ch = '\u00AE'
            while (ch < '\u00FF') {
                charSet.append(ch)
                ++ch
            }
            charSet.append('\u00FF')
            return charSet.toString()
        }

        fun colorizedPassword(editable: Editable?) {
            editable.toString().forEachIndexed { index, char ->
                colorFromChar(char)?.let { color ->
                    editable?.setSpan(
                        ForegroundColorSpan(color),
                        index,
                        index + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }

        fun getColorizedPassword(password: CharArray): Spannable {
            val spannableStringBuilder = SpannableStringBuilder()
            password.forEach { char ->
                val color = colorFromChar(char)
                val start = spannableStringBuilder.length
                spannableStringBuilder.append(char)
                if (color != null) {
                    spannableStringBuilder.setSpan(
                        ForegroundColorSpan(color),
                        start,
                        start + 1,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
            return spannableStringBuilder
        }

        private fun colorFromChar(char: Char): Int? {
            return when {
                DIGIT_CHARS.contains(char) -> {
                    // RED
                    Color.rgb(246, 79, 62)
                }
                SPECIAL_CHARS.contains(char) -> {
                    // Blue
                    Color.rgb(39, 166, 228)
                }
                MINUS_CHAR.contains(char)||
                        UNDERLINE_CHAR.contains(char)||
                        BRACKET_CHARS.contains(char) -> {
                    // Purple
                    Color.rgb(185, 38, 209)
                }
                extendedChars().contains(char) -> {
                    // Green
                    Color.rgb(44, 181, 50)
                }
                else -> {
                    null
                }
            }
        }
    }
}
