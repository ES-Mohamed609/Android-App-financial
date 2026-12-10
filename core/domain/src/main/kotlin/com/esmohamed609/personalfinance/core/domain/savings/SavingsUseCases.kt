package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest
import com.esmohamed609.personalfinance.core.domain.transfer.TransferResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoalProgress
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Savings use cases, grouped for manual dependency wiring. */
class SavingsUseCases(
    val observeOverview: ObserveSavingsOverviewUseCase,
    val observeGoalDetails: ObserveGoalDetailsUseCase,
    val saveGoal: SaveGoalUseCase,
    val moveMoney: MoveSavingsUseCase,
    val archiveGoal: ArchiveGoalUseCase,
    val restoreGoal: RestoreGoalUseCase,
    val deleteGoal: DeleteGoalUseCase,
    val clock: SavingsClock,
) {
    companion object {
        fun create(
            savingsRepository: SavingsRepository,
            accountRepository: AccountRepository,
            transferEngine: TransferEngine,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ): SavingsUseCases {
            val clock = SavingsClock(timeProvider, zone)
            return SavingsUseCases(
                observeOverview = ObserveSavingsOverviewUseCase(savingsRepository, clock),
                observeGoalDetails = ObserveGoalDetailsUseCase(savingsRepository, clock),
                saveGoal = SaveGoalUseCase(savingsRepository, clock),
                moveMoney = MoveSavingsUseCase(savingsRepository, accountRepository, transferEngine, clock),
                archiveGoal = ArchiveGoalUseCase(savingsRepository, clock),
                restoreGoal = RestoreGoalUseCase(savingsRepository, clock),
                deleteGoal = DeleteGoalUseCase(savingsRepository),
                clock = clock,
            )
        }
    }
}

/** The current instant and the user's current calendar day. */
class SavingsClock(private val timeProvider: TimeProvider, private val zone: () -> ZoneId) {
    fun now(): Instant = timeProvider.now()

    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()
}

/**
 * Brings a stored goal in line with its balance before display. The stored status is updated after
 * every movement; this only guards against a status write that never happened.
 */
private fun SavingsGoalWithBalance.settled(clock: SavingsClock): SavingsGoal =
    SavingsCalculator.settle(goal, balance, goal.completedAt ?: clock.now())

/** Goals grouped by status with progress and per-currency totals. */
class ObserveSavingsOverviewUseCase(
    private val repository: SavingsRepository,
    private val clock: SavingsClock,
) {
    operator fun invoke(): Flow<SavingsOverview> = repository.observeGoals().map { goals ->
        val today = clock.today()
        SavingsCalculator.overview(goals.map { SavingsCalculator.progress(it.settled(clock), it.balance, today) })
    }
}

/** One goal with its progress and full deposit and withdrawal history. */
data class SavingsGoalDetails(
    val progress: SavingsGoalProgress,
    /** Newest first. */
    val movements: List<SavingsMovement>,
) {
    val totalDeposited: Long get() =
        movements.filter { it.type == SavingsMovementType.DEPOSIT }.fold(0L) { a, m -> Math.addExact(a, m.amount) }
    val totalWithdrawn: Long get() =
        movements.filter { it.type == SavingsMovementType.WITHDRAWAL }.fold(0L) { a, m -> Math.addExact(a, m.amount) }
}

class ObserveGoalDetailsUseCase(
    private val repository: SavingsRepository,
    private val clock: SavingsClock,
) {
    /** Emits null once the goal no longer exists (for example after it was deleted). */
    operator fun invoke(goalId: Long): Flow<SavingsGoalDetails?> =
        combine(repository.observeGoals(), repository.observeMovements(goalId)) { goals, movements ->
            val item = goals.firstOrNull { it.goal.id == goalId } ?: return@combine null
            SavingsGoalDetails(
                progress = SavingsCalculator.progress(item.settled(clock), item.balance, clock.today()),
                movements = movements,
            )
        }
}

enum class SavingsValidationError {
    NAME_BLANK,
    NAME_TOO_LONG,
    NAME_DUPLICATE,
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_TOO_MANY_DECIMALS,
    UNSUPPORTED_CURRENCY,

