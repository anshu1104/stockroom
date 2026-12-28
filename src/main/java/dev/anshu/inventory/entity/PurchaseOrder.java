package dev.anshu.inventory.entity;

import dev.anshu.inventory.exception.BusinessException;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

import static dev.anshu.inventory.exception.BusinessException.Code.*;

@Entity
@Table(name = "orders")
public class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long customerId;
    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.DRAFT;
    @Column(precision = 24, scale = 2)
    private BigDecimal total = BigDecimal.ZERO.setScale(2);
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.PERSIST)
    @OrderBy("productId ASC")
    private List<OrderItem> items = new ArrayList<>();

    protected PurchaseOrder() {}

    public PurchaseOrder(long customerId) {
        this.customerId = customerId;
    }

    public void add(Product product, int quantity) {
        requireStatus(OrderStatus.DRAFT);
        if (quantity <= 0) throw new BusinessException(INVALID_INPUT, "Quantity must be positive");
        OrderItem item = new OrderItem(this, product, quantity);
        items.add(item);
        total = total.add(item.subtotal());
    }

    // The service supplies a row-locking lookup. Persisted lines load in product ID order.
    public void place(LongFunction<Product> lockProduct) {
        requireStatus(OrderStatus.DRAFT);
        if (items.isEmpty()) throw new BusinessException(INVALID_INPUT, "An order needs at least one item");
        for (OrderItem item : items) {
            lockProduct.apply(item.getProductId()).deduct(item.getQuantity());
        }
        status = OrderStatus.PLACED;
    }

    public void cancel(LongFunction<Product> lockProduct) {
        requireStatus(OrderStatus.PLACED);
        for (OrderItem item : items) {
            lockProduct.apply(item.getProductId()).restore(item.getQuantity());
        }
        status = OrderStatus.CANCELLED;
    }

    private void requireStatus(OrderStatus expected) {
        if (status != expected) {
            throw new BusinessException(INVALID_ORDER_STATE, "Expected " + expected + " but order is " + status);
        }
    }

    public Long getId() { return id; }
    public long getCustomerId() { return customerId; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotal() { return total; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderItem> getItems() { return List.copyOf(items); }
}
