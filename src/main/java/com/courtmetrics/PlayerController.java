package com.courtmetrics;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PlayerController {
    private final PlayerService playerService;

    public PlayerController(PlayerService playerService) {
        this.playerService = playerService;
    }

    @GetMapping("/players")
    public List<Player> getPlayers() {
        return playerService.getPlayers();
    }

    @PostMapping("/players")
    @ResponseStatus(HttpStatus.CREATED)
    public Player addPlayer(@RequestBody PlayerRequest request) {
        return playerService.addPlayer(
                request.name(),
                request.points(),
                request.rebounds(),
                request.assists());
    }

    @GetMapping("/averages")
    public TeamAverages getTeamAverages() {
        return playerService.getTeamAverages();
    }

    @GetMapping("/compare")
    public ComparisonResponse comparePlayers(
            @RequestParam long firstId,
            @RequestParam long secondId) {
        return playerService.comparePlayers(firstId, secondId);
    }

    @GetMapping("/team-comparison")
    public TeamComparisonResponse getFirstTenTeamComparison() {
        return playerService.getFirstTenTeamComparison();
    }

    @PostMapping("/team-comparison/players")
    @ResponseStatus(HttpStatus.CREATED)
    public TeamComparisonResponse.PlayerStats addTeamPlayer(
            @RequestBody TeamPlayerRequest request) {
        return playerService.addTeamPlayer(request);
    }
}