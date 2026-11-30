package com.courtmetrics;

import java.util.Collection;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.node.ObjectNode;

@RestController
@RequestMapping("/api/live")
public class LiveNbaController {
    private final LiveNbaService liveNbaService;
    private final MatchupService matchupService;

    public LiveNbaController(LiveNbaService liveNbaService, MatchupService matchupService) {
        this.liveNbaService = liveNbaService;
        this.matchupService = matchupService;
    }

    /** All 30 teams with names and official colors, sorted by name. */
    @GetMapping("/teams")
    public Collection<TeamColors.Team> getTeams() {
        return TeamColors.TEAMS.values();
    }

    /** Full dashboard for two teams, e.g. /api/live/matchup?a=LAL&b=PHI&window=10&theme=dark (window 0 = season) */
    @GetMapping("/matchup")
    public Matchup getMatchup(@RequestParam String a, @RequestParam String b,
            @RequestParam(defaultValue = "10") int window,
            @RequestParam(defaultValue = "dark") String theme) {
        return matchupService.getMatchup(a.toUpperCase(), b.toUpperCase(), window, theme);
    }

    /** Season record, completed games and player averages for one team, e.g. /api/live/teams/LAL */
    @GetMapping("/teams/{code}")
    public ObjectNode getTeam(@PathVariable String code) {
        return liveNbaService.getTeam(code);
    }
}
