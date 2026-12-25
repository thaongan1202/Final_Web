package com.utecommerce.dto.shipper;

import java.math.BigDecimal;

public record ShipperStatisticsDTO(
        long totalAssigned,
        long waitingPickup,
        long delivering,
        long delivered,
        long failed,
        double successRate,
        BigDecimal codCollected
) {
}
