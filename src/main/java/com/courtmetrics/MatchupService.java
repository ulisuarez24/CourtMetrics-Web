package com.courtmetrics;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;

/** Turns two teams' live data into every number, label and color the dashboard shows. */
@Service
public class MatchupService {
    /** Players with fewer games are left out of rankings, radar scaling and leaders. */
    static final int MIN_GAMES = 5;
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);

    record Game(String date, String opp, boolean home, int pf, int pa) {
        boolean win() {
            return pf > pa;
        }

        int margin() {
            return pf - pa;
        }
    }

    record Line(String name, String position, String headshot, int gp, double min, double pts, double reb,
            double ast, double stl, double blk, double fgPct, double threePct, double ftPct,
            double fga, double threePa, double fta) {}

    record Team(String code, String name, String record, String standing, String logo, String season,
            String source, String updatedAt, List<Game> games, List<Line> players) {}

    /** Table columns: label, getter, decimals. Columns from PTS onward get heat-map colors. */
    /** A stat column. {@code counts} says whether a player has enough volume to be ranked on it. */
    private record Column(String label, ToDoubleFunction<Line> get, boolean percent, java.util.function.Predicate<Line> counts) {
        Column(String label, ToDoubleFunction<Line> get, boolean percent) {
            this(label, get, percent, p -> true);
        }

        boolean ranks(Line p) {
            return p.gp() >= MIN_GAMES && counts.test(p);
        }
    }

    private static final List<Column> COLUMNS = List.of(
            new Column("GP", Line::gp, false),
            new Column("MIN", Line::min, false),
            new Column("PTS", Line::pts, false),
            new Column("REB", Line::reb, false),
            new Column("AST", Line::ast, false),
            new Column("STL", Line::stl, false),
            new Column("BLK", Line::blk, false),
            new Column("FG%", Line::fgPct, true, p -> p.fga() >= 3),
            new Column("3P%", Line::threePct, true, p -> p.threePa() >= 1),
            new Column("FT%", Line::ftPct, true, p -> p.fta() >= 1));
    private static final int FIRST_HEAT_COLUMN = 2;

    private static final List<Column> RADAR = List.of(COLUMNS.get(2), COLUMNS.get(3), COLUMNS.get(4),
            COLUMNS.get(5), COLUMNS.get(6), COLUMNS.get(7), COLUMNS.get(8));

    private static final List<Column> LEADER_STATS = List.of(COLUMNS.get(2), COLUMNS.get(3), COLUMNS.get(4),
            COLUMNS.get(5), COLUMNS.get(6), COLUMNS.get(8));

    private final LiveNbaService liveNbaService;

    public MatchupService(LiveNbaService liveNbaService) {
        this.liveNbaService = liveNbaService;
    }

    public Matchup getMatchup(String codeA, String codeB, int window, String theme) {
        if (codeA.equalsIgnoreCase(codeB)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose two different teams.");
        }
        if (window < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Games window cannot be negative.");
        }
        return build(read(liveNbaService.getTeam(codeA)), read(liveNbaService.getTeam(codeB)), window,
                "light".equals(theme) ? TeamColors.LIGHT_CARD : TeamColors.DARK_CARD);
    }

    static Team read(JsonNode json) {
        List<Game> games = new ArrayList<>();
        for (JsonNode g : json.path("games")) {
            games.add(new Game(g.path("date").asString(), g.path("opp").asString(), g.path("home").asBoolean(),
                    g.path("pf").asInt(), g.path("pa").asInt()));
        }
        List<Line> players = new ArrayList<>();
        for (JsonNode p : json.path("players")) {
            players.add(new Line(p.path("name").asString(), p.path("position").asString(),
                    p.path("headshot").asString(), p.path("gp").asInt(), p.path("min").asDouble(),
                    p.path("pts").asDouble(), p.path("reb").asDouble(), p.path("ast").asDouble(),
                    p.path("stl").asDouble(), p.path("blk").asDouble(), p.path("fgPct").asDouble(),
                    p.path("threePct").asDouble(), p.path("ftPct").asDouble(), p.path("fga").asDouble(),
                    p.path("threePa").asDouble(), p.path("fta").asDouble()));
        }
        return new Team(json.path("code").asString(), json.path("name").asString(), json.path("record").asString(),
                json.path("standing").asString(), json.path("logo").asString(), json.path("season").asString(),
                json.path("source").asString(), json.path("updatedAt").asString(), games, players);
    }

    static Matchup build(Team a, Team b, int window, String background) {
        TeamColors.Palette pa = TeamColors.palette(a.code(), background, null);
        TeamColors.Palette pb = TeamColors.palette(b.code(), background, pa.mark());
        List<Team> teams = List.of(a, b);
        List<TeamColors.Palette> palettes = List.of(pa, pb);
        List<List<Game>> windowed = List.of(lastGames(a.games(), window), lastGames(b.games(), window));

        // The page is only as fresh as its oldest part, and "snapshot" beats "cached" beats "live".
        String updatedAt = a.updatedAt().compareTo(b.updatedAt()) <= 0 ? a.updatedAt() : b.updatedAt();
        String source = worst(a.source(), b.source());

        List<Matchup.TeamCard> cards = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Team t = teams.get(i);
            List<Matchup.FormGame> form = lastGames(t.games(), 10).stream()
                    .map(g -> new Matchup.FormGame(g.win(), describe(t.code(), g)))
                    .toList();
            cards.add(new Matchup.TeamCard(t.code(), t.name(), t.record(), t.standing(), t.logo(),
                    streak(t.games()), form, palettes.get(i)));
        }

        return new Matchup(a.season(), source, updatedAt, window == 0 ? "Full season" : "Last " + window + " games",
                cards, kpis(teams, windowed), trend(teams, windowed), donuts(teams),
                RADAR.stream().map(Column::label).toList(), leaders(teams),
                COLUMNS.stream().map(Column::label).toList(), players(teams, palettes));
    }

    static List<Game> lastGames(List<Game> games, int window) {
        return window == 0 || games.size() <= window ? games : games.subList(games.size() - window, games.size());
    }

    static String streak(List<Game> games) {
        if (games.isEmpty()) {
            return "–";
        }
        boolean last = games.get(games.size() - 1).win();
        int count = 0;
        for (int i = games.size() - 1; i >= 0 && games.get(i).win() == last; i--) {
            count++;
        }
        return (last ? "W" : "L") + count;
    }

    private static String worst(String x, String y) {
        for (String s : List.of("snapshot", "cached")) {
            if (s.equals(x) || s.equals(y)) {
                return s;
            }
        }
        return "live";
    }

    private static String describe(String code, Game g) {
        String day = OffsetDateTime.parse(g.date()).atZoneSameInstant(EASTERN).format(DAY);
        return String.format("%s %s %s · %s: %d-%d %s", code, g.home() ? "vs" : "@", g.opp(), day,
                g.pf(), g.pa(), g.win() ? "W" : "L");
    }

    // ---------- stat cards ----------

    /** A stat card definition: value per game list, formatter, and whether lower is better. */
    private record KpiDef(String label, java.util.function.Function<List<Game>, Double> value,
            java.util.function.BiFunction<Double, List<Game>, String> format, boolean lowerIsBetter) {}

    static List<Matchup.Kpi> kpis(List<Team> teams, List<List<Game>> windowed) {
        List<KpiDef> defs = List.of(
                new KpiDef("Win %", g -> average(g, x -> x.win() ? 100 : 0), (v, g) -> String.format("%.0f%%", v), false),
                new KpiDef("Points / game", g -> average(g, Game::pf), (v, g) -> String.format("%.1f", v), false),
                new KpiDef("Points allowed", g -> average(g, Game::pa), (v, g) -> String.format("%.1f", v), true),
                new KpiDef("Avg. margin", g -> average(g, Game::margin), (v, g) -> signed(v), false),
                new KpiDef("Best win", g -> (double) g.stream().mapToInt(Game::margin).max().orElse(0),
                        (v, g) -> "+" + Math.max(0, v.intValue()), false),
                new KpiDef("Home record", g -> average(g.stream().filter(Game::home).toList(), x -> x.win() ? 1 : 0),
                        (v, g) -> record(g.stream().filter(Game::home).toList()), false),
                new KpiDef("Close games (≤5)", g -> average(close(g), x -> x.win() ? 1 : 0),
                        (v, g) -> record(close(g)), false),
                new KpiDef("Scoring swing (σ)", g -> spread(g), (v, g) -> String.format("%.1f", v), true));

        List<Matchup.Kpi> out = new ArrayList<>();
        for (KpiDef d : defs) {
            double va = d.value().apply(windowed.get(0));
            double vb = d.value().apply(windowed.get(1));
            String leader = va == vb ? "Even"
                    : ((va > vb) != d.lowerIsBetter() ? teams.get(0).code() : teams.get(1).code()) + " leads";
            out.add(new Matchup.Kpi(d.label(), d.format().apply(va, windowed.get(0)),
                    d.format().apply(vb, windowed.get(1)), share(va, vb, d.lowerIsBetter()), leader));
        }
        return out;
    }

    /** Team A's part of the comparison bar, 0-100. Negative values (margins) use a fixed 70/30 split. */
    static double share(double a, double b, boolean lowerIsBetter) {
        if (a == b) {
            return 50;
        }
        if (a < 0 || b < 0) {
            return (a > b) != lowerIsBetter ? 70 : 30;
        }
        double s = (lowerIsBetter ? b : a) / (a + b) * 100;
        return Math.round(s * 10) / 10.0;
    }

    private static List<Game> close(List<Game> games) {
        return games.stream().filter(g -> Math.abs(g.margin()) <= 5).toList();
    }

    private static String record(List<Game> games) {
        long wins = games.stream().filter(Game::win).count();
        return wins + "–" + (games.size() - wins);
    }

    private static double average(List<Game> games, ToDoubleFunction<Game> f) {
        return games.stream().mapToDouble(f).average().orElse(0);
    }

    private static double spread(List<Game> games) {
        double mean = average(games, Game::pf);
        return Math.sqrt(average(games, g -> Math.pow(g.pf() - mean, 2)));
    }

    private static String signed(double v) {
        return (v > 0 ? "+" : "") + String.format("%.1f", v);
    }

    // ---------- charts ----------

    static Matchup.Trend trend(List<Team> teams, List<List<Game>> windowed) {
        int n = Math.max(windowed.get(0).size(), windowed.get(1).size());
        List<String> labels = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            labels.add("G" + i);
        }
        List<Matchup.Series> series = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            List<Game> g = windowed.get(i);
            String code = teams.get(i).code();
            series.add(new Matchup.Series(code, g.stream().map(Game::pf).toList(), g.stream().map(Game::pa).toList(),
                    g.stream().map(Game::margin).toList(), g.stream().map(x -> describe(code, x)).toList()));
        }
        return new Matchup.Trend(labels, series);
    }

    /** Each player's share of total team points (points per game x games played). Top 6, rest grouped. */
    static List<Matchup.Donut> donuts(List<Team> teams) {
        List<Matchup.Donut> out = new ArrayList<>();
        for (Team t : teams) {
            List<Line> byTotal = t.players().stream()
                    .sorted(Comparator.comparingDouble((Line p) -> p.pts() * p.gp()).reversed())
                    .toList();
            double sum = byTotal.stream().mapToDouble(p -> p.pts() * p.gp()).sum();
            List<String> labels = new ArrayList<>();
            List<Double> percents = new ArrayList<>();
            double rest = 0;
            for (int i = 0; i < byTotal.size(); i++) {
                double pct = sum == 0 ? 0 : byTotal.get(i).pts() * byTotal.get(i).gp() / sum * 100;
                if (i < 6) {
                    labels.add(byTotal.get(i).name());
                    percents.add(Math.round(pct * 10) / 10.0);
                } else {
                    rest += pct;
                }
            }
            if (rest > 0) {
                labels.add("Everyone else");
                percents.add(Math.round(rest * 10) / 10.0);
            }
            out.add(new Matchup.Donut(t.code(), byTotal.isEmpty() ? "–" : byTotal.get(0).name(), labels, percents));
        }
        return out;
    }

    static List<Matchup.LeaderRow> leaders(List<Team> teams) {
        List<Matchup.LeaderRow> rows = new ArrayList<>();
        for (Column c : LEADER_STATS) {
            Line[] best = new Line[2];
            for (int i = 0; i < 2; i++) {
                best[i] = teams.get(i).players().stream().filter(c::ranks)
                        .max(Comparator.comparingDouble(c.get())).orElse(null);
            }
            double a = best[0] == null ? -1 : c.get().applyAsDouble(best[0]);
            double b = best[1] == null ? -1 : c.get().applyAsDouble(best[1]);
            rows.add(new Matchup.LeaderRow(c.label(), side(best[0], c, a > b), side(best[1], c, b > a)));
        }
        return rows;
    }

    private static Matchup.LeaderSide side(Line p, Column c, boolean wins) {
        return p == null ? new Matchup.LeaderSide("–", "–", false)
                : new Matchup.LeaderSide(p.name(), format(c, c.get().applyAsDouble(p)), wins);
    }

    private static String format(Column c, double v) {
        if (c.label().equals("GP")) {
            return String.valueOf((int) v);
        }
        return String.format("%.1f", v) + (c.percent() ? "%" : "");
    }

    // ---------- player table + radar ----------

    static List<Matchup.PlayerRow> players(List<Team> teams, List<TeamColors.Palette> palettes) {
        List<Line> everyone = teams.stream().flatMap(t -> t.players().stream()).toList();
        double[] lo = new double[COLUMNS.size()];
        double[] hi = new double[COLUMNS.size()];
        for (int k = 0; k < COLUMNS.size(); k++) {
            Column c = COLUMNS.get(k);
            lo[k] = everyone.stream().filter(c::ranks).mapToDouble(c.get()).min().orElse(0);
            hi[k] = everyone.stream().filter(c::ranks).mapToDouble(c.get()).max().orElse(0);
        }

        List<Matchup.PlayerRow> rows = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String mark = palettes.get(i).mark();
            for (Line p : teams.get(i).players()) {
                List<Matchup.Cell> cells = new ArrayList<>();
                for (int k = 0; k < COLUMNS.size(); k++) {
                    Column c = COLUMNS.get(k);
                    double v = c.get().applyAsDouble(p);
                    String bg = "";
                    String ink = "";
                    if (k >= FIRST_HEAT_COLUMN && c.ranks(p)) {
                        double t = hi[k] == lo[k] ? 0.5 : (v - lo[k]) / (hi[k] - lo[k]);
                        bg = mark + String.format("%02X", Math.round(10 + t * 190));
                        ink = t > 0.6 ? TeamColors.inkOn(mark) : "";
                    }
                    cells.add(new Matchup.Cell(format(c, v).replace("%", ""), v, bg, ink));
                }
                List<Integer> radar = new ArrayList<>();
                List<String> radarText = new ArrayList<>();
                for (Column c : RADAR) {
                    int k = COLUMNS.indexOf(c);
                    double v = c.get().applyAsDouble(p);
                    radar.add(hi[k] <= 0 || !c.ranks(p) ? 0 : (int) Math.min(100, Math.round(v / hi[k] * 100)));
                    radarText.add(format(c, v));
                }
                rows.add(new Matchup.PlayerRow(i, teams.get(i).code(), p.name(), p.position(), p.headshot(),
                        cells, radar, radarText));
            }
        }
        return rows;
    }
}
