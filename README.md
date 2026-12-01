# HotelHUB

Booking site for **Hotel De Plaza**, 149/1, Kuda Payagala, Payagala.

Open [http://localhost:8081/HotelHUB](http://localhost:8081/HotelHUB).

## Run

Java 21, Maven, MySQL 8 on port 3306, database `hotelhub`.

Secrets are **not** stored in the repository. Copy `.env.example` to `.env` in the project root (or set the same names as OS / IDE environment variables) before starting the app. `.env` is gitignored and is loaded at startup.

1. Import `src/main/resources/db/hotelhub.sql` if the schema is empty.
2. Set at least:
   - `DB_USERNAME`
   - `DB_PASSWORD`
   - `HOTELHUB_JWT_SECRET` (32+ characters)
3. Optional: `DB_URL` (defaults to `hotelhub` on `localhost:3306`).
4. `mvn spring-boot:run`

PowerShell example:

```powershell
$env:DB_USERNAME = "your-mysql-username"
$env:DB_PASSWORD = "your-mysql-password"
$env:HOTELHUB_JWT_SECRET = "replace-with-a-long-random-secret-32chars-min"
mvn spring-boot:run
```

Password-reset email needs `SPRING_MAIL_USERNAME` and `SPRING_MAIL_PASSWORD`.

### Staff accounts

On a **new** database, set `HOTELHUB_ADMIN_PASSWORD` and `HOTELHUB_DESK_PASSWORD` so the seeder can create the first administrator and front-desk users. If those accounts already exist, leave the seed passwords unset.

Do not commit real passwords. Change any staff passwords that were previously documented in this file.

## Roles

Guests see only their own stays. Reception handles arrivals, messages, and guest needs. Finance handles payments. Administrator has the full live desk.
