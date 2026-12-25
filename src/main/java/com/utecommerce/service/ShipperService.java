package com.utecommerce.service;

import com.utecommerce.dto.shipper.ShipperStatisticsDTO;
import com.utecommerce.dto.shipper.ShipperTab;
import com.utecommerce.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Phần riêng của shipper; các bước giao hàng dùng OrderService.updateOrderStatus. */
public interface ShipperService {

    Page<Order> getOrders(Long shipperId, ShipperTab tab, Pageable pageable);

    /** Nhận đơn từ kho chung và xác nhận đã lấy hàng (PICKED_UP). */
    void claimAndPickUp(Long orderId, Long shipperId);

    ShipperStatisticsDTO getStatistics(Long shipperId);
}
