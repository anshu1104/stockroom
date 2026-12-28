package dev.anshu.inventory.service;

import dev.anshu.inventory.dto.*;
import dev.anshu.inventory.entity.Product;
import dev.anshu.inventory.exception.BusinessException;
import dev.anshu.inventory.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.Set;

import static dev.anshu.inventory.exception.BusinessException.Code.*;

@Service
@Transactional(readOnly = true)
public class ProductService {
    private static final Set<String> SORT_FIELDS = Set.of("id", "sku", "name", "price", "stockQuantity");
    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional
    public ProductResponse create(ProductRequest input) {
        return save(new Product(input.sku(), input.name(), input.description(),
                input.price(), input.stockQuantity()));
    }

    public ProductResponse get(long id) {
        return ProductResponse.from(products.findById(id)
                .orElseThrow(() -> BusinessException.missing("Product", id)));
    }

    @Transactional
    public ProductResponse update(long id, long version, ProductRequest input) {
        Product product = lock(id);
        product.replace(input.sku(), input.name(), input.description(), input.price(),
                input.stockQuantity(), version);
        return save(product);
    }

    private ProductResponse save(Product product) {
        try {
            return ProductResponse.from(products.saveAndFlush(product));
        } catch (DataIntegrityViolationException ex) {
            // A unique constraint also covers two simultaneous inserts of the same SKU.
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new BusinessException(DUPLICATE_SKU, "SKU " + product.getSku() + " already exists");
            }
            throw ex;
        }
    }

    @Transactional
    public void delete(long id) {
        Product product = lock(id);
        try {
            products.delete(product);
            products.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(PRODUCT_IN_USE, "Order history references product " + id);
        }
    }

    private Product lock(long id) {
        return products.lockById(id).orElseThrow(() -> BusinessException.missing("Product", id));
    }

    public PageResponse<ProductResponse> search(String query, int page, int size, String sort, String direction, String stock) {
        if (!SORT_FIELDS.contains(sort)) {
            throw new BusinessException(INVALID_INPUT, "Sort by id, sku, name, price or stockQuantity");
        }
        Sort.Direction order = Sort.Direction.fromOptionalString(direction)
                .orElseThrow(() -> new BusinessException(INVALID_INPUT, "Use asc or desc"));
        Sort sorting = Sort.by(order, sort);
        if (!sort.equals("id")) sorting = sorting.and(Sort.by("id"));
        Pageable pageable = PageRequest.of(page, size, sorting);
        String term = query.strip();
        Page<Product> result = switch (stock) {
            case "all" -> term.isEmpty() ? products.findAll(pageable)
                    : products.search(term, 0, Long.MAX_VALUE, pageable);
            case "in" -> products.search(term, 6, Long.MAX_VALUE, pageable);
            case "low" -> products.search(term, 1, 5, pageable);
            case "out" -> products.search(term, 0, 0, pageable);
            case "attention" -> products.search(term, 0, 5, pageable);
            default -> throw new BusinessException(INVALID_INPUT, "Stock must be all, in, low, out or attention");
        };
        return PageResponse.from(result.map(ProductResponse::from));
    }
}
