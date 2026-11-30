# CourtMetrics

CourtMetrics is a portfolio-ready basketball analytics demo built with Java and Spring Boot. It provides a browser dashboard for a player roster, team averages, and head-to-head comparisons.

## Features

- Live NBA data for all 30 teams (records, every game's score, player season averages), refreshed every 5 minutes
- Compare any two teams over the last 5 games, last 10 games, or the full season
- Interactive charts: game-by-game trend, scoring-share donuts, player radar, head-to-head leaders
- Sortable player table with a heat map that ranks players in the matchup
- Official team colors, automatically adjusted for contrast in dark and light mode
- If the live feed is down, the site shows the last saved copy and says so

## Where the data comes from

`LiveNbaService` (Java) reads ESPN's public NBA feed (no API key). Each answer is kept in memory for 5 minutes and also saved to `data/nba-cache/`. If ESPN can't be reached, the app uses the last saved copy, and if there is none, the snapshot bundled in `src/main/resources/nba-snapshot/`.

All calculations happen in Java: `MatchupService` builds every stat, ranking, chart series and label, and `TeamColors` picks readable team colors. The browser script (`app.js`) only draws what the Java API returns.

## Run locally

Requirements: Java 17 or newer.

1. Open this folder in VS Code.
2. In the integrated terminal, run `./mvnw spring-boot:run` (Windows: `mvnw.cmd spring-boot:run`). The Maven wrapper downloads Maven the first time, so no install is needed.
3. When the server starts, open <http://localhost:8080> in a browser.
4. Stop the server with `Ctrl+C` in the terminal.

The first Maven run downloads the Spring Boot dependencies. The application serves both the website and its Java API from the same local server.

## How it is organized

- `CourtMetricsApplication` starts the Spring Boot web server.
- `Player` represents one player and their stats.
- `PlayerService` stores the demo roster and calculates averages and comparisons.
- `PlayerController` exposes the Java features through HTTP endpoints.
- `src/main/resources/static` contains the browser interface, styles, and JavaScript.

The dashboard calls `/api/live/teams` and `/api/live/matchup?a=LAL&b=PHI&window=10`. The older `/api/players`, `/api/averages`, `/api/compare` and `/api/team-comparison` endpoints still work. The Java service handles the statistics and sends the results back to the page as JSON.

## Troubleshooting

If startup fails with `Unable to establish loopback connection` on Windows, Java can't create a socket file in your Temp folder. Point it somewhere else:

```
mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Djdk.net.unixdomain.tmpdir=%USERPROFILE%\.m2"
```

## Portfolio description

**CourtMetrics — Basketball Performance Analytics** is a Java and Spring Boot web application with a responsive dashboard for roster management, team averages, input validation, and head-to-head player comparisons. The browser interface communicates with a Java REST API, while the Java service owns the player data and calculations.
