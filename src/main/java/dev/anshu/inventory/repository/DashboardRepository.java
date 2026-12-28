package dev.anshu.inventory.repository;

import dev.anshu.inventory.dto.DashboardResponse;
import dev.anshu.inventory.dto.DashboardResponse.DailySales;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

@Repository
public class DashboardRepository {
    private final JdbcTemplate jdbc;

    public DashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Generate every calendar day so a day without orders is displayed as zero.
    public DashboardResponse summarize(int days) {
        var series = jdbc.query("""
                WITH calendar AS (
                    SELECT (now() AT TIME ZONE 'Asia/Kolkata')::date - n AS day
                    FROM generate_series(0, ? - 1) AS offsets(n)
                )
                SELECT c.day, coalesce(sum(o.total), 0) AS amount, count(o.id) AS orders
                FROM calendar c
                LEFT JOIN orders o ON o.status = 'PLACED'
                    AND o.created_at >= (c.day::timestamp AT TIME ZONE 'Asia/Kolkata')
                    AND o.created_at < ((c.day + 1)::timestamp AT TIME ZONE 'Asia/Kolkata')
                GROUP BY c.day ORDER BY c.day
                """, (rs, row) -> new DailySales(rs.getObject("day", LocalDate.class),
                rs.getBigDecimal("amount"), rs.getLong("orders")), days);

        return jdbc.queryForObject("""
                SELECT count(*) AS products, coalesce(sum(stock_quantity), 0) AS units,
                       coalesce(sum(price * stock_quantity), 0) AS inventory_value,
                       count(*) FILTER (WHERE stock_quantity BETWEEN 1 AND 5) AS low_stock,
                       count(*) FILTER (WHERE stock_quantity = 0) AS out_of_stock,
                       (SELECT count(*) FROM orders) AS orders,
                       (SELECT count(*) FROM orders WHERE status = 'DRAFT') AS drafts
                FROM products
                """, (rs, row) -> new DashboardResponse(rs.getLong("products"), rs.getLong("units"),
                rs.getBigDecimal("inventory_value"), rs.getLong("low_stock"), rs.getLong("out_of_stock"),
                rs.getLong("orders"), rs.getLong("drafts"), series));
    }
}
