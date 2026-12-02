package br.com.vanesssadb.travel_expense_api.shared.exception;

/**
 * Falha ao consultar a cotação na API externa de câmbio (RN08).
 */
public class ExchangeRateUnavailableException extends RuntimeException {

    public ExchangeRateUnavailableException(String message) {
        super(message);
    }

    public ExchangeRateUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
