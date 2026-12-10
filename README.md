# PulseMeet — Real-Time Chat & Video Meeting Platform

Production-grade real-time chat and video meeting platform built with Java 21, Spring Boot 3, MongoDB, Redis, STOMP/WebSocket, React 18, TypeScript, and Tailwind CSS.

## Project Structure

```text
pulsemeet/
├── .github/
│   └── workflows/               # CI/CD pipelines (Phase 5)
├── backend/
│   ├── .mvn/wrapper/            # Maven Wrapper config
│   ├── mvnw                     # Maven Wrapper (Unix)
│   ├── mvnw.cmd                 # Maven Wrapper (Windows)
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/pulsemeet/
│       │   │   ├── PulseMeetApplication.java
│       │   │   ├── config/      # Mongo, Redis, Security, CORS, OpenAPI, WebSocket config
│       │   │   ├── controller/  # REST controllers (Auth, User, Chat, Message)
│       │   │   ├── dto/         # Request/Response DTOs
│       │   │   ├── exception/   # GlobalExceptionHandler, ApiError, custom exceptions
│       │   │   ├── mapper/      # Entity <-> DTO mappers
│       │   │   ├── model/       # MongoDB documents & embedded subdocuments
│       │   │   ├── repository/  # Spring Data MongoDB repositories
│       │   │   ├── security/    # JWT, OAuth2, UserDetails, InputSanitizer
│       │   │   ├── service/     # Business logic services
│       │   │   └── websocket/   # STOMP controller, JWT channel interceptor, Redis relay
│       │   └── resources/
│       │       ├── application.yml
│       │       ├── application-dev.yml
│       │       └── application-prod.yml
│       └── test/
│           └── java/com/pulsemeet/
│               ├── service/     # JUnit 5 + Mockito unit tests
│               ├── integration/ # Testcontainers (MongoDB + Redis) & WebSocket tests
│               └── controller/
├── frontend/
│   ├── index.html
│   ├── package.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── tailwind.config.js
│   ├── postcss.config.js
│   └── src/
│       ├── api/                 # Axios client with silent refresh & API modules
│       ├── components/          # Reusable UI & chat components
│       ├── pages/               # Auth, OAuth callback, and Chat pages
│       ├── store/               # Zustand auth & chat stores
│       ├── types/               # TypeScript interfaces
│       ├── utils/               # Formatters & helpers
│       └── __tests__/           # Vitest + React Testing Library tests
├── infra/
│   ├── mongo/                   # MongoDB replica-set / init scripts
│   ├── nginx/                   # Load balancer config (Phase 5)
│   └── coturn/                  # TURN/STUN config (Phase 4)
├── docker-compose.yml
├── .env.example
└── .gitignore
```

## Quick Start (Phase 1)

1. Copy `.env.example` to `.env` and adjust secrets if desired.
2. Start infrastructure (`mongodb`, `redis`, `mailhog`):
   ```bash
   docker compose up -d mongodb redis mailhog
   ```
3. Run backend:
   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```
4. Run frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
