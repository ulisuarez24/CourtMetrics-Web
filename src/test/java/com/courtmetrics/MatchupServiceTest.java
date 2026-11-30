package com.courtmetrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.courtmetrics.MatchupService.Game;
import com.courtmetrics.MatchupService.Line;
import com.courtmetrics.MatchupService.Team;

class MatchupServiceTest {

    @Test
    void everyTeamColorIsReadableOnBothThemes() {
        for (String code : TeamColors.TEAMS.keySet()) {
            for (String bg : List.of(TeamColors.DARK_CARD, TeamColors.LIGHT_CARD)) {
                TeamColors.Palette p = TeamColors.palette(code, bg, null);
                assertTrue(TeamColors.contrast(p.mark(), bg) >= 3, code + " chart color on " + bg);
                assertTrue(TeamColors.contrast(p.text(), bg) >= 4.5, code + " text color on " + bg);
            }
        }
    }

    @Test
    void sameColorTeamsGetDifferentChartColors() {
        TeamColors.Palette celtics = TeamColors.palette("BOS", TeamColors.DARK_CARD, null);
        TeamColors.Palette bucks = TeamColors.palette("MIL", TeamColors.DARK_CARD, celtics.mark());
        assertNotEquals(celtics.mark(), bucks.mark());
    }

    @Test
    void buildsKpisStreakAndWindowFromGames() {
        Team a = team("LAL", List.of(game(110, 100, true), game(95, 105, false), game(120, 101, true), game(102, 100, true)));
        Team b = team("PHI", List.of(game(100, 104, true), game(99, 98, false), game(90, 110, true), game(101, 100, false)));

        Matchup m = MatchupService.build(a, b, 3, TeamColors.DARK_CARD);

        assertEquals("Last 3 games", m.gamesWindow());
        assertEquals("W2", m.teams().get(0).streak());
        assertEquals("W1", m.teams().get(1).streak());
        assertEquals(3, m.trend().labels().size());
        // Last 3 for LAL: 95-105, 120-101, 102-100 -> 2-1, 105.7 PPG
        assertEquals("67%", m.kpis().get(0).a());
        assertEquals("105.7", m.kpis().get(1).a());
        assertEquals("LAL leads", m.kpis().get(3).leader());
        assertEquals("snapshot", m.source());
    }

    @Test
    void shareBarHandlesLowerIsBetterAndNegatives() {
        assertEquals(50, MatchupService.share(100, 100, false));
        assertEquals(60, MatchupService.share(60, 40, false));
        assertEquals(40, MatchupService.share(60, 40, true));
        assertEquals(70, MatchupService.share(3, -2, false));
    }

    @Test
    void scoringShareAddsUpToAboutOneHundred() {
        Team a = team("LAL", List.of(game(100, 90, true)));
        List<Matchup.Donut> donuts = MatchupService.donuts(List.of(a, a));
        double sum = donuts.get(0).percents().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(100, sum, 0.5);
        assertEquals("Star", donuts.get(0).topScorer());
    }

    @Test
    void lowVolumeShootersAreNotLeaders() {
        Team a = team("LAL", List.of(game(100, 90, true)));
        Team b = team("PHI", List.of(game(90, 100, true)));
        Matchup.LeaderRow threes = MatchupService.leaders(List.of(a, b)).stream()
                .filter(r -> r.stat().equals("3P%")).findFirst().orElseThrow();
        // "Big" never shoots threes, so "Star" leads 3P% even though both are listed
        assertEquals("Star", threes.a().name());
    }

    private static Game game(int pf, int pa, boolean home) {
        return new Game("2026-11-01T00:00Z", "BOS", home, pf, pa);
    }

    private static Team team(String code, List<Game> games) {
        List<Line> players = List.of(
                new Line("Star", "G", "", 10, 35, 30, 6, 8, 1.5, 0.5, 50, 38, 88, 20, 6, 7),
                new Line("Big", "C", "", 10, 30, 15, 12, 2, 0.5, 2.0, 60, 0, 70, 9, 0, 4),
                new Line("Rookie", "F", "", 2, 8, 3, 1, 0, 0, 0, 40, 33, 50, 2, 1, 1));
        return new Team(code, code + " Team", "1-0", "1st", "", "2026-27",
                code.equals("PHI") ? "snapshot" : "live",
                "2026-11-30T20:00:00Z", games, players);
    }
}
