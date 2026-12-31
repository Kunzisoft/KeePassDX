package com.kunzisoft.keepass.view

import android.content.Context
import android.util.AttributeSet
import android.view.Menu
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.graphics.BlendModeColorFilterCompat
import androidx.core.graphics.BlendModeCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import com.google.android.material.navigation.NavigationView
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.model.OpenDatabase
import java.util.UUID

class NavigationDatabaseView @JvmOverloads constructor(context: Context,
                                                       attrs: AttributeSet? = null,
                                                       defStyle: Int = 0)
    : NavigationView(context, attrs, defStyle) {

    private var databaseNavContainerView: View? = null
    private var databaseNavIconView: ImageView? = null
    private var databaseNavModifiedView: ImageView? = null
    private var databaseNavColorView: ImageView? = null
    private var databaseNavNameView: TextView? = null
    private var databaseNavPathView: TextView? = null
    private var databaseNavVersionView: TextView? = null

    init {
        inflateHeaderView(R.layout.nav_header_database)
        databaseNavIconView = databaseNavContainerView?.findViewById(R.id.nav_database_icon)
        databaseNavModifiedView = databaseNavContainerView?.findViewById(R.id.nav_database_modified)
        databaseNavColorView = databaseNavContainerView?.findViewById(R.id.nav_database_color)
        databaseNavNameView = databaseNavContainerView?.findViewById(R.id.nav_database_name)
        databaseNavPathView = databaseNavContainerView?.findViewById(R.id.nav_database_path)
        databaseNavVersionView = databaseNavContainerView?.findViewById(R.id.nav_database_version)
    }

    override fun inflateHeaderView(res: Int): View {
        val headerView = super.inflateHeaderView(res)
        databaseNavContainerView = headerView
        return headerView
    }

    fun setDatabaseName(name: String) {
        databaseNavNameView?.text = name
    }

    fun setDatabasePath(path: String?) {
        if (path != null) {
            databaseNavPathView?.text = path
            databaseNavPathView?.visibility = View.VISIBLE
        } else {
            databaseNavPathView?.visibility = View.GONE
        }
    }

    fun setDatabaseVersion(version: String) {
        databaseNavVersionView?.text = version
    }

    fun setDatabaseModifiedSinceLastLoading(modified: Boolean) {
        databaseNavModifiedView?.isVisible = modified
    }

    fun setDatabaseColor(color: Int?) {
        if (color != null) {
            databaseNavColorView?.drawable?.colorFilter = BlendModeColorFilterCompat
                .createBlendModeColorFilterCompat(color, BlendModeCompat.SRC_IN)
            databaseNavColorView?.visibility = View.VISIBLE
        } else {
            databaseNavColorView?.visibility = View.GONE
        }
    }

    var onDatabaseSelected: ((databaseId: UUID) -> Unit)? = null
    var onDatabaseCloseRequested: ((databaseId: UUID) -> Unit)? = null

    /**
     * Show the list of open databases, hidden if there is only one
     */
    fun setOpenDatabases(
        databases: List<OpenDatabase>,
        currentDatabaseId: UUID?,
        closeAllowed: Boolean
    ) {
        menu.removeGroup(R.id.group_open_databases)
        if (databases.size <= 1)
            return
        databases.forEach { database ->
            val label = database.label
            menu.add(R.id.group_open_databases, Menu.NONE, OPEN_DATABASES_ORDER, label).apply {
                setIcon(R.drawable.ic_database_white_36dp)
                isCheckable = true
                isChecked = database.databaseId == currentDatabaseId
                if (closeAllowed) {
                    actionView = AppCompatImageButton(context).apply {
                        setImageResource(R.drawable.ic_close_white_24dp)
                        ImageViewCompat.setImageTintList(this, itemIconTintList)
                        background = null
                        contentDescription =
                            context.getString(R.string.close_database_name, label)
                        setOnClickListener {
                            onDatabaseCloseRequested?.invoke(database.databaseId)
                        }
                    }
                }
                setOnMenuItemClickListener {
                    onDatabaseSelected?.invoke(database.databaseId)
                    true
                }
            }
        }
    }

    companion object {
        // First elements of the menu
        private const val OPEN_DATABASES_ORDER = 1
    }
}
