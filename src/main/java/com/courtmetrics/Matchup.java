package com.courtmetrics;

import java.util.List;

/** Everything the dashboard shows for two teams, fully calculated in Java. The browser only draws it. */
public record Matchup(
        String season,
        String source,
        String updatedAt,
        String gamesWindow,
        List<TeamCard> teams,
        List<Kpi> kpis,
        Trend trend,
        List<Donut> donuts,
        List<String> radarAxes,
        List<LeaderRow> leaders,
        List<String> statColumns,
        List<PlayerRow> players) {

    public record TeamCard(String code, String name, String record, String standing, String logo,
            String streak, List<FormGame> form, TeamColors.Palette colors) {}

    public record FormGame(boolean win, String label) {}

    /** One stat card: both formatted values, team A's share of the bar (0-100) and who leads. */
    public record Kpi(String label, String a, String b, double share, String leader) {}

    public record Trend(List<String> labels, List<Series> series) {}

    /** Points for, points against and margin per game, plus a ready-made tooltip line per game. */
    public record Series(String code, List<Integer> pointsFor, List<Integer> pointsAgainst,
            List<Integer> margin, List<String> tooltips) {}

    /** Scoring share: player names and their percentage of the team's total points. */
    public record Donut(String code, String topScorer, List<String> labels, List<Double> percents) {}

    public record LeaderRow(String stat, LeaderSide a, LeaderSide b) {}

    public record LeaderSide(String name, String value, boolean wins) {}

    /** One table cell: text to show, value to sort by, and heat-map colors (empty when not ranked). */
    public record Cell(String text, double sort, String background, String ink) {}

    public record PlayerRow(int team, String code, String name, String position, String headshot,
            List<Cell> cells, List<Integer> radar, List<String> radarText) {}
}
