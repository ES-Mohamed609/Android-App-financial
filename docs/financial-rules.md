# Financial rules

These are the rules every calculation in the app follows. Code that computes money must match
this document; the tests named under each rule check it. When a rule changes, change this file in
the same pull request.

## 1. Money is stored as whole minor units

- Every amount is a `Long` count of the currency's minor unit: piasters for EGP, cents for USD,
  fils for KWD (3 decimals). Amounts are never `Double` or `Float`.
- Text is turned into minor units with `Money.parse` / `TransferAmount.parse` /
  `IncomeAmount.parse`, which reject anything with more decimals than the currency allows instead of
  rounding it.
- A single income or transfer is at most 1,000,000,000 major units, so sums stay far from `Long`
  overflow. Engine arithmetic uses `Math.addExact`, so an overflow fails loudly and rolls back
  instead of wrapping around.
- Currencies are never added together and never converted. Every total is per currency.

## 2. Account balance

```
balance = opening balance
        + sum of the account's income
        − sum of the account's expenses
        − sum of transfers out of the account
        + sum of transfers into the account
```

- Computed by SQLite in one query (`AccountDao.observeAccountsWithBalance` for lists,
  `AccountDao.balanceOf` for one account). The two queries use the same formula and are tested to
  agree (`TransferLedgerRoomTest.transferMovesBalancesAndKeepsTheTotal`).
- Balances are derived, never stored, so they cannot drift from the records.
- Archived accounts keep every record in their balance.
- The balance is "all time": a record dated in the past still counts today.

## 3. Total balance (net worth)

- Total balance = sum of the balances of active accounts, one total per currency.
- Transfers between two counted accounts leave the total unchanged (see rule 5).
- Archived accounts are left out of the total, as on the Wallets screen.

## 4. Income and expenses

- Income is money received from outside (salary, freelancing, gifts…). It is stored only in
  `incomes`.
- An expense is money spent outside (food, bills…). It is stored only in `expenses`.
- Income totals sum `incomes`; spending totals sum `expenses`. Net = income − expenses.
- Savings rate and similar ratios use income and expenses only.

## 5. Transfers

A transfer moves money between two of the user's own accounts. It is stored only in `transfers`.

| Rule | How it is enforced | Tests |
| --- | --- | --- |
| Deduct the amount from the source | balance formula subtracts transfers out | `transferMovesMoneyAndPreservesTotal` |
| Add the amount to the destination | balance formula adds transfers in | same |
| Never income | transfers live in their own table; income totals read `incomes` only | `transfersAreNeverIncomeOrExpenses` |
| Never an expense | spending totals read `expenses` only | same |
| Preserve the total across accounts | the engine checks that the changes sum to zero; the random tests assert the total after every step | `randomOperationsPreserveTheTotalAndNeverOverdraw` |
| Same currency only | `CURRENCY_MISMATCH`; the form only offers destinations in the source's currency | `currenciesAreNeverMixed` |
| Two different accounts | `SAME_ACCOUNT` | `sameAccountIsRejected` |
| Positive amount | `AMOUNT_NOT_POSITIVE`, `AMOUNT_TOO_LARGE` | `amountMustBePositiveAndBounded` |
| No future dates | `DATE_IN_FUTURE` | `futureDatesAndLongNotesAreRejected` |
| New transfers use active accounts | `SOURCE_ARCHIVED` / `DESTINATION_ARCHIVED`; an edit may keep an account archived since | `archivedAccountsCannotBeChosen`, `editMayKeepAnAccountArchivedAfterwards` |

`purpose` records why the money moved (`TRANSFER`, `SAVINGS_DEPOSIT`, `SAVINGS_WITHDRAWAL`).
Savings deposits and withdrawals are transfers too, so they are never income or expenses either.

Transfers show in neutral colors without a + or − sign, because they are neither money in nor
money out.

## 6. Insufficient balance policy

A change may not leave any affected account below zero, unless that account ends no lower than
it started:

```
allowed(before, after) = after >= 0 or after >= before
```

- Moving an account's whole balance (to exactly zero) is allowed; one minor unit more is refused.
- An account that is already negative (for example from a negative opening balance) can still
  receive money but cannot send any.
- The check uses the balance from rule 2 (income and expenses included) at the moment of the
  change, inside the same database transaction as the write.
