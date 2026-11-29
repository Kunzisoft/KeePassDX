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

/**
 * Keep external staleness separate from local unsaved edits.
 * A version is claimed only once, preventing repeated reloads after an error.
 */
internal class ExternalDatabaseReloadState {
    private var localDirty = false
    private var externalPending = false
    private var claimed = false

    @Synchronized fun markLocalChange() {
        localDirty = true
    }

    @Synchronized fun markExternalChange() {
        externalPending = true
        claimed = false
    }

    @Synchronized fun canClaim(): Boolean =
        externalPending && !localDirty && !claimed

    @Synchronized fun tryClaim(): Boolean {
        if (!canClaim()) return false
        claimed = true
        return true
    }

    @Synchronized fun canPerformClaimedReload(): Boolean =
        externalPending && !localDirty && claimed

    @Synchronized fun clear() {
        localDirty = false
        externalPending = false
        claimed = false
    }
}
