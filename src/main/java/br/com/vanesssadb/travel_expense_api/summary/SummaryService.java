package br.com.vanesssadb.travel_expense_api.summary;

import br.com.vanesssadb.travel_expense_api.expense.CategoryTotal;
import br.com.vanesssadb.travel_expense_api.expense.ExpenseCategory;
import br.com.vanesssadb.travel_expense_api.expense.ExpenseRepository;
import br.com.vanesssadb.travel_expense_api.shared.exception.ResourceNotFoundException;
import br.com.vanesssadb.travel_expense_api.summary.dto.TripSummaryResponse;
import br.com.vanesssadb.travel_expense_api.trip.Trip;
import br.com.vanesssadb.travel_expense_api.trip.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

@Service
public class SummaryService {

    private static final int SCALE = 2;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final TripRepository tripRepository;
    private final ExpenseRepository expenseRepository;

    public SummaryService(TripRepository tripRepository, ExpenseRepository expenseRepository) {
        this.tripRepository = tripRepository;
        this.expenseRepository = expenseRepository;
    }

    @Transactional(readOnly = true)
    public TripSummaryResponse getSummary(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Viagem não encontrada: id=" + tripId));

        Map<ExpenseCategory, BigDecimal> byCategory = new EnumMap<>(ExpenseCategory.class);
        BigDecimal totalSpent = BigDecimal.ZERO.setScale(SCALE);
        for (CategoryTotal ct : expenseRepository.sumConvertedAmountByCategory(tripId)) {
            BigDecimal total = ct.total().setScale(SCALE, RoundingMode.HALF_UP);
            byCategory.put(ct.category(), total);
            totalSpent = totalSpent.add(total);
        }

        BigDecimal budget = trip.getBudget().setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal remainingBudget = budget.subtract(totalSpent);
        BigDecimal percentageUsed = budget.signum() == 0
                ? BigDecimal.ZERO.setScale(SCALE)
                : totalSpent.multiply(ONE_HUNDRED).divide(budget, SCALE, RoundingMode.HALF_UP);
        boolean overBudget = totalSpent.compareTo(budget) > 0;

        return new TripSummaryResponse(
                trip.getId(),
                trip.getName(),
                trip.getBaseCurrency(),
                budget,
                totalSpent,
                remainingBudget,
                percentageUsed,
                overBudget,
                byCategory
        );
    }
}
