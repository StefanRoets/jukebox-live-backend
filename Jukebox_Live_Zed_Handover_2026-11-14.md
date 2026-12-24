# Jukebox Live — Hosted Deployment & Architecture Handover
**Prepared:** 14 November 2026  
**For:** The AI assistant working inside Zed IDE  
**Project status:** Development remains local. The hosted architecture below is the agreed direction for future work, not something that has already been implemented.

---

## 1. Purpose of this handover

Continue development of the existing Jukebox Live application in the current IntelliJ/Zed project. The immediate objective is to prepare the existing application for a future hosted deployment while keeping the application running locally during development.

Do not start a rewrite, replace the technology stack, or assume the hosted services have already been configured. First inspect the actual current project and report what exists.

The user has invested substantial time in this existing application and wants careful, incremental changes.

## 2. Existing project and local development are still the source of truth

The project is an existing **Next.js frontend + Java Spring Boot backend** application.

Known project details from previous work:

- Project root previously reported as:
  `C:\Users\stefa\IdeaProjects\juke-box-live-platform-development`
- Backend previously reported as:
  `C:\Users\stefa\IdeaProjects\juke-box-live-platform-development\jukebox-live-backend`
- Frontend: Next.js / React / TypeScript.
- Backend: Java 21, Spring Boot 3.3.5, Gradle wrapper 8.14.6.
- Database: PostgreSQL, managed with Flyway migrations.
- Real-time updates: WebSockets / STOMP.
- Backend local port previously used: `8082`.
- Frontend local port previously used: `3000`.
- Local PostgreSQL database previously used: `jukebox_live_dev`.
- Local PostgreSQL service previously reported as PostgreSQL 16 on Windows.
- Frontend package manager: pnpm; project README specified pnpm 12.3.4.

These details are historical context, not permission to assume paths, versions, configuration or ports are unchanged. Inspect the current checkout before relying on them.

**Important:** The application is still being run and tested locally. Keep local development working throughout the preparation process. Do not change local configuration to point at a hosted production database.

## 3. Agreed future hosting architecture

The intended architecture is:

| Service | Responsibility |
|---|---|
| **Vercel** | Hosts the Next.js frontend / public website |
| **Render** | Hosts the existing Java Spring Boot backend (Gradle) |
| **Neon** | Hosts PostgreSQL only; it does not replace the Java backend |
| **Cloudflare R2** | Private, centrally managed shared music-file storage |
| **Brevo** | Sends transactional account emails |

### Important separation of responsibilities

- Render continues to run the complete Spring Boot application and all business logic.
- Neon is only the hosted SQL/PostgreSQL database. Spring Boot connects to it using JDBC.
- Cloudflare R2 stores music files; it is not the application's database.
- Brevo sends emails; it does not authenticate users or manage their credits.
- Vercel serves the frontend; it does not replace the Spring Boot backend.

Do not move business logic, authentication, credit handling or party management into Supabase or another backend-as-a-service platform. The user has chosen to retain Java Spring Boot.

## 4. Accounts, login and credits — critical requirements

A previous discussion corrected an incorrect assumption that party guests could simply join anonymously with a display name.

**Both administrators and ordinary users/guests need persistent accounts.**

### User accounts

- Each user has an account with a username and password.
- The intended login experience is username + password.
- The account persists across parties and visits.
- User identity and credit balance must not be tied to a temporary party session.
- Email may be collected for account verification and password recovery, depending on the existing registration design.
- Do not change the existing authentication design without inspecting it and presenting a proposal first.

### Admin accounts

- Admins sign in with their username and password.
- Admins can manage the venues/parties they are authorised to manage.
- Admin permissions must be enforced server-side.
- An admin must not automatically gain access to another venue's private data.

### Ordinary users

- Users also sign in with their own username and password.
- After signing in, they can join a party created by an admin, for example using a QR code or party joining link.
- The joining link/QR code identifies the party; it does not replace user authentication.
- A user should retain their account and credit balance after a party ends.

