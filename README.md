# आवक-जावक व्यवस्थापन — Spring Boot API

PHP migration: see [php/README.md](./php/README.md).

## आवश्यक सॉफ्टवेअर
- JDK 21+
- Maven 3.9+
- MySQL 8.0+

## डेटाबेस
`CREATE DATABASE correspondence CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;`

Environment variables: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_CORS_ORIGIN`.

Flyway automatically baselines a non-empty database without a schema history table at version 2, then applies later migrations. Ensure an existing database already has the schema from `V1__init.sql` and the `letter_karyasan_access` table from V2; Flyway will not run V1 or V2 against that database. Set `FLYWAY_BASELINE_VERSION=1` for an existing database that has the V1 schema but does not yet have the V2 table.

If a previous startup already created `flyway_schema_history` with a version-1 baseline and V2 failed because `letter_karyasan_access` exists, changing `FLYWAY_BASELINE_VERSION` alone will not update the recorded baseline. Back up the database, inspect `flyway_schema_history`, and use Flyway `repair` with the same datasource to remove any failed migration record. Only after confirming the existing database has the complete V1 and V2 schema, update the baseline marker with `UPDATE flyway_schema_history SET version='2' WHERE type='BASELINE' AND version='1';`. Then restart; V3 applies the missing access-history backfill without adding duplicate active rows.

## चालविणे
`mvn spring-boot:run`
Swagger: http://localhost:8080/swagger-ui/index.html
Health: http://localhost:8080/actuator/health (actuator starter आवश्यक असल्यास जोडावा; सध्या health endpoint configuration राखीव आहे.)

## उपलब्ध API
- `POST /api/v1/letters` — आवक/जावक नोंद (Idempotency-Key header)
- `GET /api/v1/letters?type=INWARD|OUTWARD`
- `GET /api/v1/letters/{id}`
- `GET /api/v1/letters/{id}/history` — chronological workflow events
- `GET /api/v1/letters/{id}/access-history` — current and previous Karyasan access grants
- `POST /api/v1/letters/{id}/forward`
- `POST /api/v1/letters/{id}/decision`
- `POST /api/v1/letters/{id}/outward`
- `GET /api/v1/reports/dashboard`

## Concurrency आणि data integrity
- Sequence allocation आधी `INSERT IGNORE` ने sequence row सुनिश्चित करते आणि नंतर InnoDB pessimistic write lock घेते; sequence unique key (type, year) आणि unique serial_number duplicate numbers रोखतात. त्यामुळे पहिल्या नोंदीवेळीही concurrent requests साठी एकच sequence row तयार होते.
- `Idempotency-Key` unique constraint repeated POST request ला आधीची नोंद परत देतो. Concurrent same-key race साठी duplicate-key exception recovery/retry जोडणे आवश्यक आहे.
- `@Version` optimistic locking stale updates शोधते.
- प्रत्येक workflow action `letter_events` मध्ये audit event नोंदवते.
- MySQL utf8mb4 + Java NFC normalization मराठी Unicode मजकूर जतन करते. ISM Unicode mode अनिवार्य; legacy font encoding स्वीकारू नये.

## Karyasan read-only history (Milestone 1)
- Migration `V2__karyasan_access_history.sql` backfills the current Karyasan for existing inward letters.
- On forwarding, the previous Karyasan access row is changed to `READ_ONLY` and a new `ACTIVE` access row is created for the destination Karyasan.
- Access rows are append-only across repeated assignments; previous access periods remain available through `/access-history`.
- Workflow events are available through `/history`.
- Important: authorization enforcement against a verified logged-in user is not yet enabled. The current UI demonstrates the history and state model; do not expose this API to production users until SSO/JWT authentication and server-side authorization checks are implemented.

## Production readiness checklist
हा प्रारंभिक runnable backend scaffold आहे, पूर्ण production-certified प्रणाली नाही. Production आधी JWT/SSO authentication, role-based authorization, office/user master data, event-history read API, full report filters/pagination, transaction retry for sequence/idempotency collision, attachment storage + malware scan, backup/restore drills, audit retention, rate limiting, monitoring, security testing आणि multi-user UAT पूर्ण करा. `actor` सध्या request मधून येतो; production मध्ये तो authenticated principal मधून घ्यावा. निर्णय/forwarding साठी state-transition permission matrix लागू करा.
