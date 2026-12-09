package br.com.vanesssadb.travel_expense_api.expense;

import java.math.BigDecimal;

/**
 * Projeção da query de agregação: total convertido (moeda base) por categoria.
 */
public record CategoryTotal(ExpenseCategory category, BigDecimal total) {
}
