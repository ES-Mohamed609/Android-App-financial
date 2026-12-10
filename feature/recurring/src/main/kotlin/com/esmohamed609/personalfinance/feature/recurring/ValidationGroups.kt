package com.esmohamed609.personalfinance.feature.recurring

import com.esmohamed609.personalfinance.core.domain.recurring.RecurringValidationError as E

internal val NameErrors = setOf(E.NAME_BLANK, E.NAME_TOO_LONG)
internal val AmountErrors = setOf(E.AMOUNT_BLANK, E.AMOUNT_INVALID, E.AMOUNT_NOT_POSITIVE)
internal val AccountErrors = setOf(E.ACCOUNT_MISSING, E.ACCOUNT_ARCHIVED)
internal val CategoryErrors = setOf(E.CATEGORY_MISSING)
internal val IntervalErrors = setOf(E.INTERVAL_INVALID)
internal val DateErrors = setOf(E.END_BEFORE_START, E.START_TOO_OLD)
