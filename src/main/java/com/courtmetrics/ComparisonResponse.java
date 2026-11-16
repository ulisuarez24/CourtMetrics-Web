package com.courtmetrics;

public record ComparisonResponse(
        Player firstPlayer,
        Player secondPlayer,
        StatLeader points,
        StatLeader rebounds,
        StatLeader assists) {
}
