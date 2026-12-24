# Retail ERP Community

An early-stage, local-first inventory and quotation toolkit for independent retailers and developers learning Spring Boot, Angular and PostgreSQL. This is an independent project; no existing retailer's business records, branding, customer data or credentials are included.

## What works in this MVP

- Register SKUs and product names; browse and search stock.
- Record purchase/receipt and sale/issue quantities.
- Prevent negative stock and integer overflow.
- Keep a recent movement ledger with balances and timestamps.
- Serialize concurrent movements for a SKU with a PostgreSQL row lock inside a transaction.

- Save multi-line pre-tax quotations using integer paise for prices and totals.
- Convert a quotation once into an invoice, atomically deducting stock across all lines; insufficient stock rolls back every movement.
- Protect the local API with a single-user access token, supplied through the environment and held only in browser memory.

This is **not** a production ERP or GST-compliant invoicing system. It does not implement taxes, payment collection, customer records, user roles, audit identities, returns or multi-store access. Do not expose the API to a network or run it against real business data. It binds to loopback only.

## Run locally

Requirements: Java 21, Maven 3.9+, Node 22/npm, Docker Compose, ports 5432/8080/4200 available.

1. Create a strong development database password in the shell environment (do not commit it).
   - Linux/macOS: `export DB_PASSWORD='replace-with-a-unique-password'`
   - Windows PowerShell: `$env:DB_PASSWORD='replace-with-a-unique-password'`
2. Generate a separate random access token (at least 24 characters) and export it as APP_TOKEN in the same terminal. In Linux/macOS use `export APP_TOKEN="$(openssl rand -hex 32)"`; in Windows PowerShell use `$env:APP_TOKEN = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")`. Keep it private; use it to unlock the local UI. No default token is set. Do not commit either credential.
3. Start PostgreSQL: `docker compose up -d --wait`
4. In the same terminal, run the API: `mvn spring-boot:run`
5. In a second terminal, run `npm install` then `npm start`.
6. Open http://localhost:4200 and unlock using APP_TOKEN. Add a fictional SKU, record a receipt, then a sale.

The Angular development server proxies API calls to the loopback Spring server. The database persists in a named volume; do not delete that volume if you want to keep your test records.

## API

| Method | Path | Purpose |
| --- | --- | --- |
| GET | /api/products | List stock |
| POST | /api/products | Add product, initially zero stock |
| GET | /api/movements | Last 100 stock movements |
| POST | /api/movements | Record purchase or sale |
| GET | /api/quotes | List up to 100 quotes |
| POST | /api/quotes | Save an open multi-line quote |
| POST | /api/quotes/{id}/convert | Atomically convert and deduct stock |
| GET | /api/invoices | List up to 100 invoices |

Every API call requires an `Authorization: Bearer <APP_TOKEN>` header. Quotes use pre-tax integer paise, e.g. `{"reference":"DEMO","lines":[{"sku":"DEMO-001","quantity":2,"unitPaise":15000}]}`. The database stores immutable quote lines and one unique invoice per quote.

Example product JSON: `{"sku":"DEMO-001","name":"Sample cotton mat"}`

Example movement JSON: `{"sku":"DEMO-001","kind":"PURCHASE","quantity":5}`

## Tests

No dependencies are needed for the core rules test:

```shell
javac -d target/core-test InventoryCore.java CoreTest.java
java -cp target/core-test community.retail.CoreTest
```

With dependencies available, also run `mvn package` and `npm run build`. For a database smoke test, use the setup above: add a fictional SKU, purchase 5, sell 2, verify stock 3, then attempt to sell 4 and confirm HTTP 409 and unchanged stock. The dependency-free tests do not substitute for an integration test.

## Roadmap

Next priorities: user roles and session management; stock adjustments and returns; pagination; accessibility audit; tax and accounting workflows. GitHub CI runs core checks, builds both apps and checks stock and billing against PostgreSQL. Feature proposals and reproducible bug reports are welcome.

See CONTRIBUTING.md for how to contribute and LICENSE for the MIT license.
