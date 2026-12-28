package dev.anshu.inventory.dto;

import dev.anshu.inventory.entity.Product;
import java.math.BigDecimal;

public record ProductResponse(long id, String sku, String name, String description,
                              BigDecimal price, long stockQuantity, long version) {
    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getSku(), p.getName(), p.getDescription(),
                p.getPrice(), p.getStockQuantity(), p.getVersion());
    }
}
