package br.com.vanesssadb.travel_expense_api.exchange;

import java.math.BigDecimal;

public interface ExchangeRateProvider {

    BigDecimal getRate(String fromCurrency, String toCurrency);
}
