package dev.anshu.inventory.service;

import dev.anshu.inventory.dto.DashboardResponse;
import dev.anshu.inventory.dto.OrderResponse;
import dev.anshu.inventory.dto.PageResponse;
import dev.anshu.inventory.entity.OrderStatus;
import dev.anshu.inventory.repository.DashboardRepository;
import dev.anshu.inventory.repository.OrderRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {
    private final DashboardRepository dashboard;
    private final OrderRepository orders;

    public DashboardService(DashboardRepository dashboard, OrderRepository orders) {
        this.dashboard = dashboard;
        this.orders = orders;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponse overview(int days) {
        return dashboard.summarize(days);
    }

    public PageResponse<OrderResponse> listOrders(Long customerId, OrderStatus status, int page, int size) {
        var request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(orders.search(customerId, status, request).map(OrderResponse::from));
    }
}
