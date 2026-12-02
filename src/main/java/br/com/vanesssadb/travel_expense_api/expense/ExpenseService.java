package br.com.vanesssadb.travel_expense_api.expense;

import br.com.vanesssadb.travel_expense_api.exchange.ExchangeRateProvider;
import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseRequest;
import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseResponse;
import br.com.vanesssadb.travel_expense_api.shared.exception.BusinessRuleException;
import br.com.vanesssadb.travel_expense_api.shared.exception.ResourceNotFoundException;
import br.com.vanesssadb.travel_expense_api.trip.Trip;
import br.com.vanesssadb.travel_expense_api.trip.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final TripRepository tripRepository;
    private final ExchangeRateProvider exchangeRateProvider;

    public ExpenseService(ExpenseRepository expenseRepository, TripRepository tripRepository,
                          ExchangeRateProvider exchangeRateProvider) {
        this.expenseRepository = expenseRepository;
        this.tripRepository = tripRepository;
        this.exchangeRateProvider = exchangeRateProvider;
    }

    @Transactional
    public ExpenseResponse create(Long tripId, ExpenseRequest request) {
        Trip trip = getTripOrThrow(tripId);
        validateAmount(request.originalAmount());
        String currency = normalizeCurrency(request.originalCurrency());
        BigDecimal rate = resolveExchangeRate(currency, trip.getBaseCurrency());

        Expense expense = new Expense(trip, request.description(), request.category(),
                request.originalAmount(), currency, rate,
                convert(request.originalAmount(), rate), request.expenseDate());
        return ExpenseResponse.from(expenseRepository.save(expense));
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAll(Long tripId, ExpenseCategory category) {
        getTripOrThrow(tripId);
        List<Expense> expenses = category == null
                ? expenseRepository.findByTripId(tripId)
                : expenseRepository.findByTripIdAndCategory(tripId, category);
        return expenses.stream().map(ExpenseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ExpenseResponse findById(Long tripId, Long id) {
        return ExpenseResponse.from(getExpenseOrThrow(tripId, id));
    }

    @Transactional
    public ExpenseResponse update(Long tripId, Long id, ExpenseRequest request) {
        Expense expense = getExpenseOrThrow(tripId, id);
        validateAmount(request.originalAmount());
        String currency = normalizeCurrency(request.originalCurrency());

        // Decisão "Edição de gasto": a cotação só é recalculada se valor ou moeda mudarem (RN06).
        boolean amountChanged = expense.getOriginalAmount().compareTo(request.originalAmount()) != 0;
        boolean currencyChanged = !expense.getOriginalCurrency().equals(currency);
        if (amountChanged || currencyChanged) {
            BigDecimal rate = resolveExchangeRate(currency, expense.getTrip().getBaseCurrency());
            expense.setOriginalAmount(request.originalAmount());
            expense.setOriginalCurrency(currency);
            expense.setExchangeRate(rate);
            expense.setConvertedAmount(convert(request.originalAmount(), rate));
        }
        expense.setDescription(request.description());
        expense.setCategory(request.category());
        expense.setExpenseDate(request.expenseDate());
        return ExpenseResponse.from(expense);
    }

    @Transactional
    public void delete(Long tripId, Long id) {
        expenseRepository.delete(getExpenseOrThrow(tripId, id));
    }

    private Trip getTripOrThrow(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Viagem não encontrada: id=" + tripId));
    }

    private Expense getExpenseOrThrow(Long tripId, Long id) {
        getTripOrThrow(tripId);
        return expenseRepository.findByIdAndTripId(id, tripId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Gasto não encontrado: id=" + id + " na viagem id=" + tripId));
    }

    /** RN03: valor do gasto deve ser maior que zero. */
    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("O valor do gasto deve ser maior que zero.");
        }
    }

    /** RN04: moeda deve ser um código ISO 4217 válido; retorna o código normalizado. */
    private String normalizeCurrency(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        try {
            return Currency.getInstance(normalized).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Moeda inválida (ISO 4217): " + code);
        }
    }

    /**
     * RN05: mesma moeda da viagem → cotação 1, sem chamada à API externa.
     * Caso contrário, busca a cotação no provedor (falhas propagam como RN08).
     */
    private BigDecimal resolveExchangeRate(String expenseCurrency, String baseCurrency) {
        if (expenseCurrency.equals(baseCurrency)) {
            return BigDecimal.ONE;
        }
        return exchangeRateProvider.getRate(expenseCurrency, baseCurrency);
    }

    private BigDecimal convert(BigDecimal originalAmount, BigDecimal rate) {
        return originalAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }
}
