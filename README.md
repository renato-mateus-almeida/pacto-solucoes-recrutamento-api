# recrutamento-api

API REST de recrutamento — candidatura a vagas, avaliação de candidatos
e notificações em tempo real via SSE.

**Spring Boot 4.1 · Java 21 · PostgreSQL 16 · JWT · Docker**

---

## Endpoints

### Auth *(público)*

| Método | Rota | Descrição |
|--------|------|-----------|
| `POST` | `/api/v1/auth/register` | Registrar usuário (name, email, password) → 201 |
| `POST` | `/api/v1/auth/login` | Login → 200 `{ token, name, role }` |

### Vagas

| Método | Rota | Acesso | Descrição |
|--------|------|--------|-----------|
| `POST` | `/api/v1/vacancies` | `ADMIN` | Criar vaga |
| `GET` | `/api/v1/vacancies` | 🔒 | Listar (`?status=OPEN&search=java`) |
| `GET` | `/api/v1/vacancies/{id}` | 🔒 | Detalhe da vaga |
| `PUT` | `/api/v1/vacancies/{id}` | `ADMIN` | Atualizar vaga |
| `PATCH` | `/api/v1/vacancies/{id}/status` | `ADMIN` | Alterar status (CLOSED rejeita pendentes) |
| `DELETE` | `/api/v1/vacancies/{id}` | `ADMIN` | Excluir (409 se houver candidaturas) |
| `GET` | `/api/v1/vacancies/{id}/applications` | `ADMIN` | Candidaturas por vaga |

### Candidaturas

| Método | Rota | Acesso | Descrição |
|--------|------|--------|-----------|
| `POST` | `/api/v1/applications` | `USER` | Candidatar-se (ADMIN não pode) |
| `GET` | `/api/v1/applications/me` | `USER` | Minhas candidaturas |
| `PATCH` | `/api/v1/applications/{id}/status` | `ADMIN` | Transições: `PENDING` → `IN_REVIEW` → `APPROVED` \| `REJECTED` |

### Avaliações *(feedback)*

| Método | Rota | Acesso | Descrição |
|--------|------|--------|-----------|
| `POST` | `/api/v1/applications/{id}/evaluation` | `ADMIN` | Criar avaliação (apenas IN_REVIEW, uma por candidatura) |
| `GET` | `/api/v1/applications/{id}/evaluation` | `ADMIN` | Consultar avaliação |

### Notificações

| Método | Rota | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET` | `/api/v1/notifications` | 🔒 | Listar minhas notificações |
| `GET` | `/api/v1/notifications/stream` | 🔒 `?token=` | SSE — tempo real |
| `GET` | `/api/v1/notifications/unread-count` | 🔒 | Contagem de não lidas |
| `PATCH` | `/api/v1/notifications/{id}/read` | 🔒 | Marcar como lida |

### Dashboard

| Método | Rota | Acesso | Descrição |
|--------|------|--------|-----------|
| `GET` | `/api/v1/dashboard` | `USER` | total / pending / inReview / approved / rejected + lista com feedback |

---

## Arquitetura

### Event-Driven + SSE

```
Candidata-se  ──▶ ApplicationCreatedEvent  ──▶ @TransactionalEventListener(AFTER_COMMIT) + @Async
                     ├─ Notifica candidato: "Você se candidatou a vaga: X"
                     └─ Notifica admin: "Fulano se candidatou a vaga: Y"

Muda status   ──▶ ApplicationStatusChangedEvent
                     └─ Notifica candidato: "Sua candidatura entrou em revisão / foi aprovada / reprovada"
```

As notificações são persistidas no PostgreSQL e enviadas em tempo real via **Server-Sent Events (SSE)**.

### Máquina de estados da candidatura

```
PENDING ──▶ IN_REVIEW ──▶ APPROVED
                │
                └──────▶ REJECTED
