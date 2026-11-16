package com.courtmetrics;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlayerService {
    private final List<Player> players = new ArrayList<>();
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a player name.");
        }
        if (points < 0 || rebounds < 0 || assists < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Stats must be zero or greater.");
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose two different players.");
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
