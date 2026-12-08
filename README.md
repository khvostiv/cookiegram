# cookiegram
Cookiegram website project for capstone – WebBridge Corporation, Group 3

## PostgreSQL and Docker setup

Requirements: Java 21 (for local development), Docker Desktop with Compose, and Git.

Copy `.env.example` to `.env` if no local `.env` exists. Fill in POSTGRES_PASSWORD and the initial owner credentials. Baker and demo customer credentials are optional. SMTP and Stripe credentials are needed only for their corresponding integrations. Never commit the actual .env file. Changing POSTGRES_PASSWORD after the database volume already exists does not change the existing PostgreSQL user's password.

### Local development (Eclipse + PostgreSQL)

1. Start PostgreSQL: `docker compose up -d postgres`.
2. Set Spring profile `postgres` and environment variables (including POSTGRES_PASSWORD) in the Eclipse run configuration. Compose reads .env automatically, but a locally launched Java application does not.
3. Start the Spring Boot application. The default PostgreSQL URL is `jdbc:postgresql://localhost:5434/cookiegram`.

### Run the full application in Docker

Stop any local application using port 8080, then run:

```sh
docker compose --profile app up -d --build
docker compose --profile app ps
docker compose --profile app logs app
```

Open http://localhost:8080. The application container connects to the PostgreSQL service on port 5432 through the Compose network. Database and application ports are bound to localhost for local development. Public deployment requires a separate HTTPS and network configuration.

`docker compose up -d postgres` remains available for the Eclipse workflow. Database records are persisted in `cookiegram_pgdata`; container uploads (including product and business images) are persisted in `cookiegram_uploads`. Existing local uploads are not copied automatically into the new container volume. If switching an existing installation to the container, copy the local uploads into the volume after backing them up.

### Initial business data

The initializer creates one settings record when missing ($10.00 delivery fee and 13% HST), a weekly schedule of 9 AM–6 PM if no schedule exists, and the original $24.99 Chocolate Chip Cookie Pizza if the product table is empty. Existing records are preserved; missing days in a partially configured schedule are added as closed. Existing archived products are not recreated. Startup fails if multiple business settings records exist so they can be reviewed instead of deleted automatically.

New PostgreSQL installations start with ordering and the default product disabled. The owner should verify prices, hours, fulfilment, payment settings, inventory quantities and product ingredient requirements, then enable the product and ordering. No fake inventory or demo orders are inserted. The H2 development/test database retains open defaults. Existing databases are not switched to closed automatically.

Hibernate currently updates the schema on startup. This is not a versioned migration system. Back up existing data before upgrading the application; introduce versioned migrations after the ordering schema changes are finalized.

### Database verification

Run the following read-only SQL queries:

```sh
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT current_database(), current_user;"
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name;"
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT id, delivery_fee, hst_rate, accepting_orders FROM business_settings;"
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT day_of_week, opening_time, closing_time, closed FROM business_hours ORDER BY id;"
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT id, name, price, available, archived FROM products;"
docker compose exec postgres psql -U cookiegram -d cookiegram -c "SELECT role, active, COUNT(*) FROM staff GROUP BY role, active;"
```

On a fresh database, expect one settings row, seven business hours rows, and one default product. Restart the application and verify that row counts and owner-edited values remain unchanged. Verify registration, profile updates, password changes, inventory/product changes, and image uploads against PostgreSQL. Recreate only the app container and confirm uploaded images are still displayed.

The existing automated tests use H2, not PostgreSQL. Compile and run them separately, then perform PostgreSQL integration and browser tests. Payment-dependent checks must be repeated after the payment fixes.

### Backup existing data

Create a PostgreSQL custom-format backup before schema changes:

```sh
docker compose exec -T postgres pg_dump -U cookiegram -d cookiegram -Fc -f /tmp/cookiegram.dump
docker cp cookiegram-postgres:/tmp/cookiegram.dump ./cookiegram.dump
```

Store backups securely outside source control and separately back up uploaded images. Never use `docker compose down -v` on a database you need to preserve.
