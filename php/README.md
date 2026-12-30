# आवक-जावक व्यवस्थापन — PHP API

PHP 8.3 port of the Spring Boot API. It keeps the `/api/v1` routes and JSON
contract and reads/writes the same Marathi-named MySQL tables. No schema change
is required for an existing Spring Boot database, but the one-time account
migration below is required to apply the new usernames and credentials.

## Run with Docker

From this directory:

```sh
docker compose up --build
```

The API listens on `http://localhost:8080/api/v1`. The compose configuration
initializes a fresh MySQL volume from the existing standalone Marathi schema.
For an existing database, configure `DB_URL`, `DB_USER`, and `DB_PASSWORD` for
the current database instead; do not run the standalone schema against an
already populated database.

For a local PHP Apache setup, enable `pdo_mysql`, `mbstring`, `intl`, and
`mod_rewrite`, then serve `public/`. `intl` provides the same NFC normalization
used by Java. `SESSION_FILE` can point to writable shared file storage; it
defaults to a file in the system temporary directory. Sessions remain
server-side and logout invalidates their bearer tokens without adding tables.

`APP_CORS_ORIGIN` defaults to `http://localhost:5174`. The database defaults
mirror `application.yml`: database `inward_outward_db`, user `root`, password
`root@123`. Keep credentials in environment variables in deployed environments.

## Account usernames

The initial Nashik office uses `nashik-101-inward` and
`nashik-101-outward`; each additional office in Nashik increments the office
number. Karyasan accounts are office-scoped, for example
`nashik-101-karyasan1(1)`. Every provisioned account's password is its username.
Sub-Karyasan accounts are restricted to their assigned sub-Karyasan.

Before using an existing database with this account convention, back it up and
run `php scripts/migrate_accounts.php` from this directory with the same
`DB_DSN` or `DB_URL`, `DB_USER`, and `DB_PASSWORD` settings used by the API. The
script renames the generated office accounts, sets every existing user's
password to their username, and provisions any missing office/Karyasan accounts.
Fresh databases initialized from the standalone schema already use this
convention.

Username-equals-password credentials are weak. Use this only on a trusted
deployment and plan a proper password-reset and hashing flow before exposing
the system to an untrusted network.

## API coverage

Authentication and session routes, super-admin regions/years/users and backup
routes, letter create/update/delete/list/detail, serial previews, forwarding,
decisions, outward dispatch, action/reminder management, histories, and the
dashboard are implemented. The API intentionally retains the source backend's
authorization behavior: only super-admin routes require authentication, while
letter access checks apply when a valid user token is supplied. Letter workflows
and the database schema remain unchanged; account provisioning follows the
conventions documented above.
