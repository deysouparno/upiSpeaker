package com.example.upispeaker.expense.navigation

import kotlinx.serialization.Serializable

/** Type-safe destinations of `:app-expense`. The add sheet stays an overlay, not a route. */
@Serializable
data object ExpenseHomeRoute

@Serializable
data object ExpenseHistoryRoute

@Serializable
data class MonthDetailRoute(val yearMonth: String)

@Serializable
data class CategoryDetailRoute(val yearMonth: String, val categoryName: String)

@Serializable
data object SmsImportRoute

@Serializable
data class AddManualRoute(val direction: String, val editingTransactionId: Long? = null)

@Serializable
data class TransactionInspectorRoute(val transactionId: Long)
