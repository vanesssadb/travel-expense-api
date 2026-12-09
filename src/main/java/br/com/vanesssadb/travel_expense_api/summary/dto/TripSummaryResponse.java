package br.com.vanesssadb.travel_expense_api.summary.dto;

import br.com.vanesssadb.travel_expense_api.expense.ExpenseCategory;

import java.math.BigDecimal;
import java.util.Map;

public record TripSummaryResponse(
        Long tripId,
        String tripName,
        String baseCurrency,
        BigDecimal budget,
        BigDecimal totalSpent,
        BigDecimal remainingBudget,
        BigDecimal percentageUsed,
        boolean overBudget,
        Map<ExpenseCategory, BigDecimal> byCategory
) {
}
