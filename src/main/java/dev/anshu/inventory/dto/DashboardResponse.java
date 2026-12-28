package dev.anshu.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardResponse(long products, long units, BigDecimal inventoryValue,
                                long lowStock, long outOfStock, long orders, long drafts,
                                List<DailySales> daily) {
    public record DailySales(LocalDate date, BigDecimal amount, long count) {}
}
