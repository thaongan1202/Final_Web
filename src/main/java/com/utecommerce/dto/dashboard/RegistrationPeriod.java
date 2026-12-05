package com.utecommerce.dto.dashboard;

import lombok.Getter;

@Getter
public enum RegistrationPeriod {
    WEEKLY(7, "7 ngày qua"),
    MONTHLY(30, "30 ngày qua");

    private final int days;
    private final String label;

    RegistrationPeriod(int days, String label) {
        this.days = days;
        this.label = label;
    }
}
