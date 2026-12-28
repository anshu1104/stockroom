package dev.anshu.inventory;

import dev.anshu.inventory.entity.*;
import dev.anshu.inventory.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static dev.anshu.inventory.exception.BusinessException.Code.*;
import static org.junit.jupiter.api.Assertions.*;

class OrderDomainTest {
    // Stand in for a database-generated identity in these isolated entity tests.
    private Product product(long id, String price, long stock) throws ReflectiveOperationException {
        Product product = new Product("sku-" + id, "Item", null, new BigDecimal(price), stock);
        var field = Product.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(product, id);
        return product;
    }

    @Test
    void quotesAreExactAndUnaffectedByLaterCatalogChanges() throws Exception {
        var first = product(1, "0.10", 10);
        var second = product(2, "1.25", 2);
        var order = new PurchaseOrder(42);
        order.add(first, 3);
        order.add(second, 2);
        first.replace("CHANGED", "Updated", null, BigDecimal.TEN, 10, 0);
        assertEquals(new BigDecimal("2.80"), order.getTotal());
        assertEquals("SKU-1", order.getItems().getFirst().getSku());
        assertEquals(new BigDecimal("0.30"), order.getItems().getFirst().subtotal());
        assertEquals(OrderStatus.DRAFT, order.getStatus());
        assertEquals(10, first.getStockQuantity());
    }

    @Test
    void placingAndCancellingMovesEachProductOnce() throws Exception {
        var catalog = Map.of(1L, product(1, "10", 4), 2L, product(2, "5", 10));
        var order = new PurchaseOrder(42);
        order.add(catalog.get(1L), 4);
        order.add(catalog.get(2L), 1);
        order.place(catalog::get);
        assertEquals(0, catalog.get(1L).getStockQuantity());
        assertEquals(9, catalog.get(2L).getStockQuantity());
        assertEquals(OrderStatus.PLACED, order.getStatus());
        order.cancel(catalog::get);
        assertEquals(4, catalog.get(1L).getStockQuantity());
        assertEquals(10, catalog.get(2L).getStockQuantity());
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    @Test
    void insufficientStockLeavesProductUnchanged() throws Exception {
        var p = product(1, "12", 1);
        var order = new PurchaseOrder(42);
        order.add(p, 2);
        var ex = assertThrows(BusinessException.class, () -> order.place(id -> p));
        assertEquals(INSUFFICIENT_STOCK, ex.code());
        assertEquals(1, p.getStockQuantity());
        assertEquals(OrderStatus.DRAFT, order.getStatus());
    }

    @Test
    void duplicateCancellationNeverRestoresTwice() throws Exception {
        var p = product(1, "12", 3);
        var order = new PurchaseOrder(42);
        order.add(p, 2);
        order.place(id -> p);
        order.cancel(id -> p);
        var ex = assertThrows(BusinessException.class, () -> order.cancel(id -> p));
        assertEquals(INVALID_ORDER_STATE, ex.code());
        assertEquals(3, p.getStockQuantity());
        assertThrows(BusinessException.class, () -> order.place(id -> p));
    }

    @Test
    void draftCannotBeCancelledAndPlacedOrderCannotBePlacedAgain() throws Exception {
        var p = product(1, "12", 3);
        var order = new PurchaseOrder(42);
        order.add(p, 1);
        assertThrows(BusinessException.class, () -> order.cancel(id -> p));
        order.place(id -> p);
        assertThrows(BusinessException.class, () -> order.place(id -> p));
        assertEquals(2, p.getStockQuantity());
    }

    @Test
    void rejectsEmptyOrderAndNonPositiveQuantities() throws Exception {
        var p = product(1, "10", 2);
        var order = new PurchaseOrder(42);
        assertThrows(BusinessException.class, () -> order.place(id -> p));
        assertThrows(BusinessException.class, () -> order.add(p, 0));
        assertThrows(BusinessException.class, () -> p.deduct(-2));
        assertThrows(BusinessException.class, () -> p.restore(-2));
        assertEquals(2, p.getStockQuantity());
    }

    @Test
    void staleEditCannotOverwriteStock() throws Exception {
        var p = product(1, "10", 2);
        var ex = assertThrows(BusinessException.class,
                () -> p.replace("old", "Item", null, BigDecimal.ONE, 500, 9));
        assertEquals(STALE_PRODUCT, ex.code());
        assertEquals(2, p.getStockQuantity());
    }
}
