# Retail ERP Community

An early-stage, local-first inventory toolkit for independent retailers and developers learning Spring Boot, Angular and PostgreSQL. This is an independent project; no existing retailer's business records, branding, customer data or credentials are included.

## What works in this MVP

- Register SKUs and product names; browse and search stock.
- Record purchase/receipt and sale/issue quantities.
- Prevent negative stock and integer overflow.
- Keep a recent movement ledger with balances and timestamps.
- Serialize concurrent movements for a SKU with a PostgreSQL row lock inside a transaction.

This is **not** a production ERP. It does not yet implement invoice generation, taxes, payments, authentication, customer records, returns or multi-store access. Do not expose the API to a network or run it against real business data. It binds to loopback only.

## Run locally

Requirements: Java 21, Maven 3.9+, Node 22/npm, Docker Compose, ports 5432/8080/4200 available.

1. Create a strong development database password in the shell environment (do not commit it).
   - Linux/macOS: `export DB_PASSWORD='replace-with-a-unique-password'`
   - Windows PowerShell: `$env:DB_PASSWORD='replace-with-a-unique-password'`
2. Start PostgreSQL: `docker compose up -d --wait`
3. In the same terminal, run the API: `mvn spring-boot:run`
4. In a second terminal, run `npm install` then `npm start`.
5. Open http://localhost:4200. Add a fictional SKU, record a receipt, then a sale.

The Angular development server proxies API calls to the loopback Spring server. The database persists in a named volume; do not delete that volume if you want to keep your test records.

## API

| Method | Path | Purpose |
| --- | --- | --- |
| GET | /api/products | List stock |
| POST | /api/products | Add product, initially zero stock |
| GET | /api/movements | Last 100 stock movements |
| POST | /api/movements | Record purchase or sale |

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

Next priorities: integration tests with PostgreSQL; user roles and authentication; stock adjustments and returns; pagination; accessibility audit; purchase and invoice workflows. Feature proposals and reproducible bug reports are welcome.

See CONTRIBUTING.md for how to contribute and LICENSE for the MIT license.
