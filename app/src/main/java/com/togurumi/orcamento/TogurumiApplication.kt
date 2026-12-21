package com.togurumi.orcamento

import android.app.Application
import com.togurumi.orcamento.costing.CostingStore
import com.togurumi.orcamento.library.RecipeDatabase
import com.togurumi.orcamento.library.RecipeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TogurumiApplication : Application() {
    val database: RecipeDatabase by lazy { RecipeDatabase.open(this) }
    val store: RecipeStore by lazy { RecipeStore(this, database) }
    val costing: CostingStore by lazy { CostingStore(database) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { store.cleanUp() } }
    }
}
