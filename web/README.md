# Web planner and server

Both Android apps connect directly to Neon. Run Node for browser access, Gemini quote generation and queued service settings changes. The browser console uses its own ADMIN_TOKEN.

## Run locally

1. Use Node 24. Complete [Neon setup](../docs/sync.md) and set `DATABASE_URL`, `GEMINI_API_KEY` and `ADMIN_TOKEN` in the root `.env`. Generate a unique admin token with `openssl rand -hex 32`. Keep this file private.
2. From this directory run `npm ci` and `npm start`. Open [the planner](http://127.0.0.1:4180) or [Admin](http://127.0.0.1:4180/admin). The planner binds to loopback. Set PORT to change that port.
3. Create an account and save its ID, or use an Android cloud account ID and password. A local-only Android profile first needs a cloud account. The browser keeps the session in tab storage. Sign out before leaving a shared computer.

Plan and Notes support creating, editing and deleting entries. Tasks default to 24 hours. Settings controls the check-in interval, quote language and browser alerts. Browser alerts require an open tab and may be delayed by the browser. Quiet syncs its end time. Open Android to sync before relying on a phone alarm. Usage reports, MP3 clips, app timers and device permissions remain phone features.

The browser reads on sign-in or refresh and saves on submission. If another device writes first, refresh and reapply the edit. The service validates format 2 and calls the same revision-checked sync function as Android.

## React development

`npm start` builds the React client with Vite and starts Node. For hot reload, also run `npm run dev` in a second terminal and open the URL Vite prints. It proxies API requests to Node. Use the same PORT in both terminals. Run `npm run build` for a production bundle alone. The [Admin APK](../admin/README.md) embeds a separate mobile build. Rebuild it to pick up interface changes.

## Operations

- `server.mjs` serves the Vite output from `dist` and two JSON endpoints. `src/main.jsx` handles sign-in, the account directory and shared dialogs. `src/Planner.jsx` holds planner views and editing. `src/reminders.js` handles browser alerts and quotes. `src/mobile.js` sends Admin actions to the native Android HTTPS client over a local message channel. The landscape comes from the Android assets in this checkout.
- `db.mjs` connects to Neon with verified TLS. Startup applies `feed.sql` for the quote table and a read-only function available to the restricted phone login. `quotes.mjs` checks hourly and generates new lines when a batch reaches four hours. Gemini usage may incur charges. A failed refresh preserves the previous lines.
- The service has owner access. Keep it on a trusted machine. For remote use put it behind HTTPS, restrict /admin and /manage to a private network, add per-client request limits and keep secrets and request bodies out of logs. The included sign-in throttle is shared across clients. There is no hosted deployment in this repository.
- For a smoke check create a disposable account, save a task and note, open the account in Admin and check that a competing save fails. Reset its password, verify the old session fails, then delete only that disposable account.
