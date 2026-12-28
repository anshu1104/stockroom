# Implementation walkthrough

1. **Start with the schema.** [V1__inventory.sql](../src/main/resources/db/migration/V1__inventory.sql) creates keys, checks and indexes. Hibernate validates the mapping at startup. Add a new migration for later changes so an existing database can upgrade.
2. **Read the entities.** [Product](../src/main/java/dev/anshu/inventory/entity/Product.java) owns stock changes. [PurchaseOrder](../src/main/java/dev/anshu/inventory/entity/PurchaseOrder.java) checks legal transitions and totals. Each [OrderItem](../src/main/java/dev/anshu/inventory/entity/OrderItem.java) copies the current SKU and unit price.
3. **Trace the request.** [OrderController](../src/main/java/dev/anshu/inventory/controller/OrderController.java) validates [CreateOrderRequest](../src/main/java/dev/anshu/inventory/dto/CreateOrderRequest.java). A client supplies a customer ID and product quantities. Unknown JSON fields such as `total` and fractional quantities are rejected.
4. **Build a draft.** [OrderService.create](../src/main/java/dev/anshu/inventory/service/OrderService.java) rejects repeated product IDs, loads the catalog in one query and visits IDs in ascending order. Multiplication and addition use `BigDecimal`. The order and its items persist together.
5. **Place or cancel.** [OrderRepository](../src/main/java/dev/anshu/inventory/repository/OrderRepository.java) locks the order. The service passes a locking lookup from [ProductRepository](../src/main/java/dev/anshu/inventory/repository/ProductRepository.java) to the order. Each stock change uses the same transaction. JPA tracks changes to managed entities and writes them on flush.
6. **Protect catalog edits.** [ProductService](../src/main/java/dev/anshu/inventory/service/ProductService.java) compares the submitted version with the locked product. A stale PUT gets a conflict. A database uniqueness violation also returns a conflict, even when two requests tried the same SKU concurrently.
7. **Return a stable API.** Response records contain selected fields and subtotals. The service maps them inside the transaction, so serialization cannot trigger lazy database queries. [ApiExceptionHandler](../src/main/java/dev/anshu/inventory/exception/ApiExceptionHandler.java) converts errors to JSON.
8. **Prove the behavior.** Read the domain tests first, then the Mockito tests, then the PostgreSQL tests. The final layer checks real commits, rollbacks and competing transactions.

## Concurrency questions

**What happens if two orders compete for one item?** Imagine one keyboard left. Both customers can create a draft because drafts reserve nothing. At placement each request locks its own order, then attempts a pessimistic write lock on the same product. Under PostgreSQL's default Read Committed isolation the second writer waits for the first transaction. If the first commits, the second reads zero and gets HTTP 409. If the first rolls back, the second can still buy the keyboard.

| Time | Transaction A | Transaction B | Committed stock |
| --- | --- | --- | ---: |
| 1 | Locks the product and reads 1 | Locks its own order | 1 |
| 2 | Deducts 1 inside its transaction | Waits for the product | 1 |
| 3 | Commits and releases the lock | Locks the product and reads 0 | 0 |
| 4 | Returns 200 | Throws an insufficient stock error and rolls back | 0 |

**Why use both a transaction and a lock?** A transaction makes all writes succeed or fail together. A lock controls who may read a row for modification while another order is changing it. Relying only on a Java `synchronized` method would leave separate JVMs uncoordinated.

**What if only the last item is unavailable?** A runtime `BusinessException` exits the transactional service method. Spring rolls back earlier deductions and keeps the order in `DRAFT`. A flush sends SQL to the database. A commit makes the transaction permanent. The integration tests exercise both failure during placement and failure after an explicit flush.

**Why lock the order first?** Two cancellation requests must serialize on that row. The first sees `PLACED`, restores all quantities and commits `CANCELLED`. The next sees `CANCELLED` and returns 409 before accessing products. Repeated calls have the same final stock but may have different HTTP responses. Placing twice is also blocked.

**How do you reduce deadlocks?** Order lines are sorted using a `TreeMap` on creation and JPA `@OrderBy` on reload. Orders for [2, 1] and [1, 2] both request product 1 before 2. This removes the circular wait caused by inconsistent product ordering. Each lock can still introduce delay under high demand.

**Why use a product version too?** An editor might read stock 10, then a customer buys 2. A later PUT based on that old screen could overwrite 8 with 10 even if the PUT acquires a lock. The client's version must match the current `@Version` value. Fetch the latest version and reconcile before editing.

**What are the trade-offs?** Drafts keep quoted prices indefinitely and cannot be cancelled before placement. This keeps the state machine small. A larger shop might add expiring quotes, draft deletion, SKU archival, authentication and an inventory audit log. Client retries of draft creation can create separate orders. An idempotency key would help there.

### A 30-second project walkthrough

> I built a Spring Boot API where the server prices a multi-item order and stores the quote. The main challenge was selling the last item safely. I put placement and cancellation in transactions, locked the order first, then locked products in a consistent order. That also prevents a repeated cancellation from adding stock twice. My integration tests use PostgreSQL and deliberately hold a row lock until two requests are waiting, so I can check how the application handles real contention.

[Return to Stockroom](../README.md)
