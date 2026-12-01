# Dawri — Smart Public Reception Management

Dawri ("my turn") is a web platform that replaces paper tickets and physical queues in public offices. Citizens take a virtual ticket or book an appointment, follow their place in line live from their phone, and get notified when their turn is close. Agents call the next person from their counter, and managers monitor waiting times in real time.

## Features

**Citizens**
- Take a virtual ticket by scanning the branch's QR code (signed with HMAC so it can't be forged)
- Follow your position and estimated wait time live
- Web Push notification when your turn is approaching
- Book, view and cancel appointments; check in at the counter on arrival
- Rate the service after being served

**Agents**
- Counter workspace: open, pause or close the counter
- Call next, serve, mark no-show, recall or transfer a ticket to another service
- Create tickets at the counter for walk-in citizens

**Managers & administrators**
- Live dashboard: queue sizes, waiting times, agent activity
- Historical statistics and a busy-hours heatmap
- Branches, services, counters and staff accounts management
- Exceptional closures and public holidays
- Audit log of every action

**Public display screen** showing called tickets and their counter in real time.

## Technical highlights
- **Real-time updates** with WebSocket (STOMP) for queues, counters and the display screen
- **Concurrency-safe ticket calls** using pessimistic locking with `SELECT … FOR UPDATE SKIP LOCKED`, so two agents can never call the same ticket
- **Scheduled jobs** for automatic no-shows, end-of-day closing, stats aggregation and personal-data purge (phone numbers deleted after 30 days)
- **Role-based security** with Spring Security and JWT (agent, manager, administrator)
- **Load-tested with k6**: 20 agents and 500 citizens; p95 latency of 41 ms for *call next* and 166 ms for *take a ticket*
- Automated tests with JUnit and Spring Boot Test

## Tech stack
| Layer | Technology |
|---|---|
| Back end | Java 21, Spring Boot 4, Spring Security, Spring Data JPA (Hibernate), WebSocket |
| Database | MySQL 8 |
| Front end | HTML, CSS, JavaScript (served by Spring Boot), Service Worker for push notifications |
| Testing | JUnit, Spring Boot Test, k6 load tests |

## Project structure
```
src/main/java/ma/dawri/
├── config/        Security, WebSocket and initial data
├── controller/    REST endpoints
├── service/       Business logic (interfaces + impl)
├── repository/    Spring Data JPA repositories
├── entity/        JPA entities (Ticket, Appointment, Branch, Counter…)
├── dto/           Request and response objects
├── event/         Ticket and counter events
├── scheduler/     Scheduled jobs
└── exception/     Business exceptions and global handler
src/main/resources/static/   Web pages (citizen, agent, admin, display)
k6/                          Load test scripts
docs/                        Technical notes (push notifications, integration)
```

## Getting started

**Requirements:** JDK 21 and MySQL 8 running on `localhost:3306`.

```powershell
git clone https://github.com/ahmedahrabar-hub/Dawri.git
cd Dawri
.\start-dawri.ps1
```

The script asks for the database password, creates the `dawri` database if needed and starts the app. Then open http://127.0.0.1:8081/login.html.

To enable push notifications, follow [docs/notifications-push.md](docs/notifications-push.md).

**Run the tests** (uses a separate `dawri_test` database):
```powershell
$env:DB_PASSWORD = "your-password"
.\mvnw.cmd test
```

## Authors
- **Ahmed Ahrabar** — [@ahmedahrabar-hub](https://github.com/ahmedahrabar-hub)
- **Adnan** — [@Mazicus](https://github.com/Mazicus)

Final-year school project (PFE).
