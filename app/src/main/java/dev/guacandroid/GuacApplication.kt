package dev.guacandroid

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** Account lifetime is the app process, not an Activity/window. No token is saved to disk. */
class GuacApplication : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    val account: AppModel
        get() = ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(this))[AppModel::class.java]
}
