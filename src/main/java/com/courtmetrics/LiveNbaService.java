package com.courtmetrics;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Live NBA data from ESPN's public site API (no key needed).
 * Order of preference: fresh memory cache, live fetch, stale memory,
 * last copy saved to disk, then the snapshot bundled in resources/nba-snapshot.
 */
@Service
public class LiveNbaService {
    private static final Logger log = LoggerFactory.getLogger(LiveNbaService.class);

    private static final String SITE = "https://site.web.api.espn.com/apis/site/v2/sports/basketball/nba";
    private static final String PLAYERS_URL = "https://site.web.api.espn.com/apis/common/v3/sports/basketball/nba/statistics/byathlete"
            + "?region=us&lang=en&contentorigin=espn&isqualified=false&page=1&limit=1000&sort=offensive.avgPoints%3Adesc";
    private static final Duration FRESH_FOR = Duration.ofMinutes(5);
    private static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(1);

    // ESPN uses different abbreviations for six teams.
    private static final Map<String, String> TO_ESPN = Map.of(
            "GSW", "GS", "NYK", "NY", "SAS", "SA", "NOP", "NO", "UTA", "UTAH", "WAS", "WSH");
    private static final Map<String, String> FROM_ESPN = new HashMap<>();
    static {
        TO_ESPN.forEach((ours, espn) -> FROM_ESPN.put(espn, ours));
    }

    private record Entry(JsonNode value, Instant fetchedAt) {}

    private record Loaded(JsonNode value, Instant fetchedAt, String source) {}

    private final JsonMapper json;
    private final Path cacheDir;
    private final Map<String, Entry> memory = new ConcurrentHashMap<>();
    private final Map<String, Instant> failedAt = new ConcurrentHashMap<>();

    public LiveNbaService(JsonMapper json,
            @Value("${courtmetrics.cache-dir:data/nba-cache}") String cacheDir) {
        this.json = json;
        this.cacheDir = Path.of(cacheDir);
    }

    public ObjectNode getTeam(String rawCode) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        if (!TeamColors.TEAMS.containsKey(code)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown team: " + rawCode);
        }

        String espn = TO_ESPN.getOrDefault(code, code).toLowerCase();
        Loaded schedule = load("schedule-" + code,
                () -> slimSchedule(fetch(SITE + "/teams/" + espn + "/schedule")));
        Loaded players = load("players", () -> slimPlayers(fetch(PLAYERS_URL)));

