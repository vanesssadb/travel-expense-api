package br.com.vanesssadb.travel_expense_api.summary;

import br.com.vanesssadb.travel_expense_api.expense.CategoryTotal;
import br.com.vanesssadb.travel_expense_api.expense.ExpenseCategory;
import br.com.vanesssadb.travel_expense_api.expense.ExpenseRepository;
import br.com.vanesssadb.travel_expense_api.shared.exception.ResourceNotFoundException;
import br.com.vanesssadb.travel_expense_api.summary.dto.TripSummaryResponse;
import br.com.vanesssadb.travel_expense_api.trip.Trip;
import br.com.vanesssadb.travel_expense_api.trip.TripRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SummaryServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long MISSING_ID = 99L;
    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private static final LocalDate END = LocalDate.of(2026, 12, 10);

    @Mock
    private TripRepository tripRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @InjectMocks
    private SummaryService summaryService;

    private static Trip trip(String budget) {
        return new Trip("Férias", "Lisboa", "BRL", new BigDecimal(budget), START, END);
    }

    private static CategoryTotal total(ExpenseCategory category, String amount) {
        return new CategoryTotal(category, new BigDecimal(amount));
    }

    @Test
    void getSummary_comGastosEmVariasCategorias_deveCalcularTotaisEAgruparPorCategoria() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip("5000.00")));
        when(expenseRepository.sumConvertedAmountByCategory(TRIP_ID)).thenReturn(List.of(
                total(ExpenseCategory.FOOD, "500.00"),
                total(ExpenseCategory.TRANSPORT, "300.50"),
                total(ExpenseCategory.LODGING, "1200.00")
        ));

        TripSummaryResponse summary = summaryService.getSummary(TRIP_ID);

        assertThat(summary.tripName()).isEqualTo("Férias");
        assertThat(summary.baseCurrency()).isEqualTo("BRL");
        assertThat(summary.budget()).isEqualByComparingTo("5000.00");
        assertThat(summary.totalSpent()).isEqualByComparingTo("2000.50");
        assertThat(summary.remainingBudget()).isEqualByComparingTo("2999.50");
        assertThat(summary.percentageUsed()).isEqualByComparingTo("40.01");
        assertThat(summary.overBudget()).isFalse();
        assertThat(summary.byCategory())
                .hasSize(3)
                .containsEntry(ExpenseCategory.FOOD, new BigDecimal("500.00"))
                .containsEntry(ExpenseCategory.TRANSPORT, new BigDecimal("300.50"))
                .containsEntry(ExpenseCategory.LODGING, new BigDecimal("1200.00"))
                .doesNotContainKey(ExpenseCategory.LEISURE);
        verify(expenseRepository).sumConvertedAmountByCategory(TRIP_ID);
    }

    @Test
    void getSummary_semGastos_deveRetornarZeradoESemEstourar() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip("5000.00")));
        when(expenseRepository.sumConvertedAmountByCategory(TRIP_ID)).thenReturn(List.of());

        TripSummaryResponse summary = summaryService.getSummary(TRIP_ID);

        assertThat(summary.totalSpent()).isEqualByComparingTo("0.00");
        assertThat(summary.remainingBudget()).isEqualByComparingTo(summary.budget());
        assertThat(summary.remainingBudget()).isEqualByComparingTo("5000.00");
        assertThat(summary.percentageUsed()).isEqualByComparingTo("0.00");
        assertThat(summary.overBudget()).isFalse();
        assertThat(summary.byCategory()).isEmpty();
    }

    @Test
    void getSummary_comOrcamentoEstourado_deveRetornarSaldoNegativoEPercentualAcimaDeCem() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip("1000.00")));
        when(expenseRepository.sumConvertedAmountByCategory(TRIP_ID)).thenReturn(List.of(
                total(ExpenseCategory.SHOPPING, "900.00"),
                total(ExpenseCategory.LEISURE, "350.00")
        ));

        TripSummaryResponse summary = summaryService.getSummary(TRIP_ID);

        assertThat(summary.totalSpent()).isEqualByComparingTo("1250.00");
        assertThat(summary.remainingBudget()).isEqualByComparingTo("-250.00");
        assertThat(summary.remainingBudget().signum()).isNegative();
        assertThat(summary.percentageUsed()).isEqualByComparingTo("125.00");
        assertThat(summary.percentageUsed()).isGreaterThan(new BigDecimal("100"));
        assertThat(summary.overBudget()).isTrue();
    }

    @Test
    void getSummary_comViagemInexistente_deveLancarResourceNotFoundException() {
        when(tripRepository.findById(MISSING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> summaryService.getSummary(MISSING_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(String.valueOf(MISSING_ID));
        verifyNoInteractions(expenseRepository);
    }
}
