package com.myselfmanager.app.meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore

/**
 * A Meal Planner model kept in this store, for the test to clear when it ends: one left running
 * would answer the next test's syncs and notices too.
 */
internal fun ViewModelStore.mealsModel(make: () -> MealsViewModel): MealsViewModel =
    ViewModelProvider(this, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = make() as T
    })[MealsViewModel::class.java]