```

Transições inválidas retornam **422 Unprocessable Content**.

### Stack

| Camada | Tecnologia |
|--------|------------|
| Linguagem | Java 21 |
| Framework | Spring Boot 4.1 |
| Segurança | Spring Security OAuth2 Resource Server · JWT HS256 · BCrypt |
| Persistência | Spring Data JPA · Hibernate · Flyway |
| Banco | PostgreSQL 16 |
| Testes | JUnit 5 · Testcontainers · RestTemplate |
| Infra | Docker (multi-stage) · Docker Compose |

---

## Como rodar *(desenvolvimento)*

### Pré-requisitos

- Java 21
- Docker + Docker Compose

### Docker Compose *(recomendado)*

```bash
# Subir tudo (API + PostgreSQL)
docker compose up -d

# API disponível em http://localhost:8080
# Admin seed: admin@pactosolucoes.com / admin123
# Parar e limpar volumes:
docker compose down -v
```

### Maven + PostgreSQL local

```bash
# Suba apenas o PostgreSQL
docker compose up -d postgres

# Rode a API
./mvnw spring-boot:run

# Ou compile o JAR
./mvnw clean package -DskipTests
java -jar target/recrutamento-api-0.0.1-SNAPSHOT.jar
```

### Credenciais seed

| Campo | Valor |
|-------|-------|
| Email | `admin@pactosolucoes.com` |
| Senha | `admin123` |
| Role | `ADMIN` |

### Variáveis de ambiente

| Variável | Descrição | Default (dev) |
|----------|-----------|---------------|
| `APP_JWT_SECRET` | Chave HS256 (mín. 256 bits) | Tem valor padrão para desenvolvimento |
| `SPRING_PROFILES_ACTIVE` | Profile Spring | Use `docker` ao rodar com compose |

---

## Testes

65 testes de integração com PostgreSQL real via **Testcontainers**.

```bash
./mvnw test                           # toda a suíte (~40s)
./mvnw test -Dtest=AuthIntegrationTest    # por classe
```

Cada execução:

- Sobe um container PostgreSQL isolado → aplica todas as migrations Flyway → limpa tabelas no `@BeforeEach` (`deleteAll`)
- Usa `RestTemplate` com `@LocalServerPort` (porta aleatória)

---

## Estrutura do projeto

```
src/main/java/br/com/pactosolucoes/recrutamento_api/
├── auth/               autenticação (register, login, JWT)
├── user/               domínio de usuário (roles: ADMIN, USER)
├── vacancy/            CRUD de vagas + busca com filtros
├── application/        candidaturas + eventos de domínio + máquina de estados
├── evaluation/         avaliações (feedback) das candidaturas
├── notification/       notificações + SSE + listener de eventos
├── dashboard/          painel do candidato
└── shared/
    ├── config/         Security, JWT, CORS, Async, SSE filter
    └── exception/      GlobalExceptionHandler · BusinessException

src/main/resources/db/migration/
├── V1__create_users.sql
├── V2__create_vacancies.sql
├── V3__create_requirements.sql
├── V4__create_applications.sql
├── V5__create_notifications.sql
├── V6__create_evaluations.sql
└── V7__seed_admin.sql
```

---

## Decisões técnicas

| Decisão | Motivo |
|---------|--------|
| JWT simétrico (HS256) | MVP — sem dependência de serviço externo de chaves |
| Event-Driven + `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` | Desacopla notificações da lógica de negócio; AFTER_COMMIT garante consistência com o banco |
| SSE em vez de WebSocket | Notificações são unidirecionais (servidor → cliente); mais leve e simples que WebSocket |
| JWT via query param no SSE | `EventSource` do navegador não suporta headers customizados |
| Testcontainers em vez de H2 | Comportamento real do PostgreSQL (tipos, constraints, Flyway) |
| `SseEmitter` com timeout de 5 min | Cliente reconecta automaticamente; sem heartbeat para manter simplicidade |
| SRP nos services | Cada método público lê como narrativa; 46 métodos privados com nomes expressivos |
| `@PreAuthorize` com `hasRole()` | Segurança declarativa no controller — papéis claros: ADMIN vs USER |
