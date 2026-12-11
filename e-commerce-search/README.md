# e-commerce-search

Product search demo: React + Tailwind (`search-frontend`, port 5179) and Spring Boot + PostgreSQL (`search-backend`, port 8099).

```bash
cd search-backend && docker compose up -d && ./gradlew bootRun   # Postgres on host port 5434
cd search-frontend && npm install && npm run dev
```

`GET /api/products/search?q=&categoryId=&minPrice=&maxPrice=&tags=a&tags=b&color=&attributes=&sort=relevance|price_asc|price_desc`
builds its SQL dynamically (see `ProductSearchRepository`), omitting unused filters so PostgreSQL can use
`idx_products_category_price` (B-tree) and the GIN indexes on `tags`, `attributes` and `search_vector`.
Swagger UI: http://localhost:8099/swagger-ui.html

## Decision: problem / alternatives / chosen approach

- **Problem:** Product search must combine relevance, filters, sorting, and faceted JSON/tag attributes without
  forcing the demo to provision a separate search cluster.
- **Alternatives:** Exact `LIKE` queries, an external search engine, or maintaining manually assembled search records.
- **Chosen approach:** Generate weighted PostgreSQL full-text vectors and pair B-tree/GIN indexes with a repository
  that emits only the filters supplied by the caller.

```mermaid
flowchart LR
  UI[React UI] --> C[ProductController] --> S[ProductSearchService] --> R[ProductSearchRepository] --> PG[(PostgreSQL)]
```

## How `search_vector` is calculated

`search_vector` is a generated column (see `V1__create_products.sql`):

```sql
setweight(to_tsvector('english', coalesce(name, '')), 'A') ||
setweight(to_tsvector('english', coalesce(description, '')), 'B')
```

Example: the first seeded product, `AeroSound Pro Headphones` / `Over-ear wireless headphones with active noise
cancelling and 30 hour battery life.`, is stored as:

```
'30':14B 'activ':10B 'aerosound':1A 'batteri':16B 'cancel':12B 'ear':6B 'headphon':3A,8B 'hour':15B
'life':17B 'nois':11B 'over-ear':4B 'pro':2A 'wireless':7B
```

```mermaid
flowchart LR
  N[name] -->|to_tsvector english| NV[lexemes + positions] -->|setweight A| A[weight A]
  D[description] -->|to_tsvector english| DV[lexemes + positions] -->|setweight B| B[weight B]
  A --> C[concatenate: description positions shifted]
  B --> C --> SV[(search_vector + GIN index)]
```

### 1. `to_tsvector('english', text)`

1. **Tokenise** – split into words/numbers and drop punctuation. A hyphenated word yields the compound token and its
   parts (`over-ear`, `over`, `ear`).
2. **Remove stop words** – common words (`with`, `and`, `over`) are not stored, but they still consume a position
   number.
3. **Stem to lexemes** – lowercase and reduce to a root: `Headphones` → `headphon`, `active` → `activ`,
   `cancelling` → `cancel`, `noise` → `nois`, `battery` → `batteri`.

Each lexeme records its 1-based position in the text:

| Name pos | Lexeme | Description pos | Token → lexeme |
|---|---|---|---|
| 1 | `aerosound` | 1 | Over-ear → `over-ear` |
| 2 | `pro` | 2 | over → stop word, dropped |
| 3 | `headphon` | 3 | ear → `ear` |
| | | 4 | wireless → `wireless` |
| | | 5 | headphones → `headphon` |
| | | 6 | with → stop word, dropped |
| | | 7 | active → `activ` |
| | | 8 | noise → `nois` |
| | | 9 | cancelling → `cancel` |
| | | 10 | and → stop word, dropped |
| | | 11 | 30 → `30` |
| | | 12 | hour → `hour` |
| | | 13 | battery → `batteri` |
| | | 14 | life → `life` |

### 2. `setweight(vector, 'A' | 'B')`

Labels every lexeme in the vector with a weight (A highest … D lowest). Name matches get `A`, description matches
get `B`, hence `aerosound:1A` and `batteri:16B`.

### 3. `||` concatenation

Concatenating two tsvectors shifts the positions of the right-hand one by the highest position of the left-hand one.
The name ends at position 3, so description position 1 becomes 4 (`over-ear:4B`), 4 becomes 7 (`wireless:7B`), and
14 becomes 17 (`life:17B`). `headphon` occurs in both parts, so the entries merge into `headphon:3A,8B`
(name position 3; description position 5 + 3 = 8).

### Querying and ranking

`websearch_to_tsquery('english', 'cancelling headphones')` is stemmed the same way (`'cancel' & 'headphon'`), so
`search_vector @@ query` matches regardless of word form, using the GIN index `idx_products_search`.
`ts_rank` weights lexemes by their label (defaults: A = 1.0, B = 0.4, C = 0.2, D = 0.1), so a product with the term
in its name ranks above one that only mentions it in the description.

To inspect the tokenisation yourself:

```sql
SELECT * FROM ts_debug('english', 'Over-ear wireless headphones with active noise cancelling and 30 hour battery life.');
SELECT search_vector FROM products WHERE id = 1;
```
