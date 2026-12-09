package br.com.vanesssadb.travel_expense_api.expense;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    List<Expense> findByTripId(Long tripId);

    List<Expense> findByTripIdAndCategory(Long tripId, ExpenseCategory category);

    Optional<Expense> findByIdAndTripId(Long id, Long tripId);

    @Query("""
            SELECT new br.com.vanesssadb.travel_expense_api.expense.CategoryTotal(e.category, SUM(e.convertedAmount))
            FROM Expense e
            WHERE e.trip.id = :tripId
            GROUP BY e.category
            """)
    List<CategoryTotal> sumConvertedAmountByCategory(@Param("tripId") Long tripId);
}
