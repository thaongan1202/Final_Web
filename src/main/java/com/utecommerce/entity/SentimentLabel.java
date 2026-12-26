package com.utecommerce.entity;

public enum SentimentLabel {
    POSITIVE("Tích cực", "bg-success-subtle text-success", "bi-emoji-smile"),
    NEGATIVE("Tiêu cực", "bg-danger-subtle text-danger", "bi-emoji-frown"),
    NEUTRAL("Trung tính", "bg-secondary-subtle text-secondary", "bi-emoji-neutral"),
    MIXED("Trái chiều", "bg-warning-subtle text-warning-emphasis", "bi-emoji-expressionless");

    private final String displayName;
    private final String badgeClass;
    private final String iconClass;

    SentimentLabel(String displayName, String badgeClass, String iconClass) {
        this.displayName = displayName;
        this.badgeClass = badgeClass;
        this.iconClass = iconClass;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBadgeClass() {
        return badgeClass;
    }

    public String getIconClass() {
        return iconClass;
    }

    public static SentimentLabel fromString(String value) {
        if (value == null || value.isBlank()) {
            return NEUTRAL;
        }
        try {
            return SentimentLabel.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return NEUTRAL;
        }
    }
}
