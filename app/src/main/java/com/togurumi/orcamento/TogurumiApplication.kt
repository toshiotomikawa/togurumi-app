package com.togurumi.orcamento

import android.app.Application
import com.togurumi.orcamento.library.RecipeDatabase

class TogurumiApplication : Application() {
    val database: RecipeDatabase by lazy { RecipeDatabase.open(this) }
}
