package com.courtmetrics;

public class Player {
    private final long id;
    private final String name;
    private final int points;
    private final int rebounds;
    private final int assists;

    public Player(long id, String name, int points, int rebounds, int assists) {
        this.id = id;
        this.name = name;
        this.points = points;
        this.rebounds = rebounds;
        this.assists = assists;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getPoints() {
        return points;
    }

    public int getRebounds() {
        return rebounds;
    }

    public int getAssists() {
        return assists;
    }
}
