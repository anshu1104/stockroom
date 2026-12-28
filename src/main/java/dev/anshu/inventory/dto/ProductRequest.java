package dev.anshu.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,47}")
        @Schema(example = "KB-101") String sku,
        @NotBlank @Size(max = 120) @Schema(example = "USB keyboard") String name,
        @Size(max = 1000) @Schema(example = "Compact, wired") String description,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2)
        @Schema(example = "899.50") BigDecimal price,
        @NotNull @Min(0) @Max(2147483647) @Schema(example = "10") Long stockQuantity
) {}