    /** The currency can't change once money has moved, because the history is in the old one. */
    CURRENCY_LOCKED,
    START_DATE_IN_FUTURE,
    TARGET_DATE_BEFORE_START,
}

/** Parses a positive amount in [currencyCode]'s minor units, or returns the reason it is invalid. */
internal object SavingsAmount {
    /** Largest single amount in major units, far below any risk of `Long` overflow in sums. */
    private val MaxMajorUnits = BigDecimal("1000000000")

    sealed interface Result {
        data class Valid(val minorUnits: Long) : Result
        data class Invalid(val error: SavingsValidationError) : Result
    }

    fun parse(text: String, currencyCode: String): Result {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return Result.Invalid(SavingsValidationError.AMOUNT_BLANK)
        val number = cleaned.toBigDecimalOrNull()?.takeIf { cleaned.matches(Regex("""-?\d*\.?\d*""")) }
            ?: return Result.Invalid(SavingsValidationError.AMOUNT_INVALID)
        if (number.signum() <= 0) return Result.Invalid(SavingsValidationError.AMOUNT_NOT_POSITIVE)
        if (number > MaxMajorUnits) return Result.Invalid(SavingsValidationError.AMOUNT_TOO_LARGE)
        if (number.stripTrailingZeros().scale() > SupportedCurrencies.fractionDigits(currencyCode)) {
            return Result.Invalid(SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS)
        }
        val minor = Money.parse(cleaned, currencyCode) ?: return Result.Invalid(SavingsValidationError.AMOUNT_INVALID)
        return Result.Valid(minor)
    }
}

/** What the user entered in the goal form. [id] is null for a new goal. */
data class GoalDraft(
    val id: Long? = null,
    val name: String,
    val targetAmountText: String,
    val currencyCode: String = SupportedCurrencies.DEFAULT,
    val startDate: LocalDate,
    val targetDate: LocalDate? = null,
    val icon: GoalIcon = GoalIcon.SAVINGS,
    val color: AccountColor = AccountColor.EMERALD,
)

sealed interface SaveGoalResult {
    data class Saved(val id: Long, val justCompleted: Boolean = false) : SaveGoalResult
    data class Invalid(val errors: Set<SavingsValidationError>) : SaveGoalResult
    data object NotFound : SaveGoalResult
}

