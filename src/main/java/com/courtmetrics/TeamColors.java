package com.courtmetrics;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Official colors for all 30 NBA teams, plus contrast math so every color stays readable. */
public final class TeamColors {

    public record Team(String code, String name, String primary, String secondary) {}

    /** Colors for one team on one background: chart marks need 3:1 contrast, text needs 4.5:1. */
    public record Palette(String primary, String secondary, String mark, String text) {}

    public static final String DARK_CARD = "#121826";
    public static final String LIGHT_CARD = "#FFFFFF";

    private static final List<Team> ALL = List.of(
            new Team("ATL", "Atlanta Hawks", "#E03A3E", "#C1D32F"),
            new Team("BOS", "Boston Celtics", "#007A33", "#BA9653"),
            new Team("BKN", "Brooklyn Nets", "#000000", "#FFFFFF"),
            new Team("CHA", "Charlotte Hornets", "#1D1160", "#00788C"),
            new Team("CHI", "Chicago Bulls", "#CE1141", "#000000"),
            new Team("CLE", "Cleveland Cavaliers", "#860038", "#FDBB30"),
            new Team("DAL", "Dallas Mavericks", "#00538C", "#B8C4CA"),
            new Team("DEN", "Denver Nuggets", "#0E2240", "#FEC524"),
            new Team("DET", "Detroit Pistons", "#C8102E", "#1D42BA"),
            new Team("GSW", "Golden State Warriors", "#1D428A", "#FFC72C"),
            new Team("HOU", "Houston Rockets", "#CE1141", "#C4CED4"),
            new Team("IND", "Indiana Pacers", "#002D62", "#FDBB30"),
            new Team("LAC", "LA Clippers", "#C8102E", "#1D428A"),
            new Team("LAL", "Los Angeles Lakers", "#552583", "#FDB927"),
            new Team("MEM", "Memphis Grizzlies", "#5D76A9", "#12173F"),
            new Team("MIA", "Miami Heat", "#98002E", "#F9A01B"),
            new Team("MIL", "Milwaukee Bucks", "#00471B", "#EEE1C6"),
            new Team("MIN", "Minnesota Timberwolves", "#0C2340", "#78BE20"),
            new Team("NOP", "New Orleans Pelicans", "#0C2340", "#C8102E"),
            new Team("NYK", "New York Knicks", "#006BB6", "#F58426"),
            new Team("OKC", "Oklahoma City Thunder", "#007AC1", "#EF3B24"),
            new Team("ORL", "Orlando Magic", "#0077C0", "#C4CED4"),
            new Team("PHI", "Philadelphia 76ers", "#006BB6", "#ED174C"),
            new Team("PHX", "Phoenix Suns", "#1D1160", "#E56020"),
            new Team("POR", "Portland Trail Blazers", "#E03A3E", "#000000"),
            new Team("SAC", "Sacramento Kings", "#5A2D81", "#63727A"),
            new Team("SAS", "San Antonio Spurs", "#C4CED4", "#000000"),
            new Team("TOR", "Toronto Raptors", "#CE1141", "#000000"),
            new Team("UTA", "Utah Jazz", "#002B5C", "#F9A01B"),
            new Team("WAS", "Washington Wizards", "#002B5C", "#E31837"));

    public static final Map<String, Team> TEAMS = new LinkedHashMap<>();
    static {
        ALL.stream().sorted(Comparator.comparing(Team::name)).forEach(t -> TEAMS.put(t.code(), t));
    }

    private TeamColors() {}

    /**
     * Picks whichever team color reads best on {@code background}, lifted to 3:1 for chart marks.
     * If it looks too close to {@code avoidMark} (the other team's chart color), the other team color is used.
     */
    public static Palette palette(String code, String background, String avoidMark) {
        Team team = TEAMS.get(code);
        String first = team.primary();
        String second = team.secondary();
        if (contrast(second, background) > contrast(first, background)) {
            first = team.secondary();
            second = team.primary();
        }
        String mark = readable(first, background, 3.0);
        if (avoidMark != null && distance(mark, avoidMark) < 90) {
            mark = readable(second, background, 3.0);
        }
        return new Palette(team.primary(), team.secondary(), mark, readable(mark, background, 4.5));
    }

    /** WCAG contrast ratio between two #RRGGBB colors. */
    public static double contrast(String a, String b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Text color (white or near-black) that reads best on top of {@code color}. */
    public static String inkOn(String color) {
        return contrast(color, "#FFFFFF") > contrast(color, "#000000") ? "#FFFFFF" : "#0B0F17";
    }

    /** Mixes toward white (dark background) or black (light background) until the target contrast is met. */
    static String readable(String color, String background, double target) {
        int[] c = rgb(color);
        double[] mix = {c[0], c[1], c[2]};
        int toward = luminance(background) < 0.5 ? 255 : 0;
        for (int i = 0; i < 20 && contrast(hex(mix), background) < target; i++) {
            for (int k = 0; k < 3; k++) {
                mix[k] += (toward - mix[k]) * 0.12;
            }
        }
        return hex(mix);
    }

    private static double distance(String a, String b) {
        int[] x = rgb(a);
        int[] y = rgb(b);
        return Math.sqrt(Math.pow(x[0] - y[0], 2) + Math.pow(x[1] - y[1], 2) + Math.pow(x[2] - y[2], 2));
    }

    private static double luminance(String color) {
        int[] c = rgb(color);
        double[] linear = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = c[i] / 255.0;
            linear[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
    }

    private static int[] rgb(String color) {
        return new int[] {
            Integer.parseInt(color.substring(1, 3), 16),
            Integer.parseInt(color.substring(3, 5), 16),
            Integer.parseInt(color.substring(5, 7), 16)
        };
    }

    private static String hex(double[] c) {
        return String.format("#%02X%02X%02X", Math.round(c[0]), Math.round(c[1]), Math.round(c[2]));
    }
}
