<div align="center">

# 🏴‍☠️ Multiplayer Treasure Hunt

**A full-stack multiplayer game where players explore tile maps and race to collect treasures**

![Java 21](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![TiDB](https://img.shields.io/badge/TiDB-E30C34?style=for-the-badge&logo=tidb&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Render](https://img.shields.io/badge/Render-000000?style=for-the-badge&logo=render&logoColor=white)

### [🎮 Play the Live Demo](https://treasurehunt-9g3g.onrender.com/)

</div>

---

## 🛠️ What I Built

- **REST API** for authentication, gameplay, teams, friends, profiles and leaderboard
- **Concurrency-safe treasure collection**, so two players can never claim the same treasure
- **Server-side movement validation** for walls, water, boats, waterfalls, portals and caves
- **Authentication** with Spring Security, sessions and BCrypt password hashing
- **Team play** with join codes, chat, a 6-player limit and Red vs Blue squad battles
- **Scheduled game rounds** that reset public maps automatically
- **Frontend** in HTML, CSS and JavaScript
- **Cloud deployment** with a multi-stage Docker build, environment-based configuration and TiDB over SSL

## 🧠 Key Challenge: Race Conditions

**Problem:** several players can try to grab the same treasure at the same moment, which could award its points twice.

**Solution:** two layers of protection.

1. A `ReentrantLock` per map, with the transaction committed inside the lock
2. A conditional database `UPDATE` that succeeds only for an unclaimed treasure

**Verification:** a JUnit test releases 20 players at once on one treasure. Exactly one wins, the other 19 get `409 Conflict`, and the points are awarded once.

## 🏗️ Architecture
 
```text
Browser (HTML, CSS, JS)
        │  REST API
        ▼
Spring Boot (Docker on Render)
        │  JPA over SSL
        ▼
TiDB database
```
 
---


## 🚀 Run Locally

**Requirements:** JDK 21 and MySQL.

1. Clone the repository and open the project folder.
2. Create the database:
   ```sql
   CREATE DATABASE treasurehunt;
   ```
3. Set your database credentials using the environment variables below.
4. Start the app:
   ```bash
   ./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
   ```
5. Open http://localhost:8080

Tables are created automatically, and maps are seeded on first run.

## ⚙️ Environment Variables

| Variable | Description | Local default |
|---|---|---|
| `DB_URL` | JDBC connection URL | `jdbc:mysql://localhost:3306/treasurehunt` (plus options) |
| `DB_USER` | Database username | `root` |
| `DB_PASS` | Database password | `admin` |
| `PORT` | Server port | `8080` |

## ☁️ Deployment (Render + TiDB)

1. Create a TiDB cluster and a database named `treasurehunt`.
2. Create a Render Web Service from this repository, using the Docker runtime.
3. Add `DB_URL`, `DB_USER` and `DB_PASS` in Render's environment settings. Example URL:
   ```
   jdbc:mysql://<host>:4000/treasurehunt?sslMode=VERIFY_IDENTITY
   ```

## 🔌 API Overview

All `/api/**` routes need a login, except `/api/auth/**` and `POST /api/players`.

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/signup`, `/login`, `/logout`; `GET /api/auth/me` |
| Players | `POST /api/players`; `GET /api/players/{id}/score` |
| Game | `GET /api/game/maps`, `/map`; `POST /api/game/start`, `/move`, `/collect/{treasureId}`, `/leave` |
| Leaderboard | `GET /api/leaderboard?limit=20` |
| Friends | `/api/friends` (list, request, accept, decline, remove) |
| Teams | `/api/teams` (create, join, chat, squads, start, scoreboard) |
| Profile | `/api/profile` (view, change in-game name, username, password) |

## 🧪 Tests

```bash
./mvnw test
```

Tests need a running database. Use a local one, not production.

## 📁 Project Structure

```
src/main/java/com/treasurehunt/treasurehunt/
├── config/       # security, scheduling, map generation, seeding
├── controller/   # REST endpoints
├── service/      # game, team, friend, profile, leaderboard logic
├── repository/   # JPA repositories
├── model/        # entities
└── exception/    # error handling
src/main/resources/static/   # frontend pages
```
