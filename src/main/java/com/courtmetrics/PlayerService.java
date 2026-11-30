package com.courtmetrics;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlayerService {
    private final List<Player> players = new ArrayList<>();
    private final List<TeamComparisonResponse.PlayerStats> lakersStats = new ArrayList<>();
    private final List<TeamComparisonResponse.PlayerStats> sixersStats = new ArrayList<>();
    private long nextId = 1;

    public PlayerService() {
        addPlayer("Maya Chen", 22, 7, 8);
        addPlayer("Andre Carter", 18, 6, 5);
        addPlayer("Simone Reed", 15, 9, 3);
    }

    public List<Player> getPlayers() {
        return List.copyOf(players);
    }

    public Player addPlayer(String name, int points, int rebounds, int assists) {
        String cleanedName = name == null ? "" : name.trim();

        if (cleanedName.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter a player name.");
        }

        if (points < 0 || rebounds < 0 || assists < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Stats must be zero or greater.");
        }

        Player player = new Player(nextId++, cleanedName, points, rebounds, assists);
        players.add(player);
        return player;
    }

    public TeamAverages getTeamAverages() {
        if (players.isEmpty()) {
            return new TeamAverages(0, 0, 0, 0);
        }

        int totalPoints = 0;
        int totalRebounds = 0;
        int totalAssists = 0;

        for (Player player : players) {
            totalPoints += player.getPoints();
            totalRebounds += player.getRebounds();
            totalAssists += player.getAssists();
        }

        return new TeamAverages(
                players.size(),
                (double) totalPoints / players.size(),
                (double) totalRebounds / players.size(),
                (double) totalAssists / players.size());
    }

    public ComparisonResponse comparePlayers(long firstId, long secondId) {
        if (firstId == secondId) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Choose two different players.");
        }

        Player first = findPlayer(firstId);
        Player second = findPlayer(secondId);

        return new ComparisonResponse(
                first,
                second,
                compare("Points", first.getPoints(), second.getPoints()),
                compare("Rebounds", first.getRebounds(), second.getRebounds()),
                compare("Assists", first.getAssists(), second.getAssists()));
    }

    public TeamComparisonResponse getFirstTenTeamComparison() {
        return new TeamComparisonResponse(
                "2026-27",
                "Each team's first 10 regular-season games",
                "Basketball-Reference game logs; team averages calculated from game scores",
                new TeamComparisonResponse.TeamStats(
                        "Los Angeles Lakers",
                        8,
                        2,
                        122.0,
                        114.3,
                        7.7,
                        List.copyOf(lakersStats)),
                new TeamComparisonResponse.TeamStats(
                        "Philadelphia 76ers",
                        8,
                        2,
                        109.4,
                        106.6,
                        2.8,
                        List.copyOf(sixersStats)));
    }

    public TeamComparisonResponse.PlayerStats addTeamPlayer(TeamPlayerRequest request) {
        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter player data.");
        }

        String team = request.team() == null
                ? ""
                : request.team().trim().toLowerCase();

        List<TeamComparisonResponse.PlayerStats> teamPlayers;

        if (team.equals("lakers")) {
            teamPlayers = lakersStats;
        } else if (team.equals("sixers")) {
            teamPlayers = sixersStats;
        } else {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Choose the Lakers or 76ers.");
        }

        String name = request.playerName() == null
                ? ""
                : request.playerName().trim();

        if (name.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter a player name.");
        }

        if (request.gamesPlayed() < 1 || request.gamesPlayed() > 10) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Games played must be from 1 to 10.");
        }

        if (request.pointsPerGame() < 0
                || request.reboundsPerGame() < 0
                || request.assistsPerGame() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Player stats cannot be negative.");
        }

        if (!validPercentage(request.fieldGoalPercentage())
                || !validPercentage(request.threePointPercentage())
                || !validPercentage(request.freeThrowPercentage())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter shooting percentages from 0 to 100.");
        }

        TeamComparisonResponse.PlayerStats player =
                new TeamComparisonResponse.PlayerStats(
                        name,
                        request.gamesPlayed(),
                        request.pointsPerGame(),
                        request.reboundsPerGame(),
                        request.assistsPerGame(),
                        request.fieldGoalPercentage() / 100.0,
                        request.threePointPercentage() / 100.0,
                        request.freeThrowPercentage() / 100.0);

        teamPlayers.add(player);
        return player;
    }

    private boolean validPercentage(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 100;
    }

    private Player findPlayer(long id) {
        return players.stream()
                .filter(player -> player.getId() == id)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Player not found."));
    }

    private StatLeader compare(String category, int firstValue, int secondValue) {
        String leader;

        if (firstValue > secondValue) {
            leader = "first";
        } else if (secondValue > firstValue) {
            leader = "second";
        } else {
            leader = "tie";
        }

        return new StatLeader(category, leader, firstValue, secondValue);
    }
}