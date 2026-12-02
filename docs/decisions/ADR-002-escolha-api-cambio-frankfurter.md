# ADR-002: Escolha da API de câmbio (Frankfurter)

- **Status:** Aceita
- **Data:** 2026-12-02

## Contexto

Gastos podem ser registrados em moeda diferente da moeda base da viagem. Nesses casos, a API precisa de uma cotação para calcular `convertedAmount`, que é gravada junto com o gasto e não muda depois (RN06). Se a cotação não puder ser obtida, o gasto não é salvo (RN08).

A integração fica atrás da interface `ExchangeRateProvider`, no pacote `exchange` (ver [ADR-001](ADR-001-estrutura-pacotes-por-feature.md)), e é feita com `RestClient`. Falta escolher qual API externa a implementação vai usar. A primeira versão do plano citava a AwesomeAPI (`AwesomeApiExchangeRateProvider`).

Critérios para a escolha:

- acesso sem cadastro nem chave de API, para que qualquer pessoa rode o projeto com `docker compose up`;
- suporte a qualquer par de moedas ISO 4217 usado nos gastos, não só pares com o real;
- formato de resposta simples, que mapeie direto para `BigDecimal`;
- fonte de dados confiável e estável.

## Opções

### 1. AwesomeAPI (economia.awesomeapi.com.br)

- **Prós:** API brasileira, popular em projetos nacionais; cotações atualizadas ao longo do dia; uso básico sem chave.
- **Contras:** foco em pares envolvendo o real (`USD-BRL`, `EUR-BRL`...). Pares cruzados (ex.: `EUR-USD` numa viagem com moeda base em dólar) têm cobertura irregular. A resposta tem chaves dinâmicas por par (`USDBRL`) e valores numéricos como texto (`"bid": "5.43"`), o que exige mais código de mapeamento. Há limites de requisição sem chave, e versões recentes passaram a incentivar o uso de token.

### 2. Frankfurter (api.frankfurter.app)

- **Prós:** gratuita, código aberto, sem chave e sem cadastro. Usa as taxas de referência publicadas pelo Banco Central Europeu (BCE). Converte entre quaisquer moedas suportadas com um único endpoint (`/latest?from=USD&to=BRL`). A resposta é um JSON simples (`{"base","date","rates":{"BRL":5.43}}`), com valores numéricos que mapeiam direto para `Map<String, BigDecimal>`. Pode ser hospedada localmente via Docker, se for preciso.
- **Contras:** as taxas do BCE são publicadas uma vez por dia útil (sem cotação intradiária). Cobre cerca de 30 moedas, então moedas menos comuns não são suportadas. Rejeita `from == to` (tratado no client, que devolve `1`).

### 3. APIs comerciais com chave (ex.: Open Exchange Rates, ExchangeRate-API)

- **Prós:** cobertura ampla de moedas e cotações mais frequentes.
- **Contras:** exigem cadastro e chave, com limites no plano gratuito. Isso complica rodar o projeto do zero e adiciona gestão de segredos, sem ganho real para a v1.

## Decisão

Adotar a **Frankfurter** (opção 2), implementada em `FrankfurterExchangeRateProvider`, que substitui o `AwesomeApiExchangeRateProvider` previsto no plano.

Regras:

1. O `ExpenseService` depende só da interface `ExchangeRateProvider`, nunca da implementação concreta.
2. Quando a moeda do gasto é igual à moeda base, o service usa cotação `1` e não chama o provedor (RN05).
3. Falhas de rede, respostas inválidas ou taxas ausentes viram `ExchangeRateUnavailableException`, que impede o gasto de ser salvo e deve ser traduzida em `503` pelo handler global, previsto para a Etapa 5 (RN08).
4. A cotação obtida é persistida com o gasto e só é buscada de novo se o valor ou a moeda original mudarem na edição (RN06).

## Consequências

**Positivas**

- O projeto roda sem chaves nem segredos, o que simplifica o setup local, o CI e a avaliação.
- Conversão direta entre qualquer par suportado, sem depender de o real ser uma das moedas.
- Mapeamento da resposta simples e seguro com `BigDecimal`, sem conversão de texto.
- Trocar de provedor no futuro exige apenas uma nova implementação de `ExchangeRateProvider`.

**Negativas / riscos**

- Cotação diária, não em tempo real. Isso é aceitável para controle de gastos de viagem, que não exige precisão intradiária.
- Moedas fora da lista do BCE vão falhar com `503`. Mitigação: se surgir demanda, registrar uma issue `v2` para um provedor de fallback.
- Dependência de um serviço gratuito sem SLA. Mitigação: timeouts no `RestClient`, erro claro ao cliente (RN08) e a opção de hospedar a Frankfurter localmente.
