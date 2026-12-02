package br.com.vanesssadb.travel_expense_api.expense;

import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseRequest;
import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseResponse;
import br.com.vanesssadb.travel_expense_api.exchange.ExchangeRateProvider;
import br.com.vanesssadb.travel_expense_api.shared.exception.BusinessRuleException;
import br.com.vanesssadb.travel_expense_api.shared.exception.ExchangeRateUnavailableException;
import br.com.vanesssadb.travel_expense_api.shared.exception.ResourceNotFoundException;
import br.com.vanesssadb.travel_expense_api.trip.Trip;
import br.com.vanesssadb.travel_expense_api.trip.TripRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long EXPENSE_ID = 10L;
    private static final Long MISSING_ID = 99L;
    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private static final LocalDate END = LocalDate.of(2026, 12, 10);
    private static final LocalDate EXPENSE_DATE = LocalDate.of(2026, 12, 3);

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private ExchangeRateProvider exchangeRateProvider;

    @InjectMocks
    private ExpenseService expenseService;

    private static Trip trip() {
        return new Trip("Férias", "Lisboa", "BRL", new BigDecimal("5000.00"), START, END);
    }

    private static ExpenseRequest request(String amount, String currency) {
        return new ExpenseRequest("Jantar", ExpenseCategory.FOOD, new BigDecimal(amount), currency, EXPENSE_DATE);
    }

    private static Expense expense(Trip trip, ExpenseCategory category, String amount) {
        BigDecimal value = new BigDecimal(amount);
        return new Expense(trip, "Gasto", category, value, "BRL", BigDecimal.ONE, value, EXPENSE_DATE);
    }

    // ---------- create ----------

    @Test
    void create_naMesmaMoedaBase_deveUsarCotacaoUmESalvar() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseResponse response = expenseService.create(TRIP_ID, request("150.00", " brl "));

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        Expense saved = captor.getValue();
        assertThat(saved.getOriginalCurrency()).isEqualTo("BRL");
        assertThat(saved.getExchangeRate()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(saved.getConvertedAmount()).isEqualByComparingTo(saved.getOriginalAmount());

        assertThat(response.exchangeRate()).isEqualByComparingTo("1");
        assertThat(response.convertedAmount()).isEqualByComparingTo("150.00");
        assertThat(response.category()).isEqualTo(ExpenseCategory.FOOD);
    }

    @Test
    void create_quandoViagemNaoExiste_deveLancarResourceNotFound() {
        when(tripRepository.findById(MISSING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.create(MISSING_ID, request("10.00", "BRL")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-0.01"})
    void create_quandoValorNaoPositivo_deveLancarBusinessRule(String amount) {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));

        assertThatThrownBy(() -> expenseService.create(TRIP_ID, request(amount, "BRL")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("maior que zero");
        verify(expenseRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"XYZ", "AB1", "   "})
    void create_quandoMoedaInvalida_deveLancarBusinessRule(String currency) {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));

        assertThatThrownBy(() -> expenseService.create(TRIP_ID, request("10.00", currency)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ISO 4217");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void create_naMesmaMoedaBase_naoDeveChamarProvedorDeCambio() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        expenseService.create(TRIP_ID, request("10.00", "BRL"));

        verifyNoInteractions(exchangeRateProvider);
    }

    @Test
    void create_emMoedaDiferente_deveBuscarCotacaoEConverterComDuasCasas() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(exchangeRateProvider.getRate("USD", "BRL")).thenReturn(new BigDecimal("5.4321"));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseResponse response = expenseService.create(TRIP_ID, request("10.55", "usd"));

        verify(exchangeRateProvider).getRate("USD", "BRL");
        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        assertThat(captor.getValue().getExchangeRate()).isEqualByComparingTo("5.4321");
        assertThat(captor.getValue().getConvertedAmount()).isEqualTo(new BigDecimal("57.31"));

        // 10.55 * 5.4321 = 57.308655 -> 57.31 (HALF_UP)
        assertThat(response.originalCurrency()).isEqualTo("USD");
        assertThat(response.exchangeRate()).isEqualByComparingTo("5.4321");
        assertThat(response.convertedAmount()).isEqualTo(new BigDecimal("57.31"));
    }

    @Test
    void create_quandoProvedorDeCambioFalha_naoDeveSalvar() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(exchangeRateProvider.getRate("USD", "BRL"))
                .thenThrow(new ExchangeRateUnavailableException("indisponível"));

        assertThatThrownBy(() -> expenseService.create(TRIP_ID, request("10.00", "USD")))
                .isInstanceOf(ExchangeRateUnavailableException.class);
        verify(expenseRepository, never()).save(any());
    }

    // ---------- findAll ----------

    @Test
    void findAll_semCategoria_deveListarTodosDaViagem() {
        Trip trip = trip();
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByTripId(TRIP_ID)).thenReturn(List.of(
                expense(trip, ExpenseCategory.FOOD, "10.00"),
                expense(trip, ExpenseCategory.TRANSPORT, "20.00")));

        List<ExpenseResponse> result = expenseService.findAll(TRIP_ID, null);

        assertThat(result).hasSize(2);
        verify(expenseRepository, never()).findByTripIdAndCategory(anyLong(), any());
    }

    @Test
    void findAll_comCategoria_deveFiltrarPorCategoria() {
        Trip trip = trip();
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByTripIdAndCategory(TRIP_ID, ExpenseCategory.LODGING))
                .thenReturn(List.of(expense(trip, ExpenseCategory.LODGING, "300.00")));

        List<ExpenseResponse> result = expenseService.findAll(TRIP_ID, ExpenseCategory.LODGING);

        assertThat(result).singleElement()
                .extracting(expense -> expense.category()).isEqualTo(ExpenseCategory.LODGING);
        verify(expenseRepository, never()).findByTripId(anyLong());
    }

    @Test
    void findAll_quandoViagemNaoExiste_deveLancarResourceNotFound() {
        when(tripRepository.findById(MISSING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.findAll(MISSING_ID, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- gasto de outra viagem ----------

    @Test
    void findById_quandoGastoPertenceAOutraViagem_deveLancarResourceNotFound() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.findById(TRIP_ID, EXPENSE_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Gasto não encontrado");
    }

    // ---------- update ----------

    @Test
    void update_comSucesso_deveAtualizarCamposMantendoCotacao() {
        Trip trip = trip();
        Expense existing = expense(trip, ExpenseCategory.FOOD, "100.00");
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.of(existing));

        ExpenseRequest req = new ExpenseRequest("Hotel", ExpenseCategory.LODGING,
                new BigDecimal("250.00"), "brl", EXPENSE_DATE.plusDays(1));
        ExpenseResponse response = expenseService.update(TRIP_ID, EXPENSE_ID, req);

        assertThat(response.description()).isEqualTo("Hotel");
        assertThat(response.category()).isEqualTo(ExpenseCategory.LODGING);
        assertThat(response.originalAmount()).isEqualByComparingTo("250.00");
        assertThat(response.exchangeRate()).isEqualByComparingTo("1");
        assertThat(response.convertedAmount()).isEqualByComparingTo("250.00");
        assertThat(response.expenseDate()).isEqualTo(EXPENSE_DATE.plusDays(1));
    }

    @Test
    void update_semMudarValorNemMoeda_devePreservarCotacaoSemChamarProvedor() {
        Trip trip = trip();
        Expense existing = new Expense(trip, "Jantar", ExpenseCategory.FOOD, new BigDecimal("20.00"), "USD",
                new BigDecimal("5.0000"), new BigDecimal("100.00"), EXPENSE_DATE);
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.of(existing));

        ExpenseRequest req = new ExpenseRequest("Jantar especial", ExpenseCategory.FOOD,
                new BigDecimal("20.0"), "usd", EXPENSE_DATE);
        ExpenseResponse response = expenseService.update(TRIP_ID, EXPENSE_ID, req);

        verifyNoInteractions(exchangeRateProvider);
        assertThat(response.description()).isEqualTo("Jantar especial");
        assertThat(response.exchangeRate()).isEqualByComparingTo("5.0000");
        assertThat(response.convertedAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    void update_quandoMoedaMuda_deveBuscarNovaCotacaoERecalcular() {
        Trip trip = trip();
        Expense existing = expense(trip, ExpenseCategory.FOOD, "100.00");
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.of(existing));
        when(exchangeRateProvider.getRate("EUR", "BRL")).thenReturn(new BigDecimal("6.1"));

        ExpenseResponse response = expenseService.update(TRIP_ID, EXPENSE_ID, request("100.00", "EUR"));

        assertThat(response.originalCurrency()).isEqualTo("EUR");
        assertThat(response.exchangeRate()).isEqualByComparingTo("6.1");
        assertThat(response.convertedAmount()).isEqualTo(new BigDecimal("610.00"));
    }

    @Test
    void update_quandoApenasValorMuda_deveBuscarCotacaoNovamenteERecalcular() {
        Trip trip = trip();
        Expense existing = new Expense(trip, "Jantar", ExpenseCategory.FOOD, new BigDecimal("20.00"), "USD",
                new BigDecimal("5.0000"), new BigDecimal("100.00"), EXPENSE_DATE);
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.of(existing));
        when(exchangeRateProvider.getRate("USD", "BRL")).thenReturn(new BigDecimal("5.5"));

        ExpenseResponse response = expenseService.update(TRIP_ID, EXPENSE_ID, request("30.00", "USD"));

        verify(exchangeRateProvider).getRate("USD", "BRL");
        assertThat(response.exchangeRate()).isEqualByComparingTo("5.5");
        assertThat(response.convertedAmount()).isEqualTo(new BigDecimal("165.00"));
    }

    @Test
    void update_quandoGastoPertenceAOutraViagem_deveLancarResourceNotFound() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(expenseRepository.findByIdAndTripId(MISSING_ID, TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.update(TRIP_ID, MISSING_ID, request("10.00", "BRL")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- delete ----------

    @Test
    void delete_comSucesso_deveRemoverGasto() {
        Trip trip = trip();
        Expense existing = expense(trip, ExpenseCategory.OTHER, "5.00");
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.of(existing));

        expenseService.delete(TRIP_ID, EXPENSE_ID);

        verify(expenseRepository).delete(existing);
    }

    @Test
    void delete_quandoGastoPertenceAOutraViagem_deveLancarResourceNotFound() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(expenseRepository.findByIdAndTripId(EXPENSE_ID, TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.delete(TRIP_ID, EXPENSE_ID))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(expenseRepository, never()).delete(any());
    }
}
