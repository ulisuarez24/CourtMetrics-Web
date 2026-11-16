# CourtMetrics

CourtMetrics is a portfolio-ready basketball analytics demo built with Java and Spring Boot. It provides a browser dashboard for a player roster, team averages, and head-to-head comparisons.

## Features

- View a roster with points, rebounds, and assists
- Add players with name and non-negative stat validation
- Calculate team averages in Java
- Compare two selected players and show category leaders or ties
- Responsive dashboard layout for desktop and mobile screens

## Run locally

Requirements: Java 17 or newer and Maven 3.6.3 or newer.

1. Open this folder in VS Code.
2. In the integrated terminal, run `mvn spring-boot:run`.
3. When the server starts, open <http://localhost:8080> in a browser.
4. Stop the server with `Ctrl+C` in the terminal.

The first Maven run downloads the Spring Boot dependencies. The application serves both the website and its Java API from the same local server.

## How it is organized

- `CourtMetricsApplication` starts the Spring Boot web server.
- `Player` represents one player and their stats.
- `PlayerService` stores the demo roster and calculates averages and comparisons.
- `PlayerController` exposes the Java features through HTTP endpoints.
- `src/main/resources/static` contains the browser interface, styles, and JavaScript.

The browser calls `/api/players`, `/api/averages`, and `/api/compare`. The Java service handles the statistics and sends the results back to the page as JSON.

## Demo data and scope

Three fictional sample players are loaded at startup so the dashboard is ready to demonstrate. New players are held in memory and reset when the server stops. This keeps the project focused on Java classes, lists, loops, methods, input validation, and the browser-to-Java connection without requiring a database.

## Portfolio description

**CourtMetrics — Basketball Performance Analytics** is a Java and Spring Boot web application with a responsive dashboard for roster management, team averages, input validation, and head-to-head player comparisons. The browser interface communicates with a Java REST API, while the Java service owns the player data and calculations.
