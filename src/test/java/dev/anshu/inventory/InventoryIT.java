package dev.anshu.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.anshu.inventory.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class InventoryIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withUsername("u" + UUID.randomUUID().toString().replace("-", ""))
            .withPassword(UUID.randomUUID().toString());

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired OrderService orders;
    @Autowired TransactionTemplate transactions;

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private String details(String sku, String price, int stock) {
        return """
                {"sku":"%s","name":"Item %s","price":%s,"stockQuantity":%d}
                """.formatted(sku, sku, price, stock);
    }

    private ResultActions send(String url, String payload) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(payload));
    }

    private long product(String sku, String price, int stock) throws Exception {
        return body(send("/api/products", details(sku, price, stock))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))).get("id").asLong();
    }

    private long draft(long customer, long product, int quantity) throws Exception {
        String request = """
                {"customerId":%d,"items":[{"productId":%d,"quantity":%d}]}
                """.formatted(customer, product, quantity);
        return body(send("/api/orders", request).andExpect(status().isCreated())).get("id").asLong();
    }

    private void stock(long id, int expected) throws Exception {
        mvc.perform(get("/api/products/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(expected));
    }

    @Test
    void multiProductQuoteAndCustomerHistoryPreservePriceSnapshot() throws Exception {
        long a = product("QUOTE-A", "899.50", 10);
        long b = product("QUOTE-B", "299", 4);
        var order = body(send("/api/orders", """
                {"customerId":71,"items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":2}]}
                """.formatted(b, a)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.total").value(2098.0)));
        long id = order.get("id").asLong();
        stock(a, 10);
        mvc.perform(put("/api/products/{id}?version=0", a).contentType(MediaType.APPLICATION_JSON)
                .content(details("QUOTE-A", "1000", 10))).andExpect(status().isOk());
        mvc.perform(post("/api/orders/{id}/place", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2098.0));
        stock(a, 8);
        stock(b, 3);
        draft(72, a, 1);
        mvc.perform(get("/api/orders?customerId=71")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].items[0].unitPrice").value(899.5));
        mvc.perform(delete("/api/products/{id}", a)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_IN_USE"));
    }

    @Test
    void insufficientSecondLineRollsBackFirstLineAndOrderState() throws Exception {
        long first = product("ROLL-A", "2", 4);
        long second = product("ROLL-B", "4", 1);
        long id = body(send("/api/orders", """
                {"customerId":81,"items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":3}]}
                """.formatted(second, first)).andExpect(status().isCreated())).get("id").asLong();
        mvc.perform(post("/api/orders/{id}/place", id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        stock(first, 4);
        stock(second, 1);
        mvc.perform(get("/api/orders/{id}", id)).andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void outerTransactionFailureRollsBackEvenFlushedChanges() throws Exception {
        long p = product("TX", "1", 5);
        long order = draft(83, p, 2);
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(tx -> {
            orders.place(order);
            entityManager.flush();
            assertEquals(3L, jdbc.queryForObject("select stock_quantity from products where id=?", Long.class, p));
            throw new IllegalStateException("Simulated failure after flush");
        }));
        stock(p, 5);
        mvc.perform(get("/api/orders/{id}", order)).andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @jakarta.persistence.PersistenceContext
    jakarta.persistence.EntityManager entityManager;

    @Test
    void competingOrdersForLastUnitHaveOneWinner() throws Exception {
        long p = product("LAST", "10", 1);
        long left = draft(90, p, 1);
        long right = draft(91, p, 1);
        race("select id from products where id = ? for update", p, left, right, "place");
        stock(p, 0);
        var states = jdbc.queryForList("select status from orders where id in (?, ?) order by status",
                String.class, left, right);
        assertEquals(List.of("DRAFT", "PLACED"), states);
    }

    @Test
    void concurrentAndRepeatedCancellationRestoreStockExactlyOnce() throws Exception {
        long p = product("RETURN", "20", 6);
        long id = draft(92, p, 4);
        mvc.perform(post("/api/orders/{id}/place", id)).andExpect(status().isOk());
        mvc.perform(post("/api/orders/{id}/place", id)).andExpect(status().isConflict());
        stock(p, 2);
        race("select id from orders where id = ? for update", id, id, id, "cancel");
        mvc.perform(post("/api/orders/{id}/cancel", id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
        stock(p, 6);
    }

    // Hold the contested row until PostgreSQL confirms BOTH requests are blocked.
    // Without a real lock the wait times out, even if the scheduler happens to serialize requests.
    private void race(String lockSql, long row, long left, long right, String action) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first;
            Future<Integer> second;
            try (var blocker = dataSource.getConnection(); var lock = blocker.prepareStatement(lockSql)) {
                blocker.setAutoCommit(false);
                lock.setLong(1, row);
                try (var rows = lock.executeQuery()) {
                    assertTrue(rows.next());
                    first = executor.submit(() -> performAction(left, action));
                    second = executor.submit(() -> performAction(right, action));
                    await().atMost(Duration.ofSeconds(10)).until(() ->
                            jdbc.queryForObject("""
                                    select count(*) from pg_stat_activity
                                    where datname = current_database() and wait_event_type = 'Lock'
                                    """, Integer.class) >= 2);
                } finally {
                    blocker.rollback();
                }
            }
            var statuses = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertEquals(List.of(200, 409), statuses.stream().sorted().toList());
        }
    }

    private int performAction(long orderId, String action) throws Exception {
        return mvc.perform(post("/api/orders/{id}/{action}", orderId, action))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void duplicateSkuSearchPaginationAndDeletion() throws Exception {
        long a = product("FIND-A", "2.50", 2);
        long b = product("FIND-B", "5.99", 2);
        send("/api/products", details("find-A", "7", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SKU"));
        mvc.perform(get("/api/products?q=find-&sort=price&direction=desc&page=1&size=1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value((int) a));
        mvc.perform(delete("/api/products/{id}", b)).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", b)).andExpect(status().isNotFound());
    }

    @Test
    void staleStockEditIsRejected() throws Exception {
        long p = product("VERSION", "10", 5);
        long id = draft(93, p, 2);
        mvc.perform(post("/api/orders/{id}/place", id)).andExpect(status().isOk());
        mvc.perform(put("/api/products/{id}?version=0", p).contentType(MediaType.APPLICATION_JSON)
                .content(details("VERSION", "12", 5))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_PRODUCT"));
        stock(p, 3);
    }

    @Test
    void rejectsBadInputsAndForgedTotals() throws Exception {
        send("/api/products", details("INVALID", "-1", -3)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.price").exists());
        send("/api/orders", """
                {"customerId":1,"items":[{"productId":1,"quantity":0}]}
                """).andExpect(status().isBadRequest());
        send("/api/orders", """
                {"customerId":1,"items":[{"productId":1,"quantity":1}],"total":0}
                """).andExpect(status().isBadRequest());
        send("/api/orders", """
                {"customerId":1,"items":[{"productId":1,"quantity":1.5}]}
                """).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products?size=0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products?sort=bogus")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders")).andExpect(status().isBadRequest());
    }

    @Test
    void openApiExposesBothCommands() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/orders/{id}/place'].post").exists())
                .andExpect(jsonPath("$.paths['/api/orders/{id}/cancel'].post").exists());
    }

    @Test
    void dashboardReflectsStockAndSalesAcrossTheOrderLifecycle() throws Exception {
        long product = product("DASH-UI", "99.50", 7);
        long order = draft(7781, product, 2);
        JsonNode before = body(mvc.perform(get("/api/dashboard?days=7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.daily.length()").value(7)));
        mvc.perform(post("/api/orders/{id}/place", order)).andExpect(status().isOk());
        JsonNode placed = body(mvc.perform(get("/api/dashboard?days=7")).andExpect(status().isOk()));
        assertEquals(before.get("units").asLong()-2, placed.get("units").asLong());
        assertEquals(before.get("lowStock").asLong()+1, placed.get("lowStock").asLong());
        assertEquals(before.get("daily").get(6).get("amount").asDouble()+199,
                placed.get("daily").get(6).get("amount").asDouble(), 0.001);
        mvc.perform(get("/api/dashboard/orders?customerId=7781&status=PLACED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/dashboard/orders")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        mvc.perform(get("/api/products?q=dash-ui&stock=low"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/orders/{id}/cancel", order)).andExpect(status().isOk());
        JsonNode restored = body(mvc.perform(get("/api/dashboard?days=7")).andExpect(status().isOk()));
        assertEquals(before.get("units"), restored.get("units"));
        assertEquals(before.get("daily"), restored.get("daily"));
    }

    @Test
    void dashboardValidatesFiltersAndServesUiAssets() throws Exception {
        mvc.perform(get("/api/dashboard?days=91")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/dashboard/orders?status=UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products?stock=invalid")).andExpect(status().isBadRequest());
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Stockroom")));
        mvc.perform(get("/app.js")).andExpect(status().isOk());
    }
}