        ObjectNode out = ((ObjectNode) schedule.value()).deepCopy();
        out.put("code", code);
        JsonNode roster = players.value().path(code);
        out.set("players", roster.isArray() ? roster : json.createArrayNode());
        // The response is only as fresh as its oldest part.
        Loaded oldest = schedule.fetchedAt().isBefore(players.fetchedAt()) ? schedule : players;
        out.put("updatedAt", oldest.fetchedAt().toString());
        out.put("source", rank(schedule.source()) >= rank(players.source()) ? schedule.source() : players.source());
        return out;
    }

    private static int rank(String source) {
        return switch (source) {
            case "live" -> 0;
            case "cached" -> 1;
            default -> 2;
        };
    }

    private Loaded load(String key, Supplier<JsonNode> fetcher) {
        Entry hit = memory.get(key);
        Instant now = Instant.now();
        if (hit != null && hit.fetchedAt().plus(FRESH_FOR).isAfter(now)) {
            return new Loaded(hit.value(), hit.fetchedAt(), "live");
        }

        Instant lastFailure = failedAt.get(key);
        boolean recentlyFailed = lastFailure != null && lastFailure.plus(RETRY_AFTER_FAILURE).isAfter(now);
        if (!recentlyFailed) {
            try {
                Entry fresh = new Entry(fetcher.get(), now);
                memory.put(key, fresh);
                failedAt.remove(key);
                save(key, fresh);
                return new Loaded(fresh.value(), fresh.fetchedAt(), "live");
            } catch (RuntimeException e) {
                failedAt.put(key, now);
                log.warn("Live fetch failed for {}: {}", key, e.getMessage());
            }
        }

        if (hit != null) {
            return new Loaded(hit.value(), hit.fetchedAt(), "cached");
        }
        Entry saved = readSaved(key);
        if (saved != null) {
            memory.put(key, saved);
            return new Loaded(saved.value(), saved.fetchedAt(), "snapshot");
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Live NBA data is unavailable and no saved copy exists yet.");
    }

    private JsonNode fetch(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setConnectTimeout(8_000);
            connection.setReadTimeout(15_000);
            connection.setRequestProperty("User-Agent", "CourtMetrics/1.0");
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IllegalStateException("ESPN returned HTTP " + status);
            }
            try (InputStream body = connection.getInputStream()) {
                return json.readTree(body);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Network error: " + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void save(String key, Entry entry) {
        try {
            Files.createDirectories(cacheDir);
            ObjectNode file = json.createObjectNode();
            file.put("fetchedAt", entry.fetchedAt().toString());
            file.set("value", entry.value());
            json.writeValue(cacheDir.resolve(key + ".json").toFile(), file);
        } catch (RuntimeException | IOException e) {
            log.warn("Could not save {} to disk: {}", key, e.getMessage());
        }
    }

    private Entry readSaved(String key) {
        try {
            Path onDisk = cacheDir.resolve(key + ".json");
            if (Files.exists(onDisk)) {
                return toEntry(json.readTree(onDisk.toFile()));
            }
            try (InputStream bundled = getClass().getResourceAsStream("/nba-snapshot/" + key + ".json")) {
                return bundled == null ? null : toEntry(json.readTree(bundled));
            }
        } catch (RuntimeException | IOException e) {
            log.warn("Could not read saved copy of {}: {}", key, e.getMessage());
            return null;
        }
    }

    private static Entry toEntry(JsonNode file) {
        return new Entry(file.path("value"), Instant.parse(file.path("fetchedAt").asString()));
    }

    private static String ours(String espnCode) {
        return FROM_ESPN.getOrDefault(espnCode, espnCode);
    }

    /** Keeps only completed games: date, opponent, home/away, points for and against. */
    private ObjectNode slimSchedule(JsonNode root) {
        JsonNode team = root.path("team");
        String teamId = team.path("id").asString();
        ObjectNode out = json.createObjectNode();
        out.put("name", team.path("displayName").asString());
        out.put("record", team.path("recordSummary").asString());
        out.put("standing", team.path("standingSummary").asString());
        out.put("logo", team.path("logo").asString());
        out.put("season", root.path("season").path("displayName").asString());
        ArrayNode games = out.putArray("games");

        for (JsonNode event : root.path("events")) {
            JsonNode game = event.path("competitions").path(0);
            if (!game.path("status").path("type").path("completed").asBoolean()) {
                continue;
            }
            JsonNode us = null;
            JsonNode them = null;
            for (JsonNode side : game.path("competitors")) {
                if (side.path("team").path("id").asString().equals(teamId)) {
                    us = side;
                } else {
                    them = side;
                }
            }
            if (us == null || them == null) {
                continue;
            }
            ObjectNode g = games.addObject();
            g.put("date", event.path("date").asString());
            g.put("opp", ours(them.path("team").path("abbreviation").asString()));
            g.put("home", "home".equals(us.path("homeAway").asString()));
            g.put("pf", us.path("score").path("value").asInt());
            g.put("pa", them.path("score").path("value").asInt());
        }
        if (games.isEmpty() && !root.path("events").isArray()) {
            throw new IllegalStateException("Unexpected schedule format");
        }
        return out;
    }

    /** Groups every player's season averages by team code. Percentages stay 0-100. */
    private ObjectNode slimPlayers(JsonNode root) {
        Map<String, Map<String, Integer>> columns = new HashMap<>();
        for (JsonNode category : root.path("categories")) {
            Map<String, Integer> index = new HashMap<>();
            int i = 0;
            for (JsonNode name : category.path("names")) {
                index.put(name.asString(), i++);
            }
            columns.put(category.path("name").asString(), index);
        }
        if (root.path("athletes").isEmpty() || columns.isEmpty()) {
            throw new IllegalStateException("Unexpected player stats format");
        }

        ObjectNode byTeam = json.createObjectNode();
        for (JsonNode row : root.path("athletes")) {
            JsonNode athlete = row.path("athlete");
            Map<String, JsonNode> values = new HashMap<>();
            for (JsonNode category : row.path("categories")) {
                values.put(category.path("name").asString(), category.path("values"));
            }
            StatReader stat = (cat, name) -> {
                Integer i = columns.getOrDefault(cat, Map.of()).get(name);
                JsonNode list = values.get(cat);
                return i == null || list == null ? 0 : Math.round(list.path(i).asDouble() * 10) / 10.0;
            };
            if (stat.get("general", "gamesPlayed") == 0) {
                continue;
            }
            String team = ours(athlete.path("teamShortName").asString());
            ArrayNode list = byTeam.has(team) ? (ArrayNode) byTeam.get(team) : byTeam.putArray(team);
            ObjectNode p = list.addObject();
            p.put("name", athlete.path("displayName").asString());
            p.put("position", athlete.path("position").path("abbreviation").asString());
            p.put("headshot", athlete.path("headshot").path("href").asString());
            p.put("gp", (int) stat.get("general", "gamesPlayed"));
            p.put("min", stat.get("general", "avgMinutes"));
            p.put("pts", stat.get("offensive", "avgPoints"));
            p.put("reb", stat.get("general", "avgRebounds"));
            p.put("ast", stat.get("offensive", "avgAssists"));
            p.put("stl", stat.get("defensive", "avgSteals"));
            p.put("blk", stat.get("defensive", "avgBlocks"));
            p.put("tov", stat.get("offensive", "avgTurnovers"));
            p.put("fgPct", stat.get("offensive", "fieldGoalPct"));
            p.put("threePct", stat.get("offensive", "threePointFieldGoalPct"));
            p.put("ftPct", stat.get("offensive", "freeThrowPct"));
            p.put("fga", stat.get("offensive", "avgFieldGoalsAttempted"));
            p.put("threePa", stat.get("offensive", "avgThreePointFieldGoalsAttempted"));
            p.put("fta", stat.get("offensive", "avgFreeThrowsAttempted"));
        }
        return byTeam;
    }

    @FunctionalInterface
    private interface StatReader {
        double get(String category, String name);
    }
}
