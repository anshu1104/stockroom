package dev.anshu.inventory.controller;

import dev.anshu.inventory.dto.DashboardResponse;
import dev.anshu.inventory.dto.OrderResponse;
import dev.anshu.inventory.dto.PageResponse;
import dev.anshu.inventory.entity.OrderStatus;
import dev.anshu.inventory.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
@Validated
@Tag(name = "Dashboard")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Inventory totals and daily value of placed orders by creation date in IST")
    public DashboardResponse overview(@RequestParam(defaultValue = "14") @Min(1) @Max(90) int days) {
        return service.overview(days);
    }

    @GetMapping("/orders")
    @Operation(summary = "Browse all orders, optionally filtered by status or customer")
    public PageResponse<OrderResponse> orders(@RequestParam(required = false) @Positive Long customerId,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.listOrders(customerId, status, page, size);
    }
}
