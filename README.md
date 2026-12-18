# my-first-claude-project

A small student-management system. The first feature is adding a student: an Angular form (`frontend/`) that saves through a Spring Boot REST API (`backend/`) into SQL Server.

## Prerequisites

- Java 25 (LTS)
- Node 24.15 or newer
- Docker, for the backend tests
- A SQL Server instance, to run the backend

## Run it locally

1. Start the backend with the `local` profile. Set the database variables first (copy `backend/.env.example` to `backend/.env`):

   ```bash
   cd backend
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

   It listens on <http://localhost:8080>.

2. In another terminal, start the frontend:

   ```bash
   cd frontend
   npm install
   npm start
   ```

   Open <http://localhost:4200>.

## API documentation

With the `local` profile, Swagger UI is at <http://localhost:8080/swagger-ui.html>. It is off in every other profile.

## More

- [Backend README](backend/README.md)
- [Frontend README](frontend/README.md)
- Design and plan for the first ticket: `docs/specs` and `docs/plans`
