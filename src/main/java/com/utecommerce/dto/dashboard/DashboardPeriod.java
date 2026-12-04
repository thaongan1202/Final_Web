package com.utecommerce.dto.dashboard;

import lombok.Getter;

@Getter
public enum DashboardPeriod {
    SEVEN_DAYS(7, "7 ngày qua"),
    THIRTY_DAYS(30, "30 ngày qua"),
    THREE_MONTHS(90, "3 tháng qua");

    private final int days;
    private final String label;

    DashboardPeriod(int days, String label) {
        this.days = days;
        this.label = label;
    }
}
