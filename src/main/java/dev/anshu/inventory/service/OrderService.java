package dev.anshu.inventory.service;

import dev.anshu.inventory.dto.*;
import dev.anshu.inventory.entity.Product;
import dev.anshu.inventory.entity.PurchaseOrder;
import dev.anshu.inventory.exception.BusinessException;
import dev.anshu.inventory.repository.OrderRepository;
import dev.anshu.inventory.repository.ProductRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.TreeMap;
import java.util.stream.Collectors;

import static dev.anshu.inventory.exception.BusinessException.Code.INVALID_INPUT;

@Service
@Transactional(readOnly = true)
public class OrderService {
    private final OrderRepository orders;
    private final ProductRepository products;

    public OrderService(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    @Transactional
    public OrderResponse create(CreateOrderRequest request) {
        var quantities = new TreeMap<Long, Integer>();
        for (var line : request.items()) {
            if (quantities.putIfAbsent(line.productId(), line.quantity()) != null) {
                throw new BusinessException(INVALID_INPUT, "Combine quantities for product " + line.productId());
            }
        }
        var catalog = products.findAllById(quantities.keySet()).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
        PurchaseOrder order = new PurchaseOrder(request.customerId());
        quantities.forEach((id, quantity) -> {
            Product product = catalog.get(id);
            if (product == null) throw BusinessException.missing("Product", id);
            order.add(product, quantity);
        });
        return OrderResponse.from(orders.save(order));
    }

    @Transactional
    public OrderResponse place(long id) {
        PurchaseOrder order = lockOrder(id);
        order.place(this::lockProduct);
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse cancel(long id) {
        PurchaseOrder order = lockOrder(id);
        order.cancel(this::lockProduct);
        return OrderResponse.from(order);
    }

    private PurchaseOrder lockOrder(long id) {
        return orders.lockById(id).orElseThrow(() -> BusinessException.missing("Order", id));
    }

    private Product lockProduct(long id) {
        return products.lockById(id).orElseThrow(() -> BusinessException.missing("Product", id));
    }

    public OrderResponse get(long id) {
        return OrderResponse.from(orders.findById(id)
                .orElseThrow(() -> BusinessException.missing("Order", id)));
    }

    public PageResponse<OrderResponse> history(long customerId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(orders.findByCustomerId(customerId, pageable).map(OrderResponse::from));
    }
}
