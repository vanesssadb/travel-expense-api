package br.com.vanesssadb.travel_expense_api.expense.dto;

import br.com.vanesssadb.travel_expense_api.expense.Expense;
import br.com.vanesssadb.travel_expense_api.expense.ExpenseCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ExpenseResponse(
        Long id,
        Long tripId,
        String description,
        ExpenseCategory category,
        BigDecimal originalAmount,
        String originalCurrency,
        BigDecimal exchangeRate,
        BigDecimal convertedAmount,
        LocalDate expenseDate,
        Instant createdAt
) {
    public static ExpenseResponse from(Expense expense) {
        return new ExpenseResponse(
                expense.getId(),
                expense.getTrip().getId(),
                expense.getDescription(),
                expense.getCategory(),
                expense.getOriginalAmount(),
                expense.getOriginalCurrency(),
                expense.getExchangeRate(),
                expense.getConvertedAmount(),
                expense.getExpenseDate(),
                expense.getCreatedAt()
        );
    }
}
