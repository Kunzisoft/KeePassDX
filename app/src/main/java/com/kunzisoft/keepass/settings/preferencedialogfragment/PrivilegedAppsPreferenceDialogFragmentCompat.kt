/*
 * Copyright 2025 Jeremy Jamet / Kunzisoft.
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
package com.kunzisoft.keepass.settings.preferencedialogfragment

import android.os.Bundle
import android.view.View
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.credentialprovider.passkey.data.AndroidPrivilegedApp
import com.kunzisoft.keepass.settings.preferencedialogfragment.adapter.ListSelectionItemAdapter
import com.kunzisoft.keepass.settings.preferencedialogfragment.viewmodel.PrivilegedAppsViewModel
import kotlinx.coroutines.launch

class PrivilegedAppsPreferenceDialogFragmentCompat
    : InputPreferenceDialogFragmentCompat() {

    private var mAdapter = ListSelectionItemAdapter<AndroidPrivilegedApp>()
    private val privilegedAppsViewModel : PrivilegedAppsViewModel by activityViewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                privilegedAppsViewModel.retrievePrivilegedAppsToSelect()

                privilegedAppsViewModel.uiState.collect { uiState ->
                    when(uiState) {
                        is PrivilegedAppsViewModel.UiState.Loading -> {}
                        is PrivilegedAppsViewModel.UiState.OnPrivilegedAppsToSelectRetrieved -> {
                            mAdapter.apply {
                                setItems(uiState.privilegedApps)
                                selectedItems = uiState.selected.toMutableList()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onBindDialogView(view: View) {
        super.onBindDialogView(view)
        setExplanationText(R.string.privileged_apps_explanation)
        view.findViewById<RecyclerView>(R.id.pref_dialog_list).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = mAdapter
        }
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (positiveResult) {
            privilegedAppsViewModel.saveSelectedPrivilegedApp(mAdapter.selectedItems)
        }
    }

    companion object {

        fun newInstance(key: String): PrivilegedAppsPreferenceDialogFragmentCompat {
            val fragment = PrivilegedAppsPreferenceDialogFragmentCompat()
            val bundle = Bundle(1)
            bundle.putString(ARG_KEY, key)
            fragment.arguments = bundle

            return fragment
        }
    }
}
