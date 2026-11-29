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
package com.kunzisoft.keepass.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalDatabaseReloadStateTest {
    @Test fun cleanExternalChangeIsClaimedOnce() {
        val state = ExternalDatabaseReloadState()
        assertFalse(state.tryClaim())
        state.markExternalChange()
        assertTrue(state.tryClaim())
        assertTrue(state.canPerformClaimedReload())
        assertFalse(state.tryClaim())
        state.clear()
        assertFalse(state.canPerformClaimedReload())
    }

    @Test fun localEditsPreventAutomaticReload() {
        val state = ExternalDatabaseReloadState()
        state.markLocalChange()
        state.markExternalChange()
        assertFalse(state.tryClaim())
        state.clear()
        state.markExternalChange()
        assertTrue(state.tryClaim())
        state.markLocalChange()
        assertFalse(state.canPerformClaimedReload())
    }

    @Test fun aNewExternalVersionCanBeRetried() {
        val state = ExternalDatabaseReloadState()
        state.markExternalChange()
        assertTrue(state.tryClaim())
        assertFalse(state.tryClaim())
        state.markExternalChange()
        assertTrue(state.tryClaim())
    }
}
