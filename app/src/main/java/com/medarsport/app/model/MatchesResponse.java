package com.medarsport.app.model;

import java.util.ArrayList;
import java.util.List;

public class MatchesResponse {
    public List<MatchModel> matches = new ArrayList<>();
    public boolean fromCache = false;
    public long lastUpdatedMillis = 0L;
    public String errorMessage = null;
}
