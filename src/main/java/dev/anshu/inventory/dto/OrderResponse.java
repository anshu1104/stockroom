package dev.anshu.inventory.dto;

import dev.anshu.inventory.entity.OrderItem;
import dev.anshu.inventory.entity.OrderStatus;
import dev.anshu.inventory.entity.PurchaseOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(long id, long customerId, OrderStatus status, BigDecimal total,
                            Instant createdAt, List<Item> items) {
    public record Item(long productId, String sku, BigDecimal unitPrice, int quantity, BigDecimal subtotal) {
        static Item from(OrderItem line) {
            return new Item(line.getProductId(), line.getSku(), line.getUnitPrice(),
                    line.getQuantity(), line.subtotal());
        }
    }

    public static OrderResponse from(PurchaseOrder order) {
        return new OrderResponse(order.getId(), order.getCustomerId(), order.getStatus(),
                order.getTotal(), order.getCreatedAt(), order.getItems().stream().map(Item::from).toList());
    }
}
