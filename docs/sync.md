# Neon sync

Sankalp works locally without a database. A private build can also save a profile to a dedicated Neon project. Each device has its own session. Save the account ID from Profile and the password somewhere safe. The illustrated name is for display and can repeat. There is no email or password recovery flow.

## First setup

1. Put the owner connection string in `DATABASE_URL` in the repository root `.env`. Keep that file private. Rotate a password shared in chat in the Neon Console, then update this file. The URL must include the database name. Both direct and pooled Neon hosts are supported.
2. From the repository root, with Node.js 22.9+ and PostgreSQL 17+ command-line tools on PATH, run `node android/app/cloud/provision.mjs`. No npm packages are needed. The script invokes psql with certificate verification and required channel binding. It creates the private schema, the SQL login, the sync function and the pgcrypto extension if absent.
3. The script tests a temporary profile, password rejection, token isolation, stale writes, restore and deletion of a temporary profile inside a rolled-back transaction. It saves a restricted connection string in the ignored file `android/app/cloud/client.properties`. Back up that file privately before switching projects. Provisioning again on the same project reuses the existing credentials. If the file is missing, restore it before rerunning.
4. Tap **About app** in Profile six times to reveal Developer. Rebuild the private APK or enter the generated `CLIENT_URL` value in Profile → Developer → DB URL. Only use a project you control. Switching endpoints disconnects the current session and keeps the local planner. Create a new account to upload that copy or restore an existing account to replace it.

Keep both credentials and any configured APK out of public repositories. The owner password stays on the development machine. A restricted SQL login in a private APK **can be extracted**. Anyone holding it can connect, consume Neon resources, change that login's password and register new accounts. PostgreSQL privileges granted to PUBLIC also apply. Use one dedicated project with no unrelated data. For public distribution, put a rate-limited API in front of Postgres and remove SQL credentials from the app.

## Storage and access

The migration adds two tables inside `sankalp`. The profile row stores the UUID, display name, salted bcrypt password hash at cost 12, planner JSON and a monotonically increasing server revision. The sessions table maps a SHA-256 digest of a random 32-byte token to a profile ID. Sessions persist until revoked. A database owner can revoke all sessions for one profile by deleting only its rows in `sankalp.sessions` using the profile ID. Restoring with the password creates another session.

The SQL-created `sankalp_client` role receives schema usage and permission to execute `sankalp.sync`. It has no direct read or write grants on either table. The function runs with the owner's privileges, checks the account and credential and uses a fixed search path. Provisioning refuses an unrelated schema or a role with elevated access. Keep the schema containing pgcrypto writable only by trusted database administrators.

Android stores the session and any connection override together in encrypted, private preferences. The AES-GCM key lives in Android Keystore. The account password is used only during create or restore. A session is bound to its exact URL. A different build default requires a new sign-in unless the phone has an explicit override. The app tests a replacement URL before clearing the old session. Using the build default on a build without a connection returns to offline mode.

Planner format 2 includes task posting and completion instants, deadlines, per-task reminder windows, notes, an active pause and the task notification cadence. The weather cache, app usage, extensions, alert limits, alarm audio, custom notification audio and Gemini keys remain local. Planner data is readable by the owner. TLS protects network traffic. A successful Reset DB writes an empty planner for the current account and retains the profile. It does not delete other accounts or erase historical database backups.

## Protocol for another client

Use the [Neon HTTP transport](https://neon.com/docs/serverless/serverless-driver) with parameter binding. The query is shared across operations.

```sql
SELECT sankalp.sync($1::text, $2::uuid, $3::text, $4::text, $5::bigint, $6::jsonb)::text AS result
```

| Operation | Account UUID | Credential | Name | Expected revision | Planner |
| --- | --- | --- | --- | --- | --- |
| check | null | null | null | null | null |
| create | New random UUID | Password | Generated name | null | Local copy |
| restore | Saved ID | Password | null | null | null |
| read | Saved ID | Session token | null | null | null |
| write | Saved ID | Session token | null | Last server revision | New copy |
| delete | Saved ID | Session token | null | null | null |

Passwords need at least 8 characters and may occupy up to 64 UTF-8 bytes. The document is one [planner object](../android/docs/data.md) limited to 2 MiB in PostgreSQL's JSONB text representation. Create, restore, read and write return `id`, `name`, `revision` and `planner`. Create and restore also return `token`. Delete returns only `{"deleted":true}` on success. Check returns `{"ok":true}`. Errors use the `error` field with `invalid`, `unauthorized` or `conflict`.

The server revision starts at 1 and changes only on successful writes. The planner's internal revision is a separate local counter. Compare the last synced local revision before replacing local state. If both devices edited the planner, let the user choose a whole copy. Keep unsynced edits on the phone during network failures. Android retries on later changes or when returning to the app. Future clients must preserve the same date, time, session and reminder semantics.

## Account deletion

The confirmed **Delete account** action sends `delete` with the current profile ID and session token. `sankalp.sync` validates that pair, deletes that one profile and uses the sessions table’s cascading foreign key to revoke every session. The client requires `{"deleted":true}` before clearing local data. On a missing response the local copy remains, even if the server already committed. Check the database before retrying after an uncertain network failure. Other devices can retain offline copies but their sessions cannot sync.

The provisioner installs this function on existing databases. Its rollback check uses a temporary UUID, rejects an invalid deletion, deletes the test profile, confirms password restore fails, reuses the UUID and verifies that neither old session works. It never uses a registered account for this check.
