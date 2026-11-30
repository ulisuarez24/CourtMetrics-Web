package com.courtmetrics;

import java.util.List;

public record TeamComparisonResponse(
        String season,
        String gameWindow,
        String source,
        TeamStats lakers,
        TeamStats sixers) {

    public record TeamStats(
            String teamName,
            int wins,
            int losses,
            double pointsPerGame,
            double opponentPointsPerGame,
            double averageMargin,
            List<PlayerStats> players) {
    }

    public record PlayerStats(
            String playerName,
            int gamesPlayed,
            double pointsPerGame,
            double reboundsPerGame,
            double assistsPerGame,
            double fieldGoalPercentage,
            double threePointPercentage,
            double freeThrowPercentage) {
    }
}