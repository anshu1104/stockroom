package dev.anshu.inventory.controller;

import dev.anshu.inventory.dto.*;
import dev.anshu.inventory.exception.ApiError;
import dev.anshu.inventory.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/products")
@Validated
@Tag(name = "Products")
@ApiResponse(responseCode = "400", description = "Invalid input", content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "404", description = "Product not found", content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "409", description = "Duplicate SKU, stale edit or referenced product",
        content = @Content(schema = @Schema(implementation = ApiError.class), examples = @ExampleObject(
                value = """
                {"code":"DUPLICATE_SKU","message":"SKU KB-101 already exists","fields":{}}
                """)))
public class ProductController {
    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create a product with a case-insensitive unique SKU")
    @ApiResponse(responseCode = "201", description = "Product created", content = @Content(
            schema = @Schema(implementation = ProductResponse.class), examples = @ExampleObject(value = """
            {"id":1,"sku":"KB-101","name":"USB keyboard","description":"Compact, wired",
             "price":899.50,"stockQuantity":10,"version":0}
            """)))
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        var product = service.create(request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Look up a product and its current version")
    @ApiResponse(responseCode = "200", description = "Product details", useReturnTypeSchema = true)
    public ProductResponse get(@PathVariable @Positive long id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a product using the version from the last read")
    @ApiResponse(responseCode = "200", description = "Updated product", useReturnTypeSchema = true)
    public ProductResponse update(@PathVariable @Positive long id,
                                  @RequestParam @PositiveOrZero long version,
                                  @Valid @RequestBody ProductRequest request) {
        return service.update(id, version, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an unreferenced product")
    @ApiResponse(responseCode = "204", description = "Deleted")
    public void delete(@PathVariable @Positive long id) {
        service.delete(id);
    }

    @GetMapping
    @Operation(summary = "Search by part of a name or SKU, ignoring case")
    @ApiResponse(responseCode = "200", description = "Zero-based results", useReturnTypeSchema = true)
    public PageResponse<ProductResponse> search(
            @RequestParam(defaultValue = "") @Size(max = 120) String q,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "id, sku, name, price or stockQuantity")
            @RequestParam(defaultValue = "id") String sort,
            @Parameter(description = "asc or desc") @RequestParam(defaultValue = "asc") String direction,
            @Parameter(description = "all, in, low, out or attention (0–5 units)")
            @RequestParam(defaultValue = "all") String stock) {
        return service.search(q, page, size, sort, direction, stock);
    }
}
