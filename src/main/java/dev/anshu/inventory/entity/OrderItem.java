package dev.anshu.inventory.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private PurchaseOrder purchaseOrder;

    // A scalar FK keeps a historical read independent of the live product row.
    private Long productId;
    private String sku;
    @Column(precision = 12, scale = 2)
    private BigDecimal unitPrice;
    private int quantity;

    protected OrderItem() {}

    OrderItem(PurchaseOrder order, Product product, int quantity) {
        this.purchaseOrder = order;
        this.productId = product.getId();
        this.sku = product.getSku();
        this.unitPrice = product.getPrice();
        this.quantity = quantity;
    }

    public BigDecimal subtotal() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }
    public Long getProductId() { return productId; }
    public String getSku() { return sku; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
}