### Credits

- Admins must be able to allocate credits to registered users.
- Credits belong to the individual user account, not merely to a party or temporary guest session.
- Credit grants, spends, balances and expiry must remain consistent with the existing application's business rules.
- Preserve the current credit ledger and expiry semantics. Do not simplify, migrate, backfill, reset or redesign credit records without a documented audit and explicit approval.
- Venue/party rules must not accidentally allow one venue to access another venue's users, balances or transactions.

This is a core product requirement. Any hosted design must preserve it.

## 5. Brevo — chosen email provider

The user has chosen **Brevo**, not Resend, for Jukebox Live.

Intended uses:

- Registration / account verification emails.
- Password-reset emails.
- Other necessary transactional account emails.

Brevo is only the email delivery provider. The Spring Boot backend remains responsible for account creation, password validation, token generation, expiry, one-time use and authorisation.

Do not introduce Resend as a second provider.

The user does not currently use their own sending domain. Before implementation, verify Brevo's current sender-address/domain verification requirements and free-plan restrictions using current official documentation. Do not assume that choosing Brevo automatically removes all sender-verification requirements. Report any blocker clearly.

Keep API keys and SMTP credentials in server-side environment variables/secrets. Never expose them in frontend code, browser bundles, Git or logs.

## 6. Neon — hosted PostgreSQL only

Neon is the preferred hosted SQL option under consideration.

The intended connection is:

`Vercel frontend → Render Spring Boot backend → Neon PostgreSQL`

Requirements:

- Keep the existing PostgreSQL schema and Flyway migration approach.
- Inspect the current datasource configuration and migration history before making changes.
- Use environment-specific configuration so local development continues to use local PostgreSQL.
- Render's hosted Spring Boot service should connect to Neon using server-side credentials.
- Never commit database URLs, usernames, passwords or connection strings.
- Check Neon's current free-tier limits, compute sleep/scale-to-zero behaviour, connection limits, pooling guidance, backups and usage restrictions before relying on it.
- Do not use a free hosted database as the only copy of important production user/credit data without a backup and recovery plan.
- Do not point local development at the hosted database by default.
- Do not run Flyway migrations against any hosted database until the user explicitly approves the target and migration plan.

Supabase was discussed but is not the preferred choice. The user clarified that only the SQL database might be hosted there; however, the current direction is Neon because it keeps the architecture simple and leaves the Java backend intact.

## 7. Render — Spring Boot backend

Render will host the existing Spring Boot Java backend. It is not the frontend host and it is not the music bucket.

The Render service is expected to handle:

- Registration and authentication.
- Admin and ordinary user accounts.
- Venue/tenant management and authorisation.
- Party creation and joining.
- Credit allocation, expiry and spending.
- Music catalogue/provider selection and playback authorisation.
- Song requests and queues.
- Playback state and player coordination.
- WebSocket/STOMP real-time updates.
- Communication with Neon, Brevo and Cloudflare R2.

### Free tier expectations

Render free tier may be useful for an initial mockup and technical deployment test, but it should not be treated as a dependable live-venue service.

Previously discussed free-tier caveats include:

- Free web services can sleep after inactivity and have cold starts.
- Free CPU/RAM resources are limited.
- WebSockets may be supported, but that does not make the service reliably always-on.
- Free PostgreSQL is not suitable for permanent data; this is one reason Neon is being considered.
- Free service limits and policies can change.

Before making any cost or capacity claim, check Render's current official documentation and pricing. Do not assume that a free instance can support several busy venues.

### Critical multi-instance concern

Earlier inspection of the project found that `PlaybackLeaseService` used an in-memory `HashMap` keyed by party ID with a 30-second lease. If that is still true:

- It will not be shared across multiple backend instances.
- It is lost on process restart.
- It can lead to inconsistent player ownership if the service is scaled horizontally.

