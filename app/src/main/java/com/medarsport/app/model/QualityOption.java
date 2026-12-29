package com.medarsport.app.model;

public enum QualityOption {
    AUTO("تلقائي AUTO", 0),
    Q360("360p", 360),
    Q480("480p", 480),
    Q720("720p HD", 720),
    Q1080("1080p Full HD", 1080),
    Q2160("2160p 4K", 2160);

    public final String label;
    public final int heightPx;

    QualityOption(String label, int heightPx) {
        this.label = label;
        this.heightPx = heightPx;
    }
}
