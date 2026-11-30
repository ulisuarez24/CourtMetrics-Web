package com.courtmetrics;

public record TeamPlayerRequest(
        String team,
        String playerName,
        int gamesPlayed,
        double pointsPerGame,
        double reboundsPerGame,
        double assistsPerGame,
        double fieldGoalPercentage,
        double threePointPercentage,
        double freeThrowPercentage) {
}