Inspect the current implementation. Do not scale to multiple instances until player leases and any other shared coordination state are implemented using a suitable shared, atomic/durable mechanism (for example PostgreSQL or Redis, depending on the design). Do not silently replace it.

Also inspect any other in-memory state that would become unsafe across restarts or instances.

## 8. Cloudflare R2 — shared private music storage

The intended model is one shared, centrally managed Cloudflare R2 bucket owned by the platform operator.

- The initial intended storage allowance/starting point discussed was around 10 GB, but this must not be hardcoded into the application.
- Storage can grow as the music library and business grow.
- Multiple venues may use the same centrally hosted music library.
- Venue queues, party state, users, credits and playback sessions remain independent.
- A shared music library must never mean shared venue data.

### Security and delivery

The bucket must not be exposed as an unrestricted public music bucket.

Intended flow:

1. A signed-in user requests or plays a track in a party.
2. The Spring Boot backend checks the user's session, party/venue context and playback entitlement.
3. The backend issues appropriately scoped, short-lived access (for example, a presigned R2 URL) or uses another secure delivery mechanism.
4. The authorised player retrieves the audio from Cloudflare's delivery infrastructure.

Prefer direct authorised delivery from Cloudflare to the player so that every byte of audio does not pass through Render. Render must remain responsible for authorisation and playback coordination.

Never expose R2 access keys or secret credentials in the frontend.

Before implementing, investigate:

- R2 S3-compatible API configuration and credentials.
- Presigned URL expiry and scope.
- Object key naming and tenant/track access rules.
- HTTP Range requests and seeking support.
- MIME types and browser audio compatibility.
- CORS for the actual Vercel frontend origins.
- CDN/cache behaviour and cache-key security.
- Whether a URL can be shared outside its intended context until expiry.
- R2 current storage, Class A/Class B request allowances, and egress pricing.

Do not claim that R2 usage is only based on calls: storage and request classes both matter. R2 internet egress is currently advertised as free, but confirm current official pricing before cost estimates.

### Music source selection

The user previously discussed a music-source selector in admin settings:

- **Spotify** for home/private use, subject to Spotify's API rules, account/device requirements and licensing terms.
- **Hosted Music Library (Cloudflare R2)** for establishments using the centrally hosted music library.
- The existing local filesystem music provider may remain useful for local development.

Do not assume Spotify is permitted for public/commercial venue playback. Do not implement public venue Spotify playback without checking current Spotify terms and applicable music licensing. Do not remove the existing local provider without approval.

## 9. Public website versus protected application features

The public-facing mockup/test website is intended to remain publicly accessible. Do not add a site-wide access gate just to view the frontend.

However, public website visibility does **not** mean that application data or APIs are public.

Keep the following protected:

- Admin dashboard and admin actions.
- User account information.
- Credit balances and transactions.
- Venue/party management.
- Queue mutations and playback control.
- Private R2 music objects and credentials.
- Database and email-provider credentials.

Enforce permissions in Spring Boot, not only by hiding frontend controls.

## 10. Local architecture and existing playback design

Historical inspection of the source showed:

- The frontend uses a native browser HTML `<audio>` player in `components/jukebox/global-audio-player.tsx`.
- Spring Boot provides an audio endpoint with HTTP Range handling and scoped/signed audio tokens.
- The app is not a Spotify player, VLC server or Java audio engine.
- The local library scanner indexes audio files such as MP3, M4A, FLAC and WAV and reads metadata; it should not modify source audio files.
- One authoritative player is intended per party/venue context.
- Player lease, heartbeat, queue completion, auto-next and reconnect behaviour are important.

Inspect current code before relying on these exact file names or implementation details. Do not replace HTML5 audio, introduce a new playback engine, install Howler/Tone/VLCJ or change the streaming architecture without a measured reason and explicit user approval.

A Render service cannot physically output sound through venue speakers. The actual player must run on a device/browser connected to the venue's audio output, unless a separate local playback agent is deliberately designed.

