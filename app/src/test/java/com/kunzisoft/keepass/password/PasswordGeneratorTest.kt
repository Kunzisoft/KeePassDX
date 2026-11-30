/*
 * Copyright 2026 Jeremy Jamet / Kunzisoft.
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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for [PasswordGenerator].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PasswordGeneratorTest {

    private lateinit var context: Context
    private lateinit var passwordGenerator: PasswordGenerator

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        passwordGenerator = PasswordGenerator(context.resources)
    }

    @Test
    fun testGenerateSeparatorWithDigitsAndSpaceLengthOne() {
        var digitCount = 0
        var spaceCount = 0
        val iterations = 1000

        repeat(iterations) {
            val result = passwordGenerator.generatePassword(
                length = 1,
                upperCase = false,
                lowerCase = false,
                digits = true,
                minus = false,
                underline = false,
                space = true,
                specials = false,
                brackets = false,
                extended = false,
                considerChars = "",
                ignoreChars = "",
                atLeastOneFromEach = true,
                excludeAmbiguousChar = false
            )
            val char = result[0]
            if (char in '0'..'9') {
                digitCount++
            } else if (char == ' ') {
                spaceCount++
            }
        }

        assertTrue("Digits should appear roughly half the time (got $digitCount / $iterations)", digitCount in 350..650)
        assertTrue("Spaces should appear roughly half the time (got $spaceCount / $iterations)", spaceCount in 350..650)
    }

    @Test
    fun testGenerateSeparatorWithThreeChipsLengthOne() {
        var upperCount = 0
        var digitCount = 0
        var spaceCount = 0
        val iterations = 1200

        repeat(iterations) {
            val result = passwordGenerator.generatePassword(
                length = 1,
                upperCase = true,
                lowerCase = false,
                digits = true,
                minus = false,
                underline = false,
                space = true,
                specials = false,
                brackets = false,
                extended = false,
                considerChars = "",
                ignoreChars = "",
                atLeastOneFromEach = true,
                excludeAmbiguousChar = false
            )
            when (result[0]) {
                in 'A'..'Z' -> upperCount++
                in '0'..'9' -> digitCount++
                ' ' -> spaceCount++
            }
        }

        assertTrue("Uppercase should appear roughly 1/3 of the time (got $upperCount / $iterations)", upperCount in 280..520)
        assertTrue("Digits should appear roughly 1/3 of the time (got $digitCount / $iterations)", digitCount in 280..520)
        assertTrue("Spaces should appear roughly 1/3 of the time (got $spaceCount / $iterations)", spaceCount in 280..520)
    }

    @Test
    fun testGenerateSeparatorWithThreeChipsLengthTwo() {
        val iterations = 600

        repeat(iterations) {
            val result = passwordGenerator.generatePassword(
                length = 2,
                upperCase = true,
                lowerCase = false,
                digits = true,
                minus = false,
                underline = false,
                space = true,
                specials = false,
                brackets = false,
                extended = false,
                considerChars = "",
                ignoreChars = "",
                atLeastOneFromEach = true,
                excludeAmbiguousChar = false
            )

            var hasUpper = false
            var hasDigit = false
            var hasSpace = false
            result.forEach { char ->
                when (char) {
                    in 'A'..'Z' -> hasUpper = true
                    in '0'..'9' -> hasDigit = true
                    ' ' -> hasSpace = true
                }
            }

            val categoryCount = (if (hasUpper) 1 else 0) + (if (hasDigit) 1 else 0) + (if (hasSpace) 1 else 0)
            assertTrue("Length 2 separator should contain characters from 2 distinct categories", categoryCount == 2)
        }
    }

    @Test
    fun testGeneratePasswordGuaranteesMinimums() {
        val iterations = 50

        repeat(iterations) {
            val result = passwordGenerator.generatePassword(
                length = 16,
                upperCase = true,
                lowerCase = true,
                digits = true,
                minus = false,
                underline = false,
                space = true,
                specials = false,
                brackets = false,
                extended = false,
                considerChars = "",
                ignoreChars = "",
                atLeastOneFromEach = true,
                excludeAmbiguousChar = false
            )

            assertTrue("Should contain uppercase", result.any { it in 'A'..'Z' })
            assertTrue("Should contain lowercase", result.any { it in 'a'..'z' })
            assertTrue("Should contain digit", result.any { it in '0'..'9' })
            assertTrue("Should contain space", result.any { it == ' ' })
        }
    }
}
