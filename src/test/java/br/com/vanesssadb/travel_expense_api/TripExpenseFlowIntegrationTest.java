package br.com.vanesssadb.travel_expense_api;

import static org.hamcrest.Matchers.hasKey;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import br.com.vanesssadb.travel_expense_api.exchange.ExchangeRateProvider;
import br.com.vanesssadb.travel_expense_api.shared.exception.ExchangeRateUnavailableException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Testes de integração ponta a ponta (controller → service → JPA → H2 com Flyway),
 * com o provedor de câmbio substituído por mock para não depender de internet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripExpenseFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ExchangeRateProvider exchangeRateProvider;

    @Test
    void fluxoCompleto_criaViagemGastosEConsultaResumo() throws Exception {
        long tripId = createTrip("1000.00");

        // Gasto na moeda base: cotação 1 e sem chamada ao provedor (RN05).
        mockMvc.perform(post("/api/trips/{id}/expenses", tripId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson("Jantar", "FOOD", "100.00", "BRL")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.exchangeRate").value(1))
                .andExpect(jsonPath("$.convertedAmount").value(100.00));
        verify(exchangeRateProvider, never()).getRate(anyString(), anyString());

        // Gasto em outra moeda: usa a cotação mockada (USD → BRL = 5.50).
        given(exchangeRateProvider.getRate("USD", "BRL")).willReturn(new BigDecimal("5.50"));
        mockMvc.perform(post("/api/trips/{id}/expenses", tripId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson("Táxi", "TRANSPORT", "20.00", "usd")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalCurrency").value("USD"))
                .andExpect(jsonPath("$.exchangeRate").value(5.5))
                .andExpect(jsonPath("$.convertedAmount").value(110.00));

        // Resumo: 100 + 110 = 210 de 1000.
        mockMvc.perform(get("/api/trips/{id}/summary", tripId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(tripId))
                .andExpect(jsonPath("$.baseCurrency").value("BRL"))
                .andExpect(jsonPath("$.totalSpent").value(210.00))
                .andExpect(jsonPath("$.remainingBudget").value(790.00))
                .andExpect(jsonPath("$.percentageUsed").value(21.00))
                .andExpect(jsonPath("$.overBudget").value(false))
                .andExpect(jsonPath("$.byCategory.FOOD").value(100.00))
                .andExpect(jsonPath("$.byCategory.TRANSPORT").value(110.00));
    }

    @Test
    void viagemInexistente_retorna404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/trips/{id}/summary", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"))
                .andExpect(jsonPath("$.detail").value("Viagem não encontrada: id=999999"));
    }

    @Test
    void payloadInvalido_retorna400ComMapaDeErrors() throws Exception {
        mockMvc.perform(post("/api/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","destination":"Rio","baseCurrency":"BR",
                                 "budget":-5,"startDate":"2026-01-10","endDate":"2026-01-15"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Requisição inválida"))
                .andExpect(jsonPath("$.errors", hasKey("name")))
                .andExpect(jsonPath("$.errors", hasKey("baseCurrency")))
                .andExpect(jsonPath("$.errors", hasKey("budget")));
    }

    @Test
    void regraDeNegocioViolada_retorna422() throws Exception {
        long tripId = createTrip("1000.00");

        // RN04: "ZZZ" tem 3 letras (passa na validação do DTO), mas não é ISO 4217.
        mockMvc.perform(post("/api/trips/{id}/expenses", tripId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson("Misterioso", "OTHER", "10.00", "ZZZ")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negócio violada"))
                .andExpect(jsonPath("$.detail").value("Moeda inválida (ISO 4217): ZZZ"));
    }

    @Test
    void falhaNoProvedorDeCambio_retorna503ENaoSalvaOGasto() throws Exception {
        long tripId = createTrip("1000.00");
        given(exchangeRateProvider.getRate("EUR", "BRL"))
                .willThrow(new ExchangeRateUnavailableException("API de câmbio fora do ar"));

        mockMvc.perform(post("/api/trips/{id}/expenses", tripId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseJson("Museu", "LEISURE", "15.00", "EUR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title").value("Cotação indisponível"))
                .andExpect(jsonPath("$.detail").value("API de câmbio fora do ar"));

        // RN08: nada foi persistido.
        mockMvc.perform(get("/api/trips/{id}/expenses", tripId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private long createTrip(String budget) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Férias","destination":"Lisboa","baseCurrency":"BRL",
                                 "budget":%s,"startDate":"2026-03-01","endDate":"2026-03-10"}
                                """.formatted(budget)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asLong();
    }

    private String expenseJson(String description, String category, String amount, String currency) {
        return """
                {"description":"%s","category":"%s","originalAmount":%s,
                 "originalCurrency":"%s","expenseDate":"2026-03-02"}
                """.formatted(description, category, amount, currency);
    }
}
