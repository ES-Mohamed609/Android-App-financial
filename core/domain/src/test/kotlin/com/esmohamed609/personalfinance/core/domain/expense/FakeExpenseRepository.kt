package com.esmohamed609.personalfinance.core.domain.expense

import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** In-memory [ExpenseRepository] seeded with the built-in categories. */
class FakeExpenseRepository(private val accounts: FakeAccountRepository) : ExpenseRepository {
    private val expenses = MutableStateFlow<List<Expense>>(emptyList())
    private val categories = MutableStateFlow(
        DefaultExpenseCategory.entries.mapIndexed { index, key -> ExpenseCategory(index + 1L, key.defaultName, key) },
    )
    private var nextId = 1L
    private var nextCategoryId = 100L

    val all: List<Expense> get() = expenses.value

    fun categoryId(key: DefaultExpenseCategory): Long = categories.value.first { it.defaultKey == key }.id

    override fun observeExpenseDetails(): Flow<List<ExpenseDetails>> =
        combine(expenses, categories) { list, cats ->
            list.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }).map { expense ->
                val account = accounts.all.first { it.id == expense.accountId }
                ExpenseDetails(expense, cats.first { it.id == expense.categoryId }, account.name, account.isActive)
            }
        }

    override fun observeCategories(): Flow<List<ExpenseCategory>> = categories

    override suspend fun getExpense(id: Long): Expense? = expenses.value.firstOrNull { it.id == id }

    override suspend fun createExpense(expense: Expense): Long {
        val id = nextId++
        expenses.update { it + expense.copy(id = id) }
        return id
    }

    override suspend fun updateExpense(expense: Expense): Boolean {
        if (getExpense(expense.id) == null) return false
        expenses.update { list -> list.map { if (it.id == expense.id) expense else it } }
        return true
    }

    override suspend fun deleteExpense(id: Long): Boolean {
        val before = expenses.value.size
        expenses.update { list -> list.filterNot { it.id == id } }
        return expenses.value.size < before
    }

    override suspend fun restoreExpense(expense: Expense): Boolean {
        if (getExpense(expense.id) != null) return false
        expenses.update { it + expense }
        return true
    }

    override suspend fun countForAccount(accountId: Long): Int = expenses.value.count { it.accountId == accountId }

    override suspend fun countForCategory(categoryId: Long): Int = expenses.value.count { it.categoryId == categoryId }

    override suspend fun receiptUris(): Set<String> = expenses.value.mapNotNull { it.receiptUri }.toSet()

    override suspend fun getCategory(id: Long): ExpenseCategory? = categories.value.firstOrNull { it.id == id }

    override suspend fun getCategories(): List<ExpenseCategory> = categories.value

    override suspend fun createCategory(name: String): Long {
        val id = nextCategoryId++
        categories.update { it + ExpenseCategory(id, name, null) }
        return id
    }

    override suspend fun updateCategory(category: ExpenseCategory): Boolean {
        if (getCategory(category.id) == null) return false
        categories.update { list -> list.map { if (it.id == category.id) category else it } }
        return true
    }

    override suspend fun deleteCategory(id: Long): Boolean {
        if (countForCategory(id) > 0) return false
        val before = categories.value.size
        categories.update { list -> list.filterNot { it.id == id } }
        return categories.value.size < before
    }
}
