# Travel Expense API

API REST para registrar e acompanhar gastos de viagem em múltiplas moedas. Cada viagem tem um orçamento em uma moeda base. Cada gasto é convertido automaticamente para essa moeda usando a cotação do momento do registro, e o resumo mostra quanto do orçamento já foi usado.

## Escopo da v1

- **Viagens:** criar, listar, consultar, editar e excluir.
- **Gastos:** registrar, listar (com filtro por categoria), editar e excluir os gastos de uma viagem.
- **Conversão de moeda:** cada gasto é convertido para a moeda base da viagem por uma API de câmbio externa. A cotação usada fica gravada junto com o gasto.
- **Resumo da viagem:** total gasto, total por categoria, orçamento restante, percentual usado e aviso de orçamento estourado.

## Regras de negócio

| Código | Regra |
|---|---|
| RN01 | Orçamento deve ser maior que zero. |
| RN02 | Data final da viagem não pode ser anterior à inicial. |
| RN03 | Valor do gasto deve ser maior que zero. |
| RN04 | Moedas devem ser códigos ISO 4217 válidos (USD, EUR, BRL, etc.). |
| RN05 | Se a moeda do gasto é igual à moeda base, a cotação é `1` e **não se chama a API**. |
| RN06 | A cotação usada é gravada junto com o gasto e não muda depois. |
| RN07 | Ultrapassar o orçamento **não bloqueia** o gasto, mas o resumo sinaliza. |
| RN08 | Se a API de câmbio falhar, o gasto **não é salvo** e a API responde com erro claro. |

## Stack e arquitetura

Java 21, Spring Boot, PostgreSQL 16, Flyway para as migrations e Docker para subir o banco localmente. O código é organizado por feature (`trip`, `expense`, ...), e não por camada técnica ([ADR-001](docs/decisions/ADR-001-estrutura-pacotes-por-feature.md)).

## Modelo de dados

### `trips`

| Coluna | Tipo | Regras |
|---|---|---|
| `id` | `BIGSERIAL` | PK |
| `name` | `VARCHAR(120)` | obrigatório |
| `destination` | `VARCHAR(120)` | obrigatório |
| `base_currency` | `CHAR(3)` | código ISO 4217 (RN04) |
| `budget` | `NUMERIC(19,2)` | `> 0` (RN01) |
| `start_date` | `DATE` | obrigatório |
| `end_date` | `DATE` | `>= start_date` (RN02) |

### `expenses`

| Coluna | Tipo | Regras |
|---|---|---|
| `id` | `BIGSERIAL` | PK |
| `trip_id` | `BIGINT` | FK para `trips`, `ON DELETE CASCADE` |
| `description` | `VARCHAR(255)` | obrigatório |
| `category` | `VARCHAR(20)` | `FOOD`, `TRANSPORT`, `LODGING`, `LEISURE`, `SHOPPING` ou `OTHER` |
| `original_amount` | `NUMERIC(19,2)` | `> 0` (RN03) |
| `original_currency` | `CHAR(3)` | código ISO 4217 (RN04) |
| `exchange_rate` | `NUMERIC(19,8)` | `> 0`; gravada no registro e não muda depois (RN06) |
| `converted_amount` | `NUMERIC(19,2)` | `> 0`; valor na moeda base da viagem |
| `expense_date` | `DATE` | obrigatório |
| `created_at` | `TIMESTAMPTZ` | preenchido pelo banco |

No Java, todos os valores monetários e cotações usam `BigDecimal`. O schema é versionado com Flyway (`src/main/resources/db/migration`).

## Endpoints da API

```
POST   /api/trips
GET    /api/trips
GET    /api/trips/{id}
PUT    /api/trips/{id}
DELETE /api/trips/{id}

POST   /api/trips/{tripId}/expenses
GET    /api/trips/{tripId}/expenses?category=FOOD
GET    /api/trips/{tripId}/expenses/{id}
PUT    /api/trips/{tripId}/expenses/{id}
DELETE /api/trips/{tripId}/expenses/{id}

GET    /api/trips/{tripId}/summary
```

## Como executar localmente

```bash
docker compose up -d      # sobe o PostgreSQL
./mvnw spring-boot:run    # sobe a API
```

## Fora do escopo da v1

| Item | Motivo |
|---|---|
| Autenticação e múltiplos usuários | A v1 valida o domínio (viagens, gastos, câmbio). Controle de acesso é uma camada à parte, que pode ser adicionada depois sem mudar as regras de negócio. |
| Front-end | O projeto é uma API. O contrato fica documentado via Swagger. |
| IA | Não resolve nenhum problema do escopo atual. |
| Cache distribuído | Não se justifica com um único usuário. Se a API de câmbio falhar, o gasto não é salvo e a API retorna um erro claro. Um cache local curto é a próxima evolução natural. |
| Upload de comprovantes | Exige armazenamento de arquivos, o que não faz parte do problema central. |
| Relatórios em PDF | O resumo em JSON já atende. Gerar documentos é uma feature separada. |

Ideias novas vão para issues com o rótulo `v2`.

As regras de negócio e as decisões técnicas estão documentadas em [`docs/decisions/`](docs/decisions/).
