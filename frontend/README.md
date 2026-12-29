# Fraud Risk Engine Operations Console

## Requirements

- Node.js 24.24.0 LTS or newer and npm.
- For production authentication, an OIDC provider with a registered public SPA client using Authorization Code + PKCE.
- The Fraud Risk Engine backend running on `http://127.0.0.1:8081` (the target in `vite.config.ts`).
- An administrative user with the required backend authority.

## Install and run (Git Bash)

```bash
cd ~/Desktop/fraud-risk-engine/frontend
npm ci
npm run build
npm run dev
```

Open `http://127.0.0.1:5173`.

## Features

- Overview: active rule set, dashboard summary, decision totals, recent investigations, replay totals.
- Transactions: UUID lookup, manual risk evaluation, paginated transaction history, status and customer filters.
- Investigations: queue, case details, assignment, notes and resolution.
- Risk rules: version management, draft rule creation, rule enable/disable, validation and lifecycle actions.
- Replay lab: select a published version, submit a historical replay, and inspect result rows.

## Authentication

### Local demo

With `VITE_OIDC_ENABLED=false` (the default), the console uses the development HTTP Basic account and obtains a CSRF token before state-changing requests. Credentials are held in memory only. Do not expose this mode to untrusted networks.

### Production OIDC

Copy `frontend/.env.example` to `frontend/.env.local` and configure the public OIDC authority, client ID, scope, exact callback URI and post-logout URI. Set `VITE_OIDC_ENABLED=true`. Register the redirect and logout URIs with the identity provider. The client uses Authorization Code + PKCE, keeps access tokens in in-memory storage, and sends them to the API as Bearer tokens. It does not fall back to HTTP Basic when OIDC mode is enabled.

Configure the backend with the same issuer, JWKS endpoint and API audience using `SPRING_PROFILES_ACTIVE=production`, `OIDC_ISSUER_URI`, `OIDC_JWK_SET_URI` and `OIDC_AUDIENCE`. The issuer must include a `roles` claim containing `RISK_ADMIN` for administrators. The identity provider must enable browser CORS for its discovery and token endpoints. Deploy the SPA behind HTTPS and a same-origin reverse proxy for `/api`; never expose the Vite development server as the production origin.

Tokens are not persisted in local/session storage. The console requires a fresh sign-in after a full browser reload. Access-token expiry removes the in-memory identity and requires sign-in again.

## API connectivity

The Vite development server proxies `/api` to `http://127.0.0.1:8081`. If the backend port changes, update `vite.config.ts` to match the backend's actual configured port.

The Overview uses `GET /api/v1/admin/dashboard/summary`. Transaction history uses `GET /api/v1/admin/transactions` with pagination and the backend-supported `status` and `customerId` filters. Missing summary fields are displayed as unavailable; the UI does not substitute sample metrics.
