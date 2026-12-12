# Production hardening — sign-in protection and startup guard

What the `micropay` branch adds to protect staff sign-in, and the settings a production server
must carry. The staff UI's go-live checklist (`mifos-web-next/docs/security/GO_LIVE_CHECKLIST.md`,
section B) links here.

## Components (shipped on the `micropay` branch)

| Piece | Where | Checklist |
|---|---|---|
| Login lockout fires, and lifts after 15 minutes | `MicropayAuthenticationEventsPostProcessor`, `MicropayLoginLockoutExpiry` (security/service) | B1 |
| Two-factor code attempt limit and replay guard | `MicropayOtpAttemptGuard`, used by `MicropayTwoFactorServiceImpl` | B2 |
| Startup guard for production settings | `MicropayProductionConfigGuard` | B3, B4, B5 (in part) |

None of these touch upstream files.

### Login lockout (B1)

Upstream ships the counting (`LoginAttemptEventListener`, FINERACT-2004), but nothing published
authentication events: `SecurityConfig` builds its `ProviderManager` without an event publisher,
and `POST /authentication` calls the `customAuthenticationProvider` bean directly. The post-processor
wraps that bean in a subclass proxy that produces one success or failure event per attempt,
covering both the sign-in endpoint and HTTP Basic on every API call.

The proxy hands those events straight to `LoginAttemptEventListener` and
`MicropayLoginLockoutExpiry` on the request thread. It does not publish them through the
application context: Fineract's `applicationEventMulticaster` runs listeners on its
`FineractEvent-` thread pool, which has no tenant, so every lookup there failed and nothing was
ever counted. As a result a lock is in place before the response goes back.

A sign-in to a locked user gets the same 401 as a wrong password (`LockedExceptionMapper`;
upstream answered 500), so the response does not reveal that an account exists and is locked.

Lockout still needs, per tenant:

1. Global configuration `max-login-retry-attempts` **enabled**, value = attempts allowed (e.g. 5).
2. Each user's **login retry limit** flag on (`isLoginRetriesEnabled` on the user). Upstream
   creates users with it off, and the built-in system user is always exempt.

A lock lifts by itself 15 minutes after the wrong password that caused it
(`MicropayLoginLockoutExpiry`). Attempts made while locked do not extend it. Once it lifts, the
count is reset, so the user gets the full number of tries again. Set
`MICROPAY_SECURITY_LOGIN_LOCKOUT_DURATION` to change the time (e.g. `30m`); `0` turns timed
unlocking off. The time of each user's last wrong password is kept in
`m_micropay_appuser_login_failure` (changelog `micropay_3113`), because upstream records only the
count. A user locked before this was deployed stays locked for the full time from their next
attempt.

An administrator can unlock sooner by turning the user's retry-limit flag off (which resets the
count and unlocks) and back on.

Basic credentials are checked on every API call, so a stale password in an open session (for
example after a password change on another device) also counts toward the limit.

### Two-factor code limits (B2)

- 5 wrong codes lock the user's two-factor step for 15 minutes. The pending emailed or texted
  code is discarded on the fifth failure, and no new code is sent while locked. A correct code
  resets the count.
- An authenticator-app code is accepted once; the same code is refused for 90 seconds (the
  verifier accepts ±1 thirty-second step).
- Codes are compared in constant time.
- The error is `error.msg.twofactor.otp.attempts.exceeded` with the message "Too many wrong
  codes. Wait 15 minutes, then sign in again to get a new code."

State is in memory per node (as are upstream's pending codes). Running more than one Fineract
node needs a shared store first.

### Startup guard

Set `MICROPAY_PRODUCTION=true` on production servers only. Startup then fails, listing each
problem by setting name (never its value), unless all of these hold:

| Setting | Required | Default it rejects |
|---|---|---|
| `FINERACT_SECURITY_2FA_ENABLED` | `true` | `false` |
| `FINERACT_SECURITY_CORS_ENABLED` | `false`, or exact origins in `FINERACT_SECURITY_CORS_ALLOWED_ORIGIN_PATTERNS` | any origin with credentials |
| `SPRINGDOC_API_DOCS_ENABLED`, `SPRINGDOC_SWAGGER_UI_ENABLED` | `false` | `true` |
| `FINERACT_MANAGEMENT_ENDPOINT_WEB_EXPOSURE_INCLUDE` | `health`, unless `MANAGEMENT_SERVER_PORT` moves the actuator to an internal port | `health,info,prometheus` |
| `FINERACT_SERVER_SSL_KEY_STORE` + `FINERACT_SERVER_SSL_KEY_STORE_PASSWORD` | a real keystore and password, or `FINERACT_SERVER_SSL_ENABLED=false` when TLS ends at the reverse proxy | bundled `keystore.jks` / `openmf` |
| `FINERACT_DEFAULT_TENANTDB_PWD`, `FINERACT_HIKARI_PASSWORD` | unique passwords | `postgres` |
| `FINERACT_DEFAULT_TENANTDB_MASTER_PASSWORD`, `FINERACT_DEFAULT_MASTER_PASSWORD` | unique secrets | `fineract` |

Not covered by the guard: the gateway's JWT secret and service account (separate repository),
tenant-level settings stored in the database (`max-login-retry-attempts`, two-factor delivery
method), and network exposure (firewall, reverse proxy).
