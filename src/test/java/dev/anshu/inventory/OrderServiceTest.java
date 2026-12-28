package dev.anshu.inventory;

import dev.anshu.inventory.dto.CreateOrderRequest;
import dev.anshu.inventory.dto.CreateOrderRequest.Line;
import dev.anshu.inventory.entity.Product;
import dev.anshu.inventory.entity.PurchaseOrder;
import dev.anshu.inventory.exception.BusinessException;
import dev.anshu.inventory.repository.*;
import dev.anshu.inventory.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static dev.anshu.inventory.exception.BusinessException.Code.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock OrderRepository orders;
    @Mock ProductRepository products;
    @InjectMocks OrderService service;

    @Test
    void duplicateLinesAreRejectedBeforeReadingStock() {
        var request = new CreateOrderRequest(42L, List.of(new Line(1L, 1), new Line(1L, 2)));
        assertEquals(INVALID_INPUT, assertThrows(BusinessException.class, () -> service.create(request)).code());
        verifyNoInteractions(products, orders);
    }

    @Test
    void missingProductDoesNotPersistPartialDraft() {
        var request = new CreateOrderRequest(42L, List.of(new Line(5L, 1)));
        when(products.findAllById(any())).thenReturn(List.of());
        assertEquals(NOT_FOUND, assertThrows(BusinessException.class, () -> service.create(request)).code());
        verifyNoInteractions(orders);
    }

    @Test
    void orderLockPrecedesProductLocksAndProductsAreSorted() {
        Product a = new Product("A", "First", null, BigDecimal.TEN, 3);
        Product b = new Product("B", "Second", null, BigDecimal.ONE, 4);
        ReflectionTestUtils.setField(a, "id", 1L);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(products.findAllById(any())).thenReturn(List.of(b, a));
        when(orders.save(any(PurchaseOrder.class))).thenAnswer(invocation -> {
            PurchaseOrder order = invocation.getArgument(0);
            ReflectionTestUtils.setField(order, "id", 8L);
            return order;
        });
        var request = new CreateOrderRequest(42L, List.of(new Line(2L, 1), new Line(1L, 2)));
        var response = service.create(request);
        assertEquals(new BigDecimal("21.00"), response.total());
        ArgumentCaptor<PurchaseOrder> saved = ArgumentCaptor.forClass(PurchaseOrder.class);
        verify(orders).save(saved.capture());
        when(orders.lockById(8)).thenReturn(Optional.of(saved.getValue()));
        when(products.lockById(1)).thenReturn(Optional.of(a));
        when(products.lockById(2)).thenReturn(Optional.of(b));

        service.place(8);

        InOrder sequence = inOrder(orders, products);
        sequence.verify(orders).lockById(8);
        sequence.verify(products).lockById(1);
        sequence.verify(products).lockById(2);
        assertEquals(1, a.getStockQuantity());
        assertEquals(3, b.getStockQuantity());
    }
}
