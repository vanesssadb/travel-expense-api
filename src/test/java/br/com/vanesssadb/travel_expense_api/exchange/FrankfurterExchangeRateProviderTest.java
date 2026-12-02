package br.com.vanesssadb.travel_expense_api.exchange;

import br.com.vanesssadb.travel_expense_api.shared.config.ExchangeRateProperties;
import br.com.vanesssadb.travel_expense_api.shared.exception.ExchangeRateUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(FrankfurterExchangeRateProvider.class)
class FrankfurterExchangeRateProviderTest {

    private static final String BASE_URL = "https://api.frankfurter.app";
    private static final String USD_TO_BRL = BASE_URL + "/latest?from=USD&to=BRL";

    /**
     * O RestClientConfig de produção usa RestClient.builder() estático, que o MockRestServiceServer
     * não intercepta. Aqui o bean é criado a partir do RestClient.Builder auto-configurado pelo slice,
     * já vinculado ao servidor mock.
     */
    @TestConfiguration
    @EnableConfigurationProperties(ExchangeRateProperties.class)
    static class Config {
        @Bean
        RestClient exchangeRateRestClient(RestClient.Builder builder, ExchangeRateProperties properties) {
            return builder.baseUrl(properties.baseUrl()).build();
        }
    }

    @Autowired
    private FrankfurterExchangeRateProvider provider;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void getRate_comRespostaValida_deveRetornarTaxaEmBigDecimal() {
        server.expect(requestTo(USD_TO_BRL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"amount":1.0,"base":"USD","date":"2026-12-01","rates":{"BRL":5.4321}}
                        """, MediaType.APPLICATION_JSON));

        BigDecimal rate = provider.getRate("usd", "brl");

        assertThat(rate).isEqualByComparingTo("5.4321");
        server.verify();
    }

    @Test
    void getRate_comErro500_deveLancarExchangeRateUnavailable() {
        server.expect(requestTo(USD_TO_BRL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> provider.getRate("USD", "BRL"))
                .isInstanceOf(ExchangeRateUnavailableException.class);
        server.verify();
    }

    @Test
    void getRate_comErro404_deveLancarExchangeRateUnavailable() {
        server.expect(requestTo(USD_TO_BRL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> provider.getRate("USD", "BRL"))
                .isInstanceOf(ExchangeRateUnavailableException.class);
        server.verify();
    }

    @Test
    void getRate_semTaxaDaMoedaDestino_deveLancarExchangeRateUnavailable() {
        server.expect(requestTo(USD_TO_BRL))
                .andRespond(withSuccess("""
                        {"amount":1.0,"base":"USD","date":"2026-12-01","rates":{"EUR":0.92}}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.getRate("USD", "BRL"))
                .isInstanceOf(ExchangeRateUnavailableException.class)
                .hasMessageContaining("ausente ou inválida");
    }

    @Test
    void getRate_semCampoRates_deveLancarExchangeRateUnavailable() {
        server.expect(requestTo(USD_TO_BRL))
                .andRespond(withSuccess("""
                        {"amount":1.0,"base":"USD","date":"2026-12-01"}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.getRate("USD", "BRL"))
                .isInstanceOf(ExchangeRateUnavailableException.class)
                .hasMessageContaining("Resposta inválida");
    }

    @Test
    void getRate_comMesmaMoeda_deveRetornarUmSemChamadaHttp() {
        assertThat(provider.getRate("BRL", "brl")).isEqualByComparingTo(BigDecimal.ONE);
        server.verify();
    }
}