## 11. Known historical test/progress notes — verify before relying on them

These were SWE-reported in earlier work and have not been independently rerun by this handover:

- Backend test suite had reached a reported 152 passing H2 tests at one stage.
- Credit concurrency test reportedly passed 10/10 clean-state runs.
- Frontend tests reportedly passed 17/17.
- `pnpm tsc --noEmit` reportedly exited successfully.
- Playback queue event handling and autoplay/resume behaviour had received fixes.
- Player lease heartbeat/reclaim behaviour had received fixes.
- Artwork cache behaviour had received fixes.
- Local PostgreSQL 16 was installed and the `jukebox_live_dev` database was recreated on 30 October 2026; Flyway migrations V1–V5 were reported applied.
- A LAN CORS issue was reported for frontend `http://192.168.8.111:3000` calling backend `http://192.168.8.111:8082`. A proposed fix was given, but no confirmed completion report is available.
- Full real-browser, real-audio and multi-device LAN playback had not been completely verified.

Do not claim any of these are currently passing without checking the current project and running the relevant tests.

## 12. Required working rules for the Zed AI

These rules are important:

1. **Start with read-only inspection.** Inspect the current project tree, README files, frontend and backend configuration, datasource settings, Flyway migrations, authentication, credit logic, party/tenant model, WebSocket configuration, player lease and music provider abstractions.
2. **Report before changing code.** Explain what already exists, what is missing for the proposed hosted architecture, and any conflicts.
3. **Do not rewrite the project.** Keep the current Next.js + Spring Boot + Gradle + PostgreSQL architecture.
4. **Do not overwrite the current project with an old ZIP or snapshot.** Historical ZIPs are references only, not the current source of truth.
5. **Do not change local development to use hosted services by default.** Keep local PostgreSQL and local music workflows available.
6. **Do not access or modify production data.** No production database changes, music-file changes, migrations, resets or cleanup.
7. **Do not run destructive database commands.** Never drop, recreate, truncate or reset the local database without explicit approval.
8. **Do not alter credit semantics casually.** No synthetic grants, backfills, balance resets, fallback removal or ledger migrations without audit and explicit approval.
9. **Do not expose secrets.** No API keys, passwords, DB URLs or tokens in source control, frontend variables, screenshots or logs. If an existing secret is discovered in tracked files, report it without repeating the value.
10. **Do not create cloud services or accounts, change billing, deploy, push commits or connect third-party accounts without the user's explicit approval.**
11. **Do not claim tests passed unless they were actually run.** Report exact command, environment, result and limitations.
12. **Do not diagnose partial logs while SWE/Zed is still working.** Wait for a completed report or a specific request to investigate.
13. Keep changes small, explain the reason, list changed files and provide a rollback plan.
14. Ask one concise question if an essential decision is missing. Do not burden the user with a large questionnaire.

## 13. Suggested implementation plan — one phase at a time

Do not execute all phases automatically. First complete Phase 0 and present findings. Wait for user approval before implementation.

### Phase 0 — Read-only project audit (do this first)

Inspect and report:

- Current frontend/backend folder structure and build commands.
- Current local run configuration and ports.
- Current datasource configuration and Flyway migrations.
- How authentication and user registration work today.
- Whether ordinary users already have persistent username/password accounts.
- How admin and ordinary-user roles are enforced.
- How credits are granted, expired, spent and linked to users/parties.
- How venues/tenants and party isolation are represented in the database and API.
- WebSocket/STOMP authentication and topic authorisation.
- Player lease implementation and other in-memory shared state.
- Existing music source/provider abstraction and audio delivery endpoint.
- Existing email sending or verification/reset functionality.
- CORS configuration and current local LAN behaviour.
- Tests that cover the critical flows.

Deliver a gap analysis against this handover. Make no code changes in this phase.

### Phase 1 — Local readiness and configuration separation

Only after approval:

