package dev.anshu.inventory.controller;

import dev.anshu.inventory.dto.*;
import dev.anshu.inventory.exception.ApiError;
import dev.anshu.inventory.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/orders")
@Validated
@Tag(name = "Orders")
@ApiResponse(responseCode = "400", description = "Invalid input", content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "404", description = "Order or product not found", content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "409", description = "Insufficient stock or invalid order state",
        content = @Content(schema = @Schema(implementation = ApiError.class), examples = @ExampleObject(
                value = """
                {"code":"INSUFFICIENT_STOCK","message":"KB-101 has 1 available, requested 2","fields":{}}
                """)))
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create a draft with price snapshots. No stock is reserved")
    @ApiResponse(responseCode = "201", description = "Draft created", content = @Content(
            schema = @Schema(implementation = OrderResponse.class), examples = @ExampleObject(value = """
            {"id":1,"customerId":42,"status":"DRAFT","total":2098.00,"createdAt":"2026-10-30T10:15:00Z",
             "items":[{"productId":1,"sku":"KB-101","unitPrice":899.50,"quantity":2,"subtotal":1799.00},
                      {"productId":2,"sku":"MS-202","unitPrice":299.00,"quantity":1,"subtotal":299.00}]}
            """)))
    public ResponseEntity<OrderResponse> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(implementation = CreateOrderRequest.class), examples = @ExampleObject(value = """
                    {"customerId":42,"items":[{"productId":1,"quantity":2},{"productId":2,"quantity":1}]}
                    """)))
            @Valid @RequestBody CreateOrderRequest request) {
        var order = service.create(request);
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an order and its line items")
    @ApiResponse(responseCode = "200", description = "Order details", useReturnTypeSchema = true)
    public OrderResponse get(@PathVariable @Positive long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/place")
    @Operation(summary = "Place a draft and deduct stock atomically")
    @ApiResponse(responseCode = "200", description = "Placed order", useReturnTypeSchema = true)
    public OrderResponse place(@PathVariable @Positive long id) {
        return service.place(id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a placed order and return stock once")
    @ApiResponse(responseCode = "200", description = "Cancelled order", useReturnTypeSchema = true)
    public OrderResponse cancel(@PathVariable @Positive long id) {
        return service.cancel(id);
    }

    @GetMapping
    @Operation(summary = "List one customer's orders, newest first")
    @ApiResponse(responseCode = "200", description = "Customer history", useReturnTypeSchema = true)
    public PageResponse<OrderResponse> history(
            @RequestParam @Positive long customerId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.history(customerId, page, size);
    }
}
