package dev.anshu.inventory.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

public record ApiError(
        @Schema(example = "INSUFFICIENT_STOCK") String code,
        @Schema(example = "KB-101 has 1 available, requested 2") String message,
        Map<String, String> fields
) {}
