package dev.anshu.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record CreateOrderRequest(
        @NotNull @Positive @Schema(example = "42") Long customerId,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Line> items
) {
    public record Line(
            @NotNull @Positive @Schema(example = "1") Long productId,
            @NotNull @Positive @Max(1000000) @Schema(example = "2") Integer quantity
    ) {}
}
