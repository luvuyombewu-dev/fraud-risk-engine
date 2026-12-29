# Fraud Risk Engine Operations Console

## Requirements

- Node.js 24.24.0 LTS or newer and npm.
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

The login screen requests a CSRF token from `/api/v1/csrf` and sends HTTP Basic credentials to the backend. Credentials remain in application memory and are not stored in browser local storage. Use only the credentials configured for your local environment.

The local HTTP Basic flow and Vite proxy are for development/demo use. Do not expose the dev server or deploy this configuration as a production banking authentication solution. A deployed environment must use HTTPS/TLS and a suitable production identity/session architecture.

## API connectivity

The Vite development server proxies `/api` to `http://127.0.0.1:8081`. If the backend port changes, update `vite.config.ts` to match the backend's actual configured port.

The Overview uses `GET /api/v1/admin/dashboard/summary`. Transaction history uses `GET /api/v1/admin/transactions` with pagination and the backend-supported `status` and `customerId` filters. Missing summary fields are displayed as unavailable; the UI does not substitute sample metrics.