- It applies to every change the engine makes, not only new transfers:
  - Edit: the old movement is reversed and the new one applied, and the rule is checked on the
    combined effect. Raising a transfer's amount needs the extra money in the source; lowering it
    or moving it to another destination needs the destination to still have the money.
  - Delete: the money must still be in the destination to go back. If the destination already
    spent it, the delete is refused with the reason.
  - Undo of a delete: checked like a new transfer.
- A refused change returns `TransferResult.InsufficientFunds(accountId, available, required)` and
  writes nothing. The form shows "<account> has X. This change needs Y."
- `BalanceRule.allows` is the shared implementation; other money movements (for example recurring
  expenses) should call it so the app has one overdraft policy.

Tests: `insufficientBalanceIsRejectedWithoutWriting`, `movingTheWholeBalanceLeavesExactlyZero`,
`negativeAccountCanReceiveButNotSend`, `balanceIncludesIncomeAndExpenses`,
`editCountsTheMoneyAlreadyMovedByTheSameTransfer`, `editThatWouldOverdrawTheDestinationIsRejected`,
`deleteThatWouldOverdrawTheDestinationIsRejected`, `undoIsRefusedWhenItWouldOverdrawTheSource`,
`concurrentTransfersCannotOverdrawTogether`.

## 7. Atomicity and rollback

`TransferEngine` is the only code that writes transfers. Each operation (execute, edit, delete,
restore) runs in one database transaction (`TransactionRunner`, Room `withTransaction`):

1. look up the idempotency key (execute only),
2. validate,
3. read the affected balances and apply the insufficient-balance policy,
4. write the transfer,
5. read the balances again and check each moved by exactly the expected amount.

If anything throws, including the check in step 5, SQLite rolls back the whole transaction. A
transfer is therefore either fully applied (debit and credit) or not applied at all; there is no
state where only one side moved. The engine catches the failure and returns
`TransferResult.Failed`, so the UI keeps the form open and the user can retry.

Room serializes write transactions, so two transfers can't interleave their checks and writes.

When the engine is called inside a caller's own transaction, the transfer commits or rolls back
with the caller's work, and a `Failed` result means the caller's transaction will roll back too.

Tests: `databaseFailureRollsBackAndKeyCanBeRetried`, `writeThatDoesNotMoveBalancesIsRolledBack`,
`editFailureRollsBack`, `deleteFailureRollsBack`, `randomFailuresNeverLeaveHalfTransfers`, and
against real SQLite `databaseFailureAfterTheWriteRollsEverythingBack`,
`failedEditAndDeleteLeaveTheTransferUntouched`.

## 8. Duplicate prevention (idempotency)

- Every transfer request carries an idempotency key (at most 120 characters). The key is stored
  in `transfers.idempotency_key`, which has a UNIQUE index.
- Executing a key that already exists returns `TransferResult.Duplicate(existing)` and moves no
  money, even if the second request has a different amount.
- The transfer form creates one key when it opens and reuses it for every Save tap, so a double
  tap, a slow response or a retry after an error can never move the money twice.
- Background jobs derive the key from what they post, for example
  `recurring:<ruleId>:<yyyy-MM-dd>`.
- If two requests with the same key race, the unique index rejects the second insert, its
  transaction rolls back, and the engine returns the stored transfer as a `Duplicate`.
- A failed request does not use up its key: the same request can be retried.
- Edits keep the key; Undo restores the transfer with its original id and key.

Tests: `sameKeyExecutesOnce`, `keyIsTrimmedBeforeTheLookup`, `sameKeyIsStoredOnce`,
`concurrentDoubleSubmitMovesMoneyOnce`, `uniqueIndexBlocksADuplicateKeyEvenWithoutTheLookup`,
`failureInsideACallersTransactionIsNeverReportedAsDuplicate`,
`aRepeatedSaveOfTheSameFormMovesMoneyOnce`.

## 9. History and accounts

- Transfers are listed newest date first, then newest created.
- An account with any income, expense or transfer can't be deleted, only archived, and its
  currency can't change (`AccountHistoryChecker`; both account foreign keys on `transfers` are
  `RESTRICT`).

Test: `accountsWithTransfersCanOnlyBeArchivedAndKeepTheirCurrency`.

## Where the tests live

- `core/domain/src/test/.../transfer/TransferEngineConsistencyTest.kt`: every rule above against an
  in-memory ledger whose transaction runner rolls back like SQLite, including randomized runs with
  injected failures.
- `core/data/src/test/.../transfer/TransferLedgerRoomTest.kt`: the critical cases against real
  SQLite through Room, including concurrency and the unique index.
- `core/database/src/test/.../MigrationTest.kt`: upgrading to version 4 keeps every balance.
