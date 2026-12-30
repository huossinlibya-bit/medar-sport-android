package com.medarsport.app;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.data.LinkCheckerService;
import com.medarsport.app.data.MatchesRepository;
import com.medarsport.app.data.StreamsConfigRepository;
import com.medarsport.app.model.LinkCheckResult;
import com.medarsport.app.model.LinkStatus;
import com.medarsport.app.model.MatchModel;
import com.medarsport.app.model.MatchStatus;
import com.medarsport.app.model.StreamSource;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MedarSportTests {

    @Test
    public void testStreamsJsonParsingAndMatchLinking() {
        String streamsJson = "{\n"
                + "  \"channels\": [{\n"
                + "    \"id\": \"ch_1\",\n"
                + "    \"name\": \"قناة رياضية\",\n"
                + "    \"streams\": [\n"
                + "      {\"name\": \"رئيسي\", \"url\": \"https://example.com/master.m3u8\"},\n"
                + "      {\"name\": \"احتياطي\", \"url\": \"https://example.com/backup.m3u8\"}\n"
                + "    ]\n"
                + "  }],\n"
                + "  \"matches\": [{\"matchId\": \"1002\", \"channelIds\": [\"ch_1\"]}]\n"
                + "}";

        Map<String, List<StreamSource>> map = StreamsConfigRepository.parseStreamsJson(streamsJson);
        assertTrue(map.containsKey("1002"));
        assertEquals(2, map.get("1002").size());

        String eventsJson = "{\"events\": ["
                + "{\"idEvent\":\"1001\",\"strLeague\":\"Spanish La Liga\",\"strHomeTeam\":\"Real Madrid\",\"strAwayTeam\":\"Barcelona\",\"intHomeScore\":null,\"intAwayScore\":null,\"strStatus\":\"Not Started\",\"strTimestamp\":\"2026-12-29T19:00:00\"},"
                + "{\"idEvent\":\"1002\",\"strLeague\":\"Premier League\",\"strHomeTeam\":\"Liverpool\",\"strAwayTeam\":\"Arsenal\",\"intHomeScore\":\"2\",\"intAwayScore\":\"1\",\"strStatus\":\"2H\",\"strTimestamp\":\"2026-12-29T18:00:00\"}"
                + "]}";

        List<MatchModel> matches = MatchesRepository.parseMatchesJson(
                eventsJson, AppConfig.PROVIDER_THESPORTSDB, true, map);

        assertEquals(2, matches.size());
        // LIVE match (1002) must be sorted first!
        assertEquals("1002", matches.get(0).id);
        assertEquals(MatchStatus.LIVE, matches.get(0).status);
        assertEquals("ليفربول", matches.get(0).homeTeam);
        assertEquals("أرسنال", matches.get(0).awayTeam);
        assertEquals(2, matches.get(0).linkedStreams.size());

        // Upcoming match (1001) at 19:00 UTC -> 21:00 Africa/Tripoli (UTC+2)
        assertEquals("1001", matches.get(1).id);
        assertEquals("ريال مدريد", matches.get(1).homeTeam);
        assertEquals("21:00", matches.get(1).formattedTime24h);
    }

    @Test
    public void testLinkCheckerRejectsNonHttps() {
        LinkCheckResult res = LinkCheckerService.checkStreamUrl("http://example.com/live.m3u8");
        assertEquals(LinkStatus.UNAVAILABLE, res.status);
        assertFalse(res.details.isEmpty());
    }

    @Test
    public void testM3uParsing() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-logo=\"https://example.com/logo.png\" group-title=\"Sports\",قناة رياضية\n"
                + "https://example.com/sport.m3u8\n"
                + "#EXTINF:-1,قناة عربية\n"
                + "http://insecure.example.com/skip.m3u8\n";
        List<com.medarsport.app.model.ChannelModel> parsed =
                com.medarsport.app.data.M3uPlaylistService.parseM3u(m3u, "رياضة");
        assertEquals(1, parsed.size());
        assertEquals("قناة رياضية", parsed.get(0).name);
        assertEquals("https://example.com/logo.png", parsed.get(0).logoUrl);
        assertEquals("Sports", parsed.get(0).category);
        assertEquals("https://example.com/sport.m3u8", parsed.get(0).primaryUrl);
    }

    @Test
    public void testEspnMatchesParsing() {
        String espnJson = "{\"events\":[{\"id\":\"401878730\",\"date\":\"2026-12-30T19:30Z\","
                + "\"season\":{\"slug\":\"2026-27-english-premier-league\"},"
                + "\"status\":{\"type\":{\"state\":\"pre\",\"name\":\"STATUS_SCHEDULED\"}},"
                + "\"competitions\":[{\"competitors\":["
                + "{\"homeAway\":\"home\",\"score\":\"0\",\"team\":{\"displayName\":\"Arsenal\",\"logo\":\"https://a.espncdn.com/ars.png\"}},"
                + "{\"homeAway\":\"away\",\"score\":\"0\",\"team\":{\"displayName\":\"Chelsea\",\"logo\":\"https://a.espncdn.com/che.png\"}}"
                + "]}]}]}";
        List<MatchModel> list = MatchesRepository.parseMatchesJson(
                espnJson, AppConfig.PROVIDER_ESPN, true, null);
        assertEquals(1, list.size());
        assertEquals("الدوري الإنجليزي الممتاز", list.get(0).leagueName);
        assertEquals("أرسنال", list.get(0).homeTeam);
        assertEquals("تشيلسي", list.get(0).awayTeam);
        assertEquals("21:30", list.get(0).formattedTime24h);
        assertEquals(MatchStatus.UPCOMING, list.get(0).status);
    }
}
