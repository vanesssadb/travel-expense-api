package br.com.vanesssadb.travel_expense_api.shared.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração da API externa de câmbio (prefixo {@code exchange-rate}).
 *
 * @param baseUrl URL base da API de câmbio.
 * @param timeout timeout de conexão e de leitura das requisições.
 */
@ConfigurationProperties(prefix = "exchange-rate")
public record ExchangeRateProperties(
        @DefaultValue("https://api.frankfurter.app") String baseUrl,
        @DefaultValue("5s") Duration timeout) {
}
