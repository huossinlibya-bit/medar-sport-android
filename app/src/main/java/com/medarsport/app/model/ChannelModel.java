package com.medarsport.app.model;

import java.util.ArrayList;
import java.util.List;

public class ChannelModel {
    public String id;
    public String name;
    public String logoUrl;
    public String category;
    public String primaryUrl;
    public String backupUrl1;
    public String backupUrl2;
    public String notes;
    public boolean rightsConfirmed;
    public boolean favorite;

    public List<StreamSource> toStreamSources() {
        List<StreamSource> list = new ArrayList<>();
        if (primaryUrl != null && !primaryUrl.trim().isEmpty()) {
            list.add(new StreamSource("المصدر الرئيسي", primaryUrl.trim()));
        }
        if (backupUrl1 != null && !backupUrl1.trim().isEmpty()) {
            list.add(new StreamSource("المصدر الاحتياطي الأول", backupUrl1.trim()));
        }
        if (backupUrl2 != null && !backupUrl2.trim().isEmpty()) {
            list.add(new StreamSource("المصدر الاحتياطي الثاني", backupUrl2.trim()));
        }
        return list;
    }
}