/** Creates a goal with its fund account, or edits one, after validating every field. */
class SaveGoalUseCase(
    private val repository: SavingsRepository,
    private val clock: SavingsClock,
) {
    suspend operator fun invoke(draft: GoalDraft): SaveGoalResult {
        val existing = draft.id?.let { repository.getGoal(it) ?: return SaveGoalResult.NotFound }
        val name = draft.name.trim().replace(Regex("\\s+"), " ")
        val errors = mutableSetOf<SavingsValidationError>()

        when {
            name.isEmpty() -> errors += SavingsValidationError.NAME_BLANK
            name.length > MAX_NAME_LENGTH -> errors += SavingsValidationError.NAME_TOO_LONG
            repository.getGoals().any {
                it.id != draft.id && it.status != GoalStatus.ARCHIVED && it.name.equals(name, ignoreCase = true)
            } -> errors += SavingsValidationError.NAME_DUPLICATE
        }

        val currencySupported = SupportedCurrencies.isSupported(draft.currencyCode)
        if (!currencySupported) errors += SavingsValidationError.UNSUPPORTED_CURRENCY
        if (existing != null && existing.currencyCode != draft.currencyCode && repository.movementCount(existing.id) > 0) {
            errors += SavingsValidationError.CURRENCY_LOCKED
        }

        val amount = SavingsAmount.parse(
            draft.targetAmountText,
            if (currencySupported) draft.currencyCode else SupportedCurrencies.DEFAULT,
        )
        if (amount is SavingsAmount.Result.Invalid) errors += amount.error

        if (draft.startDate.isAfter(clock.today())) errors += SavingsValidationError.START_DATE_IN_FUTURE
        if (draft.targetDate != null && draft.targetDate.isBefore(draft.startDate)) {
            errors += SavingsValidationError.TARGET_DATE_BEFORE_START
        }
        if (errors.isNotEmpty() || amount !is SavingsAmount.Result.Valid) return SaveGoalResult.Invalid(errors)

        val now = clock.now()
        if (existing == null) {
            val goal = SavingsGoal(
                id = 0,
                fundAccountId = 0,
                name = name,
                targetAmount = amount.minorUnits,
                currencyCode = draft.currencyCode,
                startDate = draft.startDate,
                targetDate = draft.targetDate,
                icon = draft.icon,
                color = draft.color,
                status = GoalStatus.ACTIVE,
                createdAt = now,
            )
            val fund = Account(
                id = 0,
                name = name,
                type = AccountType.SAVINGS_FUND,
                currencyCode = draft.currencyCode,
                openingBalance = 0,
                createdAt = now,
                icon = AccountType.SAVINGS_FUND.defaultIcon,
                color = draft.color,
                isActive = true,
            )
            return SaveGoalResult.Saved(repository.createGoal(goal, fund))
        }

        // A new target can complete or reopen the goal, exactly like a movement would.
        val balance = repository.balanceOf(existing.id)
        val edited = existing.copy(
            name = name,
            targetAmount = amount.minorUnits,
            currencyCode = draft.currencyCode,
            startDate = draft.startDate,
            targetDate = draft.targetDate,
            icon = draft.icon,
            color = draft.color,
        )
        val settled = SavingsCalculator.settle(edited, balance, now)
        repository.updateGoal(settled)
        val justCompleted = existing.status == GoalStatus.ACTIVE && settled.status == GoalStatus.COMPLETED
        return SaveGoalResult.Saved(existing.id, justCompleted)
    }

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}

/** A deposit into, or a withdrawal from, a goal. */
data class SavingsMovementDraft(
    val goalId: Long,
    val type: SavingsMovementType,
    /** The user's account the money comes from (deposit) or goes to (withdrawal). */
    val accountId: Long?,
    val amountText: String,
    val date: LocalDate,
    val note: String = "",
    /**
     * Generated once per form and reused on every retry, so a double tap or a retried save can never
     * move the money twice.
     */
    val idempotencyKey: String,
)

enum class SavingsMovementError {
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_TOO_MANY_DECIMALS,
    ACCOUNT_MISSING,
    ACCOUNT_ARCHIVED,

    /** Savings can only move between an account and a goal in the same currency. */
    CURRENCY_MISMATCH,
    DATE_IN_FUTURE,
    NOTE_TOO_LONG,

    /** Archived goals can be withdrawn from (to free the money) but not deposited into. */
    GOAL_ARCHIVED,

    /** The source account doesn't have enough money for this deposit. */
    INSUFFICIENT_FUNDS,

    /** The withdrawal is larger than what is saved in the goal. */
    EXCEEDS_SAVED,
}

sealed interface SavingsMovementResult {
    /**
     * The money moved (or had already moved under the same idempotency key).
     *
     * @property justCompleted true only for the movement that takes the goal to its target, which is
     * what triggers the completion animation.
     */
    data class Done(val transferId: Long, val balanceAfter: Long, val justCompleted: Boolean) : SavingsMovementResult

    data class Invalid(val errors: Set<SavingsMovementError>, val available: Long? = null) : SavingsMovementResult
    data object GoalNotFound : SavingsMovementResult
    data class Failed(val cause: Throwable) : SavingsMovementResult
}

/**
 * Deposits into or withdraws from a goal through the transfer engine, so the money moves atomically
 * between a real account and the goal's fund account and is never counted as income or expense.
 */
