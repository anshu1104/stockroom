package dev.anshu.inventory.exception;

public class BusinessException extends RuntimeException {
    public enum Code {
        NOT_FOUND, INVALID_INPUT, DUPLICATE_SKU, STALE_PRODUCT, PRODUCT_IN_USE,
        INSUFFICIENT_STOCK, INVALID_ORDER_STATE
    }

    private final Code code;

    public BusinessException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }

    public static BusinessException missing(String type, long id) {
        return new BusinessException(Code.NOT_FOUND, type + " " + id + " was not found");
    }
}
