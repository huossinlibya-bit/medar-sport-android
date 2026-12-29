package com.medarsport.app.model;

public enum MatchStatus {
    LIVE,
    HALFTIME,
    UPCOMING,
    FINISHED;

    public String getLabel(boolean arabic) {
        if (!arabic) {
            switch (this) {
                case LIVE: return "LIVE";
                case HALFTIME: return "HT";
                case FINISHED: return "FT";
                default: return "UPCOMING";
            }
        }
        switch (this) {
            case LIVE: return "مباشرة";
            case HALFTIME: return "استراحة";
            case FINISHED: return "منتهية";
            default: return "قادمة";
        }
    }
}
