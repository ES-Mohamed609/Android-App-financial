package com.esmohamed609.personalfinance.core.domain.expense

import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import kotlinx.coroutines.flow.Flow

/** Local source of truth for expenses and expense categories. */
interface ExpenseRepository {
    /** Every expense with its category and account, newest date first. */
    fun observeExpenseDetails(): Flow<List<ExpenseDetails>>

    /** Every category, archived included: built-in ones first, then the user's in creation order. */
    fun observeCategories(): Flow<List<ExpenseCategory>>

    suspend fun getExpense(id: Long): Expense?

    /** Inserts [expense] ignoring its id, and returns the new id. */
    suspend fun createExpense(expense: Expense): Long

    suspend fun updateExpense(expense: Expense): Boolean

    suspend fun deleteExpense(id: Long): Boolean

    /** Puts a deleted expense back with its original id and timestamps. */
    suspend fun restoreExpense(expense: Expense): Boolean

    suspend fun countForAccount(accountId: Long): Int

    suspend fun countForCategory(categoryId: Long): Int

    /** Receipt URIs still referenced by an expense. */
    suspend fun receiptUris(): Set<String>

    suspend fun getCategory(id: Long): ExpenseCategory?

    suspend fun getCategories(): List<ExpenseCategory>

    suspend fun createCategory(name: String): Long

    suspend fun updateCategory(category: ExpenseCategory): Boolean

    suspend fun deleteCategory(id: Long): Boolean
}

/**
 * Keeps private copies of receipt images. Copying means a receipt survives the user deleting the
 * original photo, and the app never needs long-lived permission to the gallery.
 */
interface ReceiptStore {
    /** Copies the image at [sourceUri] into app storage and returns the copy's URI, or null on failure. */
    suspend fun import(sourceUri: String): String?

    /** Removes stored receipts that are not in [keep]. Returns how many were removed. */
    suspend fun prune(keep: Set<String>): Int
}