class MoveSavingsUseCase(
    private val repository: SavingsRepository,
    private val accounts: AccountRepository,
    private val transfers: TransferEngine,
    private val clock: SavingsClock,
) {
    suspend operator fun invoke(draft: SavingsMovementDraft): SavingsMovementResult {
        val goal = repository.getGoal(draft.goalId) ?: return SavingsMovementResult.GoalNotFound
        val errors = mutableSetOf<SavingsMovementError>()
        val isDeposit = draft.type == SavingsMovementType.DEPOSIT

        if (isDeposit && goal.status == GoalStatus.ARCHIVED) errors += SavingsMovementError.GOAL_ARCHIVED

        val account = draft.accountId?.let { accounts.getAccount(it) }?.takeIf { it.type.isUserSelectable }
        when {
            account == null -> errors += SavingsMovementError.ACCOUNT_MISSING
            !account.isActive -> errors += SavingsMovementError.ACCOUNT_ARCHIVED
            account.currencyCode != goal.currencyCode -> errors += SavingsMovementError.CURRENCY_MISMATCH
        }

        val amount = SavingsAmount.parse(draft.amountText, goal.currencyCode)
        if (amount is SavingsAmount.Result.Invalid) errors += amount.error.toMovementError()

        if (draft.date.isAfter(clock.today())) errors += SavingsMovementError.DATE_IN_FUTURE
        val note = draft.note.trim()
        if (note.length > MAX_NOTE_LENGTH) errors += SavingsMovementError.NOTE_TOO_LONG

        if (errors.isNotEmpty() || amount !is SavingsAmount.Result.Valid || account == null) {
            return SavingsMovementResult.Invalid(errors)
        }

        val request = TransferRequest(
            fromAccountId = if (isDeposit) account.id else goal.fundAccountId,
            toAccountId = if (isDeposit) goal.fundAccountId else account.id,
            amount = amount.minorUnits,
            date = draft.date,
            notes = note,
            idempotencyKey = draft.idempotencyKey,
            purpose = if (isDeposit) TransferPurpose.SAVINGS_DEPOSIT else TransferPurpose.SAVINGS_WITHDRAWAL,
        )
        // Overdrafts (more than the account holds, or more than is saved) are left to the engine, which
        // checks the idempotency key first, so a retry of a withdrawal that already went through still
        // succeeds. The engine runs its own transaction: the money moves completely or not at all.
        return execute(goal, request, repository.balanceOf(goal.id), isDeposit)
    }

    private suspend fun execute(
        goal: SavingsGoal,
        request: TransferRequest,
        before: Long,
        isDeposit: Boolean,
    ): SavingsMovementResult {
        val transferId = when (val result = transfers.execute(request)) {
            is TransferResult.Executed -> result.transfer.id
            // Same key seen before: the money already moved once. Report success, move nothing.
            is TransferResult.Duplicate -> return SavingsMovementResult.Done(
                transferId = result.existing.id,
                balanceAfter = repository.balanceOf(goal.id),
                justCompleted = false,
            )
            is TransferResult.InsufficientFunds -> return SavingsMovementResult.Invalid(
                setOf(if (isDeposit) SavingsMovementError.INSUFFICIENT_FUNDS else SavingsMovementError.EXCEEDS_SAVED),
                available = result.available,
            )
            is TransferResult.Invalid -> return SavingsMovementResult.Invalid(result.errors.map { it.toMovementError() }.toSet())
            is TransferResult.Failed -> return SavingsMovementResult.Failed(result.cause)
            is TransferResult.Deleted, TransferResult.NotFound ->
                return SavingsMovementResult.Failed(IllegalStateException("Unexpected transfer result $result"))
        }

        val after = repository.balanceOf(goal.id)
        // The stored status is a cache of "balance >= target". Saving it can't undo the money that
        // already moved, and if it fails the next read or movement settles it again.
        val settled = SavingsCalculator.settle(goal, after, clock.now())
        if (settled != goal) {
            try {
                repository.updateGoal(settled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Reconciled by ObserveSavingsOverviewUseCase and the next movement.
            }
        }
        return SavingsMovementResult.Done(
            transferId = transferId,
            balanceAfter = after,
            justCompleted = goal.status != GoalStatus.ARCHIVED &&
                SavingsCalculator.crossesTarget(before, after, goal.targetAmount),
        )
    }

    /** The engine re-checks everything; map what it can still reject to the form's errors. */
    private fun TransferValidationError.toMovementError() = when (this) {
        TransferValidationError.AMOUNT_BLANK -> SavingsMovementError.AMOUNT_BLANK
        TransferValidationError.AMOUNT_INVALID -> SavingsMovementError.AMOUNT_INVALID
        TransferValidationError.AMOUNT_NOT_POSITIVE -> SavingsMovementError.AMOUNT_NOT_POSITIVE
        TransferValidationError.AMOUNT_TOO_LARGE -> SavingsMovementError.AMOUNT_TOO_LARGE
        TransferValidationError.AMOUNT_TOO_MANY_DECIMALS -> SavingsMovementError.AMOUNT_TOO_MANY_DECIMALS
        TransferValidationError.SOURCE_ARCHIVED, TransferValidationError.DESTINATION_ARCHIVED ->
            SavingsMovementError.ACCOUNT_ARCHIVED
        TransferValidationError.CURRENCY_MISMATCH -> SavingsMovementError.CURRENCY_MISMATCH
        TransferValidationError.DATE_IN_FUTURE -> SavingsMovementError.DATE_IN_FUTURE
        TransferValidationError.NOTES_TOO_LONG -> SavingsMovementError.NOTE_TOO_LONG
        TransferValidationError.SOURCE_MISSING, TransferValidationError.DESTINATION_MISSING,
        TransferValidationError.SAME_ACCOUNT, TransferValidationError.PURPOSE_MISMATCH,
        TransferValidationError.IDEMPOTENCY_KEY_INVALID,
        -> SavingsMovementError.ACCOUNT_MISSING
    }

    private fun SavingsValidationError.toMovementError() = when (this) {
        SavingsValidationError.AMOUNT_BLANK -> SavingsMovementError.AMOUNT_BLANK
        SavingsValidationError.AMOUNT_NOT_POSITIVE -> SavingsMovementError.AMOUNT_NOT_POSITIVE
        SavingsValidationError.AMOUNT_TOO_LARGE -> SavingsMovementError.AMOUNT_TOO_LARGE
        SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS -> SavingsMovementError.AMOUNT_TOO_MANY_DECIMALS
        else -> SavingsMovementError.AMOUNT_INVALID
    }

    companion object {
        const val MAX_NOTE_LENGTH = 200
    }
}

/**
 * Hides a goal from the active list and stops deposits. The fund account and its money stay, so the
 * balance is still part of total wealth and can still be withdrawn.
 */
class ArchiveGoalUseCase(private val repository: SavingsRepository, private val clock: SavingsClock) {
    suspend operator fun invoke(id: Long): Boolean {
        val goal = repository.getGoal(id) ?: return false
        if (goal.status == GoalStatus.ARCHIVED) return true
        repository.updateGoal(goal.copy(status = GoalStatus.ARCHIVED, archivedAt = clock.now()))
        return true
    }
}

/** Brings an archived goal back as active or completed, depending on its balance. */
class RestoreGoalUseCase(private val repository: SavingsRepository, private val clock: SavingsClock) {
    suspend operator fun invoke(id: Long): Boolean {
        val goal = repository.getGoal(id) ?: return false
        if (goal.status != GoalStatus.ARCHIVED) return true
        val reopened = goal.copy(status = GoalStatus.ACTIVE, archivedAt = null)
        repository.updateGoal(SavingsCalculator.settle(reopened, repository.balanceOf(id), clock.now()))
        return true
    }
}

sealed interface DeleteGoalResult {
    data object Deleted : DeleteGoalResult

    /** Money has moved through the goal; archive it instead so the history is kept. */
    data object HasHistory : DeleteGoalResult
    data object NotFound : DeleteGoalResult
}

/** Deletes a goal and its fund account, only when no money ever moved through it. */
class DeleteGoalUseCase(private val repository: SavingsRepository) {
    suspend operator fun invoke(id: Long): DeleteGoalResult {
        if (repository.getGoal(id) == null) return DeleteGoalResult.NotFound
        if (repository.movementCount(id) > 0) return DeleteGoalResult.HasHistory
        return if (repository.deleteGoal(id)) DeleteGoalResult.Deleted else DeleteGoalResult.NotFound
    }
}
