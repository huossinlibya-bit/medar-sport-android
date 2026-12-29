package com.medarsport.app.model;

import java.util.ArrayList;
import java.util.List;

public class MatchModel {
    public String id;
    public String leagueName;
    public String leagueBadgeUrl;
    public String homeTeam;
    public String awayTeam;
    public String homeBadgeUrl;
    public String awayBadgeUrl;
    public Integer homeScore;
    public Integer awayScore;
    public MatchStatus status = MatchStatus.UPCOMING;
    public long kickoffMillis;
    public String formattedTime24h;
    public List<StreamSource> linkedStreams = new ArrayList<>();
}
