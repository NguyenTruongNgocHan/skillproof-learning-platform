# SkillProof Learning Platform

SkillProof is a modular learning platform for learners, organizers, and administrators. It supports versioned courses, shared learning resources and questions, enrollment, assessment, commerce, digital certificates, community practice, realtime battles, and personalized discovery.

## Technology

- **Frontend:** React 19, TypeScript, Vite
- **Backend:** Java 21, Spring Boot, Spring JDBC/JdbcTemplate, Spring Security, JWT
- **Database:** PostgreSQL, Flyway migrations V001–V026
- **Infrastructure:** Docker Compose, PostgreSQL, Redis, S3-compatible storage, Mailpit
- **Realtime:** authenticated WebSocket protocol for battle and notifications
- **AI:** Python FastAPI recommendation and RAG service, local Ollama model
- **Certificate proof:** Solidity ERC-721 contract, Foundry/Anvil local chain
- **Payment:** ZaloPay sandbox integration; local development can use mock/test configuration

## Repository layout

```text
backend/       Spring Boot API, migrations, seed data, tests, Foundry contract
frontend/      role-based React application and API clients
infrastructure/Docker Compose and local environment examples
ai-service/    local recommendation and grounded chat/RAG service
docs/          architecture, business coverage, and verification notes
```

## Local startup

1. Copy `infrastructure/.env.example` to `infrastructure/.env` and `backend/.env.example` to `backend/.env`. Set the same random `AI_INTERNAL_TOKEN` in both files if starting the AI profile.
2. Start local services:

   ```cmd
   docker compose --env-file infrastructure\.env -f infrastructure\docker-compose.yml up -d
   ```

3. In a second terminal, start the backend with the environment loader:

   ```cmd
   powershell -NoProfile -ExecutionPolicy Bypass -File "backend\scripts\run-local.ps1"
   ```

   The backend applies Flyway migrations at startup. Swagger UI is available at `http://localhost:8080/swagger-ui.html`.

4. Import the demo dataset into a newly migrated database from the repository root:

   ```cmd
   docker exec -i skillproof-postgres psql -U skillproof -d skillproof -v ON_ERROR_STOP=1 < "backend\dataset\seed_data.sql"
   ```

5. Start the frontend:

   ```cmd
   cd frontend
   npm ci
   npm run dev
   ```

The detailed run guide and verification limits are in [docs/DELIVERY_AND_VERIFICATION.md](docs/DELIVERY_AND_VERIFICATION.md). Local blockchain and AI services use opt-in Compose profiles; see their guides before enabling them.

## Business rules represented in the source

- A course may be independent or owned by an organization; every course version requires admin approval before public release.
- Only organization-owned courses may issue organization-backed certificates.
- Learning and certification deadlines are calculated from enrollment; certificate validity starts from confirmed issuance.
- Course and community quiz questions are private and scoped to their source. Standalone public question contributions go through duplicate review and admin approval.
- Partial refunds retain access. A full refund removes active access only after provider settlement is confirmed; enrollment history remains.
- One user account may learn and also use an organizer workspace after joining or creating an organization.
- Learner activity used for research requires separate consent; personal recommendations remain in-product.

## Validation

Frontend typecheck, lint, architecture check, unit tests, and production build are available under `frontend/`. Recommendation evaluation tests are under `backend/dataset/recommendation/`. Backend integration should be run with Java 21 and Maven dependencies available; local database and external provider behavior require Docker and sandbox credentials.
