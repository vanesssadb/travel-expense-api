package br.com.vanesssadb.travel_expense_api.expense.dto;

import br.com.vanesssadb.travel_expense_api.expense.ExpenseCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseRequest(
        @NotBlank @Size(max = 255) String description,
        @NotNull ExpenseCategory category,
        @NotNull @Positive BigDecimal originalAmount,
        @NotBlank @Size(min = 3, max = 3) String originalCurrency,
        @NotNull LocalDate expenseDate
) {
}
