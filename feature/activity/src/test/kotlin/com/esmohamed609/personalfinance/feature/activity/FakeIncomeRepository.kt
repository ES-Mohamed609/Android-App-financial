package com.esmohamed609.personalfinance.feature.activity

import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [IncomeRepository] seeded with the built-in categories, like the real database. */
class FakeIncomeRepository(private val accounts: AccountRepository) : IncomeRepository {
    private val incomes = MutableStateFlow<List<Income>>(emptyList())
    private val categories = MutableStateFlow(
        DefaultIncomeCategory.entries.mapIndexed { index, key ->
            IncomeCategory(id = index + 1L, name = key.defaultName, defaultKey = key)
        },
    )
    private var nextIncomeId = 1L
    private var nextCategoryId = 100L

    val all: List<Income> get() = incomes.value

    fun categoryId(key: DefaultIncomeCategory) = categories.value.first { it.defaultKey == key }.id

    override fun observeIncomeDetails(): Flow<List<IncomeDetails>> =
        combine(incomes, categories) { list, cats ->
            list.map { income ->
                val account = accounts.getAccount(income.accountId)!!
                IncomeDetails(income, cats.first { it.id == income.categoryId }, account.name, account.isActive)
            }.sortedWith(compareByDescending<IncomeDetails> { it.income.date }.thenByDescending { it.income.createdAt })
        }

    override fun observeCategories(): Flow<List<IncomeCategory>> = categories.map { it }

    override suspend fun getIncome(id: Long) = incomes.value.firstOrNull { it.id == id }

    override suspend fun createIncome(income: Income): Long {
        val id = nextIncomeId++
        incomes.update { it + income.copy(id = id) }
        return id
    }

    override suspend fun updateIncome(income: Income): Boolean {
        if (getIncome(income.id) == null) return false
        incomes.update { list -> list.map { if (it.id == income.id) income else it } }
        return true
    }

    override suspend fun deleteIncome(id: Long): Boolean {
        val before = incomes.value.size
        incomes.update { list -> list.filterNot { it.id == id } }
        return incomes.value.size < before
    }

    override suspend fun restoreIncome(income: Income): Boolean {
        if (getIncome(income.id) != null) return false
        incomes.update { it + income }
        return true
    }

    override suspend fun countForAccount(accountId: Long) = incomes.value.count { it.accountId == accountId }

    override suspend fun countForCategory(categoryId: Long) = incomes.value.count { it.categoryId == categoryId }

    override suspend fun getCategory(id: Long) = categories.value.firstOrNull { it.id == id }

    override suspend fun getCategories() = categories.value

    override suspend fun createCategory(name: String): Long {
        val id = nextCategoryId++
        categories.update { it + IncomeCategory(id, name, null) }
        return id
    }

    override suspend fun updateCategory(category: IncomeCategory): Boolean {
        categories.update { list -> list.map { if (it.id == category.id) category else it } }
        return true
    }

    override suspend fun deleteCategory(id: Long): Boolean {
        val before = categories.value.size
        categories.update { list -> list.filterNot { it.id == id } }
        return categories.value.size < before
    }
}
