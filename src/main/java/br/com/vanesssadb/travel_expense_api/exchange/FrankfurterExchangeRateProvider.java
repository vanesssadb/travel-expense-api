package br.com.vanesssadb.travel_expense_api.exchange;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import br.com.vanesssadb.travel_expense_api.shared.exception.ExchangeRateUnavailableException;

@Component
public class FrankfurterExchangeRateProvider implements ExchangeRateProvider {

    private final RestClient restClient;

    public FrankfurterExchangeRateProvider(RestClient exchangeRateRestClient) {
        this.restClient = exchangeRateRestClient;
    }

    @Override
    public BigDecimal getRate(String fromCurrency, String toCurrency) {
        String from = fromCurrency.toUpperCase();
        String to = toCurrency.toUpperCase();

        // A Frankfurter rejeita from == to; a taxa nesse caso é sempre 1.
        if (from.equals(to)) {
            return BigDecimal.ONE;
        }

        FrankfurterResponse response;
        try {
            response = restClient.get()
                    .uri(uri -> uri.path("/latest")
                            .queryParam("from", from)
                            .queryParam("to", to)
                            .build())
                    .retrieve()
                    .body(FrankfurterResponse.class);
        } catch (RestClientException e) {
            throw new ExchangeRateUnavailableException(
                    "Não foi possível obter a cotação de %s para %s.".formatted(from, to), e);
        }

        if (response == null || response.rates() == null) {
            throw new ExchangeRateUnavailableException(
                    "Resposta inválida da API de câmbio para %s -> %s.".formatted(from, to));
        }

        BigDecimal rate = response.rates().get(to);
        if (rate == null || rate.signum() <= 0) {
            throw new ExchangeRateUnavailableException(
                    "Cotação de %s para %s ausente ou inválida.".formatted(from, to));
        }
        return rate;
    }

    record FrankfurterResponse(String base, String date, Map<String, BigDecimal> rates) {
    }
}
