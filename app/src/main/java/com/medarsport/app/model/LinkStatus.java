package com.medarsport.app.model;

public enum LinkStatus {
    AVAILABLE("متاح", 0xFF10B981),
    SLOW("بطيء", 0xFFF59E0B),
    UNAVAILABLE("غير متاح", 0xFFEF4444),
    AUTH_REQUIRED("يحتاج إلى تسجيل دخول", 0xFFF97316),
    UNVERIFIABLE("لم يمكن التحقق منه", 0xFF94A3B8);

    public final String arabicLabel;
    public final int color;

    LinkStatus(String arabicLabel, int color) {
        this.arabicLabel = arabicLabel;
        this.color = color;
    }
}
