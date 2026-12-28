package dev.anshu.inventory.entity;

import dev.anshu.inventory.exception.BusinessException;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.Locale;

import static dev.anshu.inventory.exception.BusinessException.Code.*;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 48)
    private String sku;
    private String name;
    private String description;
    @Column(precision = 12, scale = 2)
    private BigDecimal price;
    private long stockQuantity;
    @Version
    private long version;

    protected Product() {}

    public Product(String sku, String name, String description, BigDecimal price, long stockQuantity) {
        replace(sku, name, description, price, stockQuantity, 0);
    }

    public void replace(String sku, String name, String description, BigDecimal price,
                        long stockQuantity, long expectedVersion) {
        if (version != expectedVersion) {
            throw new BusinessException(STALE_PRODUCT, "Product changed. Reload it before editing");
        }
        if (stockQuantity < 0 || price.signum() <= 0) {
            throw new BusinessException(INVALID_INPUT, "Stock must be nonnegative and price must be positive");
        }
        this.sku = sku.toUpperCase(Locale.ROOT);
        this.name = name.strip();
        this.description = description == null ? "" : description.strip();
        this.price = price.setScale(2);
        this.stockQuantity = stockQuantity;
    }

    public void deduct(int quantity) {
        requirePositive(quantity);
        if (stockQuantity < quantity) {
            throw new BusinessException(INSUFFICIENT_STOCK,
                    sku + " has " + stockQuantity + " available, requested " + quantity);
        }
        stockQuantity -= quantity;
    }

    public void restore(int quantity) {
        requirePositive(quantity);
        stockQuantity = Math.addExact(stockQuantity, quantity);
    }

    private void requirePositive(int quantity) {
        if (quantity <= 0) throw new BusinessException(INVALID_INPUT, "Quantity must be positive");
    }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public long getStockQuantity() { return stockQuantity; }
    public long getVersion() { return version; }
}