- Ensure local and hosted profiles/configuration are cleanly separated.
- Keep local PostgreSQL as the default local development database.
- Define server-side environment-variable names for hosted configuration without adding real secrets.
- Confirm the app can still start and test locally.
- Document how to run frontend and backend locally.
- Do not point local development to Neon.

### Phase 2 — Hosted PostgreSQL preparation

Only after approval:

- Prepare a Neon PostgreSQL project manually with the user.
- Verify current Neon limits and connection guidance.
- Configure Render-side environment variables for the Neon connection.
- Review Flyway migration history and test migrations against a disposable test database first.
- Establish backup/restore expectations.
- Do not run migrations against the actual hosted database until the user approves.

### Phase 3 — Brevo transactional email

Only after approval:

- Confirm sender verification and domain requirements in Brevo.
- Set up a test sender and test recipients as allowed by the account.
- Implement or configure registration verification and password reset only after auditing existing auth flows.
- Keep token generation, expiry, single-use validation and password updates in Spring Boot.
- Store Brevo credentials only in Render environment secrets.
- Test locally using a safe test configuration where possible.

### Phase 4 — Cloudflare R2 integration

Only after approval:

- Set up a private test bucket.
- Define object key and metadata conventions.
- Add server-side R2 credentials.
- Implement secure short-lived playback access.
- Test Range requests, seeking, CORS and browser playback.
- Ensure users cannot obtain arbitrary objects or another venue's protected data.
- Do not upload or alter the user's real music library without approval.

### Phase 5 — Render backend deployment

Only after approval:

- Confirm Java version, Gradle build, start command, port binding and health checks.
- Configure CORS for the actual Vercel frontend domain(s).
- Configure Neon, Brevo and R2 secrets server-side.
- Confirm WebSocket/STOMP support and reconnect behaviour.
- Resolve shared player lease/state requirements before considering multiple instances.
- Deploy a test instance first.
- Check logs and test authentication, user credits, party joining, venue isolation, WebSockets and playback.
- Treat Render free tier as a development/mockup option, not a live-venue reliability guarantee.

### Phase 6 — Vercel frontend deployment

Only after approval:

- Connect the existing frontend repository/branch to Vercel.
- Configure the backend API base URL as a public frontend environment variable where appropriate.
- Never put server-side secrets in `NEXT_PUBLIC_` variables.
- Verify the public mockup is viewable without a site-wide access gate.
- Keep all application operations protected by backend authentication and authorisation.
- Verify login, registration, party joining, credits and live queue updates against the hosted backend.

### Phase 7 — Multi-venue and operational testing

Before any real venue use, test:

- Two or more separate venues and parties.
- Separate users, credit balances, queues and playback state.
- User login and joining via party link/QR.
- Admin credit allocation to registered users.
- Credit expiry and spending consistency.
- Player ownership, heartbeat, reconnect and failover.
- WebSocket isolation and authentication.
- R2 access authorisation, URL expiry and audio Range requests.
- Backend restart behaviour and database recovery.
- Load, memory, CPU, connection and request usage.
- Monitoring, logs, backups and incident recovery.

Do not describe the system as production-ready until these tests have actually been completed.

## 14. Immediate instruction to the Zed AI

**Start with Phase 0 only.**

Do a read-only audit of the current local Jukebox Live project. Do not edit files, install packages, alter the database, connect accounts or deploy anything.

Return a concise but thorough report with:

1. What is already implemented.
2. What is missing or needs verification for the proposed hosted architecture.
3. Any security or multi-venue blockers.
4. Any changes that would be needed later, grouped by phase.
5. Exact files/classes/configuration involved.
6. Tests that can verify each critical area.

Wait for the user's approval before making any changes.

---

**Final reminder:** Jukebox Live remains a local IntelliJ/Zed development project today. The Vercel + Render + Neon + Cloudflare R2 + Brevo architecture is the agreed direction for a future hosted version. Preserve the current local application while preparing for that transition incrementally.
