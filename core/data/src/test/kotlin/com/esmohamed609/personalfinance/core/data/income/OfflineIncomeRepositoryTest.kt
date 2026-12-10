package com.esmohamed609.personalfinance.core.data.income

import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Income use cases and account balances against a real (in-memory) Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineIncomeRepositoryTest {

    private lateinit var database: FinanceDatabase
    private lateinit var incomeRepository: OfflineIncomeRepository
    private lateinit var accountRepository: OfflineAccountRepository
    private lateinit var income: IncomeUseCases
    private lateinit var accounts: AccountUseCases
    private var now = Instant.parse("2026-12-10T12:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)

    @Before
    fun setUp() {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        incomeRepository = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
        accountRepository = OfflineAccountRepository(database.accountDao())
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(IncomeAccountHistorySource(incomeRepository))),
            timeProvider = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun account(name: String, opening: Long = 0, currency: String = "EGP") =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = currency, openingBalance = opening)) as SaveAccountResult.Saved).id

    private suspend fun category(key: DefaultIncomeCategory) =
        incomeRepository.getCategories().first { it.defaultKey == key }.id

    private suspend fun save(draft: IncomeDraft) = (income.saveIncome(draft) as SaveIncomeResult.Saved).id

    private suspend fun balanceOf(accountId: Long) =
        accounts.observeOverview().first().let { it.activeAccounts + it.archivedAccounts }
            .first { it.account.id == accountId }.currentBalance

    @Test
    fun builtInCategoriesAreSeededOnceInOrder() = runTest {
        val categories = incomeRepository.getCategories()

        assertEquals(DefaultIncomeCategory.entries.toList(), categories.map { it.defaultKey })
        assertEquals(
            listOf("Salary", "Freelancing", "Teaching", "Projects", "Gifts", "Other Income"),
            categories.map { it.name },
        )
        // Re-running the seed on the next open must not duplicate anything.
        FinanceDatabase.SeedCallback.onOpen(database.openHelper.writableDatabase)
        assertEquals(6, incomeRepository.getCategories().size)
    }

    @Test
    fun roundTripsEveryIncomeField() = runTest {
        val wallet = account("Wallet")
        val gifts = category(DefaultIncomeCategory.GIFTS)

        val id = save(IncomeDraft(null, "1,250.05", wallet, gifts, LocalDate.of(2026, 12, 3), "Eid gift", "From uncle\nCash"))

        val stored = incomeRepository.getIncome(id)!!
        assertEquals(1_250_05L, stored.amount)
        assertEquals("EGP", stored.currencyCode)
        assertEquals(wallet, stored.accountId)
        assertEquals(gifts, stored.categoryId)
        assertEquals(LocalDate.of(2026, 12, 3), stored.date)
        assertEquals("Eid gift", stored.description)
        assertEquals("From uncle\nCash", stored.notes)
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)

        val details = income.observeIncome(MutableStateFlow(IncomeFilter())).first().items.single()
        assertEquals("Gifts", details.category.name)
        assertEquals("Wallet", details.accountName)
        assertTrue(details.accountIsActive)
    }

    @Test
    fun balancesAddIncomeExactly() = runTest {
        val wallet = account("Wallet", opening = 100_10)
        val salary = category(DefaultIncomeCategory.SALARY)

        save(IncomeDraft(null, "0.10", wallet, salary, today))
        save(IncomeDraft(null, "0.20", wallet, salary, today))
        save(IncomeDraft(null, "15000", wallet, salary, today))

        assertEquals(100_10L + 10L + 20L + 15_000_00L, balanceOf(wallet))
        assertEquals(15_100_40L, accounts.observeOverview().first().totals.single().amount)
    }

    @Test
    fun editingMovesMoneyBetweenAccounts() = runTest {
        val wallet = account("Wallet", opening = 50_00)
        val bank = account("Bank", opening = 1_000_00)
        val salary = category(DefaultIncomeCategory.SALARY)
        val id = save(IncomeDraft(null, "200", wallet, salary, today))
        assertEquals(250_00L, balanceOf(wallet))

        now = Instant.parse("2026-12-11T08:00:00Z")
        save(IncomeDraft(id, "199.99", bank, salary, today))

        assertEquals(50_00L, balanceOf(wallet))
        assertEquals(1_199_99L, balanceOf(bank))
        val edited = incomeRepository.getIncome(id)!!
        assertEquals(Instant.parse("2026-12-10T12:00:00Z"), edited.createdAt)
        assertEquals(now, edited.updatedAt)
    }

    @Test
    fun deletingRemovesTheAmountAndUndoPutsItBack() = runTest {
        val wallet = account("Wallet", opening = 10_00)
        val salary = category(DefaultIncomeCategory.SALARY)
        val keep = save(IncomeDraft(null, "5", wallet, salary, today))
        val id = save(IncomeDraft(null, "40", wallet, salary, today, "Bonus"))
        val original = incomeRepository.getIncome(id)!!
        assertEquals(55_00L, balanceOf(wallet))

        val deleted = income.deleteIncome(id)!!
        assertNull(incomeRepository.getIncome(id))
        assertEquals(15_00L, balanceOf(wallet))
        assertNotNull(incomeRepository.getIncome(keep))

        assertTrue(income.restoreIncome(deleted))
        assertEquals(original, incomeRepository.getIncome(id))
        assertEquals(55_00L, balanceOf(wallet))
    }

    @Test
    fun archivedAccountsKeepTheirIncomeAndBalance() = runTest {
        val wallet = account("Wallet")
        save(IncomeDraft(null, "75", wallet, category(DefaultIncomeCategory.TEACHING), today))

        assertEquals(DeleteAccountResult.HasHistory, accounts.deleteAccount(wallet))
        assertTrue(accounts.archiveAccount(wallet))

        val overview = accounts.observeOverview().first()
        assertEquals(75_00L, overview.archivedAccounts.single().currentBalance)
        val listed = income.observeIncome(MutableStateFlow(IncomeFilter())).first().items.single()
        assertFalse(listed.accountIsActive)
    }

    @Test
    fun databaseRefusesToDeleteAnAccountThatHasIncome() = runTest {
        val wallet = account("Wallet")
        save(IncomeDraft(null, "1", wallet, category(DefaultIncomeCategory.SALARY), today))

        try {
            database.accountDao().delete(wallet)
            fail("The foreign key should block deleting an account with income")
        } catch (expected: SQLiteConstraintException) {
            assertNotNull(accountRepository.getAccount(wallet))
        }
    }

    @Test
    fun customCategoryInUseIsArchivedNotDeleted() = runTest {
        val wallet = account("Wallet")
        val custom = (income.saveCategory("Tutoring") as SaveCategoryResult.Saved).id
        save(IncomeDraft(null, "120", wallet, custom, today))

        assertEquals(RemoveCategoryResult.Archived, income.removeCategory(custom))

        val stored = incomeRepository.getCategory(custom)!!
        assertTrue(stored.isArchived)
        val listed = income.observeIncome(MutableStateFlow(IncomeFilter(categoryIds = setOf(custom)))).first()
        assertEquals(120_00L, listed.summary.primaryTotal)
        assertFalse(incomeRepository.deleteCategory(custom))
    }

    @Test
    fun filtersAndSearchRunOnStoredData() = runTest {
        val wallet = account("Wallet")
        val bank = account("CIB")
        val salary = category(DefaultIncomeCategory.SALARY)
        val projects = category(DefaultIncomeCategory.PROJECTS)
        save(IncomeDraft(null, "20000", bank, salary, LocalDate.of(2026, 12, 1), "December payroll"))
        save(IncomeDraft(null, "3500", wallet, projects, LocalDate.of(2026, 11, 20), "Website", "Client: Nile Bakery"))
        save(IncomeDraft(null, "19000", bank, salary, LocalDate.of(2026, 11, 1), "November payroll"))
        val filter = MutableStateFlow(IncomeFilter(query = "bakery"))

        assertEquals(listOf("Website"), income.observeIncome(filter).first().items.map { it.income.description })

        filter.value = IncomeFilter(accountIds = setOf(bank), categoryIds = setOf(salary))
        val bankSalary = income.observeIncome(filter).first()
        assertEquals(listOf("December payroll", "November payroll"), bankSalary.items.map { it.income.description })
        assertEquals(39_000_00L, bankSalary.summary.primaryTotal)
        assertEquals(19_500_00L, bankSalary.summary.averageMinor)
        assertEquals(20_000_00L, bankSalary.summary.thisMonth)
        assertEquals(22_500_00L, bankSalary.summary.lastMonth)
    }
}
