package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.shipper.ShipperStatisticsDTO;
import com.utecommerce.dto.shipper.ShipperTab;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.ShipperService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ShipperServiceImpl implements ShipperService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;

    @Override
    @Transactional(readOnly = true)
    public Page<Order> getOrders(Long shipperId, ShipperTab tab, Pageable pageable) {
        return tab == ShipperTab.POOL
                ? orderRepository.findByShipperIsNullAndStatus(OrderStatus.READY_FOR_PICKUP, pageable)
                : orderRepository.findByShipperIdAndStatusIn(shipperId, tab.getStatuses(), pageable);
    }

    @Override
    @Transactional
    public void claimAndPickUp(Long orderId, Long shipperId) {
        User shipper = userRepository.findById(shipperId)
                .filter(user -> user.getRole() == Role.ROLE_SHIPPER)
                .orElseThrow(() -> BusinessException.forbidden("Chỉ tài khoản shipper mới được nhận đơn."));
        if (orderRepository.claimForShipper(orderId, shipper) != 1) {
            throw BusinessException.conflict("Đơn này vừa được shipper khác nhận hoặc không còn chờ lấy hàng.");
        }
        orderService.updateOrderStatus(orderId, OrderStatus.PICKED_UP, shipperId, "Shipper nhận đơn và đã lấy hàng");
    }

    @Override
    @Transactional(readOnly = true)
    public ShipperStatisticsDTO getStatistics(Long shipperId) {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (Object[] row : orderRepository.countByStatusForShipper(shipperId)) {
            counts.put((OrderStatus) row[0], ((Number) row[1]).longValue());
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long waiting = count(counts, OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP);
        long delivering = count(counts, OrderStatus.PICKED_UP, OrderStatus.SHIPPED);
        // Đơn khách trả hàng sau khi nhận vẫn là một lần giao thành công
        List<OrderStatus> deliveredStatuses =
                List.of(OrderStatus.DELIVERED, OrderStatus.RETURN_REQUESTED, OrderStatus.RETURNED);
        long delivered = count(counts, deliveredStatuses.toArray(OrderStatus[]::new));
        long failed = count(counts, OrderStatus.CANCELLED);
        long finished = delivered + failed;
        double successRate = finished == 0 ? 0 : Math.round(delivered * 1000.0 / finished) / 10.0;
        BigDecimal cod = orderRepository.sumCodCollected(shipperId, deliveredStatuses);
        return new ShipperStatisticsDTO(total, waiting, delivering, delivered, failed, successRate, cod);
    }

    private static long count(Map<OrderStatus, Long> counts, OrderStatus... statuses) {
        long sum = 0;
        for (OrderStatus status : statuses) {
            sum += counts.getOrDefault(status, 0L);
        }
        return sum;
    }
}
