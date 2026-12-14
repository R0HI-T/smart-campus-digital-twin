
# Smart Campus Digital Twin & Resource Optimization Platform

A web-based campus management application built to simplify campus room and resource management.

## Tech Stack
- Java 21
- Spring Boot
- MySQL
- HTML
- CSS
- JavaScript
- Maven

## Implemented Features
- Room management
- Add, view, update, and delete room details
- REST API for room operations
- Dashboard for managing room information
- Room details including capacity, building, floor, and facilities

## Project Status
Currently under development. Additional campus management features are planned.

## API Authentication

Business API requests require a signed JWT access token. The public login endpoint is
`POST /api/auth/login`; login accepts a normalized email and password and returns a
Bearer token that expires after 15 minutes. Passwords are stored as BCrypt hashes.

### Local signing key setup

The application uses an RSA key pair and reads PEM file paths from environment variables.
Keep the private key outside this repository; never commit either key. With OpenSSL installed,
create a local development pair in a private directory:

```powershell
New-Item -ItemType Directory -Force "$HOME\.smart-campus"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$HOME\.smart-campus\jwt-private.pem"
openssl pkey -in "$HOME\.smart-campus\jwt-private.pem" -pubout -out "$HOME\.smart-campus\jwt-public.pem"
$env:JWT_ISSUER = "http://localhost:8080"
$env:JWT_AUDIENCE = "smart-campus-api"
$env:JWT_PRIVATE_KEY_PATH = "$HOME\.smart-campus\jwt-private.pem"
$env:JWT_PUBLIC_KEY_PATH = "$HOME\.smart-campus\jwt-public.pem"
```

Set these variables in the same terminal before starting the application. The private key
must be PKCS#8 PEM and the public key must be X.509 PEM. `JWT_ACCESS_TOKEN_SECONDS` can
override the default 900 seconds, within the configured 600–900 second range.
Production deployments should load these paths and keys from protected secret storage.
Because BCrypt supports at most 72 UTF-8 password bytes, choose an administrator password
within that limit.

### Initial administrator

There is deliberately no public registration route, default administrator, or seeded password.
After the `user_account` table has been created, an operator must generate a BCrypt hash locally
using Spring Security's `BCryptPasswordEncoder(12)`, matching the application's configured work
factor, then insert the normalized email, display name, hash, `ADMIN` role, enabled state, and UTC
`created_at`/`updated_at` timestamps through a privileged database session. Never put the plaintext
password or its hash in a committed SQL file, source code, or logs. Subsequent accounts and role
changes require a controlled administrative process; user-management APIs are not part of this
authentication foundation.

### Database rollback

The account table is an additive JPA schema update. No existing room, equipment, allocation, or
booking rows are rewritten, and `schema.sql` remains unchanged. If application code is rolled
back, leave the account table and its data in place; do not drop it automatically.

## Future Enhancements
- Resource allocation
- Conflict-free scheduling
- Equipment management
- Predictive maintenance
- Analytics dashboard
- Role-based access control

## Run Locally
1. Clone this repository.
2. Open the project in your IDE.
3. Configure your MySQL database.
4. Run the Spring Boot application.
5. Open `http://localhost:8080` in your browser.

## Author
Kshirsagar Rohit
B.Tech Information Technology Student | 2027
