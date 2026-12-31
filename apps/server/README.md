# Myself Manager Server

The server that keeps every module's data and lets people share it. It runs as the `api` of the [Myself Manager platform](../../platform/README.md), beside Keycloak (sign-in), PostgreSQL and MinIO (the files). Nothing in it is tied to a host, and anyone can run their own: [platform/README.md](../../platform/README.md) says how.

## How it works

- **Spaces.** A module keeps its data in spaces. Everyone has one `personal` space per module, made the first time the module uses the server and never shared. A module that shares makes more spaces: Lists makes one per shared list, Meal Planner one per household.
- **Roles.** Each person in a space is an **owner**, an **editor** or a **viewer**:

  | | Owner | Editor | Viewer |
  | --- | :-: | :-: | :-: |
  | See | ✓ | ✓ | ✓ |
  | Change what is in it | ✓ | ✓ | — |
  | Invite, change roles, remove people, rename | ✓ | — | — |
  | Stop sharing (delete it) | ✓ | — | — |
  | Leave | ✓ if another owner stays | ✓ | ✓ |

  A space always keeps an owner. Someone the person isn't in a space with can't see it: it is "not found".
- **Invites.**
  - An owner invites someone as an editor or a viewer.
  - The invite is a link, `PUBLIC_URL/join/<code>`. Its page opens the app with `myselfmanager://join?server=…&code=…`.
  - A link works once and lasts 7 days, and its owner can withdraw it.
  - The server keeps only the code's hash.
  - An owner can also add, without an invite, someone they already share a space with (`GET /people`).
- **Entries.**
  - A module's things (a list's items, recipes) are entries: a collection, an id and the module's JSON.
  - The last write of an entry wins.
  - Each space numbers its changes (`seq`). A phone asks for what changed after the last number it has (`GET /spaces/<id>/entries?since=`) and sends its own changes in batches (`POST`).
  - It can ask for some collections only (`&collection=food`, repeated for more), and for one entry as it is now (`GET /spaces/<id>/entries/<collection>/<id>`, `404 no_entry` when there is none). Health reads the food and the days the phone doesn't have this way.
  - A deleted entry stays, without data, so every phone hears of it.
- **Live.** While the app is open it listens to `GET /events` (server-sent events). It hears when a space it is in changed, and when its spaces did. The answer carries `X-Accel-Buffering: no`, so an nginx in front passes each event on at once.
- **Files.**
  - Photos and PDFs (`POST /spaces/<id>/media`, at most 25 MB) are kept in MinIO's bucket `myself-manager-media`, at `<module>/<space>/<sha256>`. The api makes the bucket the first time.
  - The people of the space read them with `GET /media/<id>`.
  - Every night the api copies the new files to `DATA_DIR/backups/media`, beside the dumps ([Backups](#backups)).
  - Any S3 can take MinIO's place: `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, and `S3_REGION` if it needs one.
- **The daily copy** (off in the stack).
  - With `EXPORT_DIR` set, every space is written at 03:30 (`EXPORT_AT`, in `TZ`) to `EXPORT_DIR/<module>/<file>.json`, with its people and its entries. To turn it on, give the api a folder and `EXPORT_DIR` in `platform/docker-compose.yml`.
  - The copy is only for reading. Changes go through the app (or the MCP).
- **Deleting an account.** `DELETE /me` deletes the person's sign-in in Keycloak, then every space only they were in, with its files. A shared space they were the last owner of goes to an editor, or else a viewer, whoever joined first. The backups forget them as they expire. The api does it as the realm's client `myself-manager-api`, whose secret is `KEYCLOAK_API_SECRET` and which may only manage users. Without the secret, a server answers `501 no_accounts`.
- **Sign-in.**
  - The app signs in through the phone's browser: the `myself-manager-app` client, authorization code with PKCE, back to `myselfmanager://auth/callback`.
  - It asks for `offline_access`, so the syncs in the background keep working. An offline session ends after 90 days without use.
  - Anyone may create an account, but an account without an invite sees nothing. Sign-ups can be closed ([platform/README.md](../../platform/README.md#after-the-first-start)).
  - At the first sign-in, Keycloak says what the server keeps, with a link to `SITE_URL/privacy.html`, and asks to accept it.
  - With an SMTP server (`SMTP_HOST`), an email is confirmed at sign-up and **Forgot your password?** sends a link. Without one there is neither.
  - Each person can add 2-step verification (an authenticator app) in their account page, `AUTH_URL/realms/myself-manager/account`.
  - The api takes tokens signed by the realm's keys, issued by `AUTH_URL/realms/myself-manager`, for the audience `myself-manager-server`.
  - The app signs in only on HTTPS, with the certificates the phone already trusts. Plain HTTP is allowed only for `localhost`, `127.0.0.1` and an emulator's `10.0.2.2`, for development. An invite to a server without HTTPS offers no sign-in.
  - Keycloak runs on plain HTTP behind the platform's proxy, which ends HTTPS. It builds its addresses from `AUTH_URL` and reads the scheme from `X-Forwarded-Proto`. The api reads the realm's keys inside the stack.
  - The sign-in pages (sign in, create an account, the authenticator, errors, sign out) are Keycloak's own (`keycloak.v2`) in the app's look: the theme `myself-manager`, in `keycloak/themes/myself-manager/login`. It changes only the CSS and some words, so every page Keycloak has keeps working.
  - The account page (`/realms/myself-manager/account`) and the admin console (`/admin`) take the same look from `keycloak/themes/myself-manager/account` and `admin`: only colours, type and shapes over Keycloak's own pages, in `common/resources/css/console.css`. The font and the icon are in `common` too.
  - The image carries the theme, and makes it Keycloak's default (`KC_SPI_THEME__DEFAULT`). So every realm that names no theme of its own has it, `master` included, whose sign-in is the admin console's. Its `email` and `welcome` types are Keycloak's own; they are there so that every type exists.
  - `KEYCLOAK_ADMIN` is only Keycloak's first, temporary admin, made when `master` has no one yet; the console warns about it in a yellow bar. Replace it with a permanent one ([platform/README.md](../../platform/README.md#after-the-first-start)). Keycloak doesn't make it again while `master` has a user.

## The MCP

An assistant (Claude, ChatGPT, Cursor, or any other MCP client) reaches Myself Manager through `POST /mcp`. This is the Model Context Protocol over Streamable HTTP, without a stream: each message gets its answer in JSON, and `GET /mcp` is `405`. The assistant acts as the person who signed in, with that person's role in each space.

| Tool | What |
| --- | --- |
| `list_spaces` | The person's spaces (of one module, or all), with their role in each |
| `get_entries`, `get_entry` | A space's entries, a page at a time (of one collection, or all), or one entry |
| `search` | Entries in any of the person's spaces with some text in them, newest change first (at most 40) |
| `put_entry`, `delete_entry` | Writes an entry whole, or deletes one |
| `add_task` | A task in the person's own Tasks, in a project's first section if one is named |
| `add_to_list` | An item in a list, by its name. A collection's item gets the state the list adds with |
| `log_food` | A meal on a day in Health, then the day's totals again. Health's page shows it |
| `log_workout` | A finished workout in the person's own Workout. Without a plan it is a home session. The phone brings it down on the next sync |
| `get_workout_plan` | The workout plan: its workouts in order, with their exercises, sets, reps and rest |
| `find_exercises` | Exercises of the app's catalogue, by words, part of the body, equipment or muscle |
| `add_workout`, `edit_workout`, `remove_workout` | A workout to do, in the plan. The phone and the watch have it on the next sync |
| `add_recipe` | A recipe in the person's household's Meal Planner, or their own. The assistant reads the recipe page and gives its parts: the server fetches nothing |

- **What may be written.** Each write must have its module's shape (`EntrySchemas`, in `:sharelink`). That covers Tasks, Lists, Meal Planner, Health's food, Workout's sessions and the workouts of its plan. A day of Mind and a day of health are the phone's records: the assistant can read them, but can't write or delete them.
- **What is refused.** A viewer's write and an entry that doesn't fit are refused. The tool answers with what is wrong, and the assistant can try again.
- **Pages in a browser.** A request from a page on another origin (`Origin` other than `PUBLIC_URL`) is refused.
- **Sign-in.**
  - A request without a token gets `401` with `WWW-Authenticate: Bearer resource_metadata="PUBLIC_URL/.well-known/oauth-protected-resource"`. That page (RFC 9728) names Keycloak as the place to sign in.
  - An assistant registers itself (RFC 7591), and Keycloak asks the person whether to let it in, saying what it can do. They take it out again in their account page, under **Applications**.
  - Who may register: any program on the person's own computer (it comes back to `localhost`), and the assistants on the web in the realm's list (Claude, ChatGPT, Cursor, VS Code, n8n). Another one is added in Keycloak: **Clients → Client registration → Anonymous access policies → Trusted Hosts**. The list is what keeps a made-up "Claude" from sending someone's sign-in elsewhere.
  - An assistant's token opens only `/mcp`. The rest of the api takes the app's own (`azp`), so an assistant can't delete the account.
  - A realm made before December 2026 doesn't have this: see [Updating](../../platform/README.md#updating).

To add it to an assistant, give it the address `API_URL/mcp`; it opens the sign-in by itself. In Claude and ChatGPT it is a custom connector, in their settings. In Claude Code:

```bash
claude mcp add --transport http myself-manager https://api.example.com/mcp
```

Then, in Claude Code, `/mcp`, **myself-manager**, **Authenticate**.

## Backups

The platform keeps them in `DATA_DIR/backups` ([how to restore](../../platform/README.md#backups)):

- **`myself-manager-<day>.sql.gz`**, once a day after 04:00: both databases, from the `backup` service, kept for `KEEP_DAYS`.
- **`media/<module>/<space>/<sha256>`**: every file in MinIO, copied by the api at 03:30 (`EXPORT_AT`) when it is new. A file MinIO no longer has stays here for `KEEP_DAYS` more, as long as the dumps that know it.

At start, the api puts back into MinIO every file the database knows of but MinIO lacks, from `BACKUP_DIR/media`. That covers a MinIO that lost its data.

## Tests

```bash
./gradlew :server:test
```

The tests need Docker. They run on a real PostgreSQL through Testcontainers, with tokens signed by the test. `S3MediaStoreTest` runs against the stack's MinIO image. `KeycloakRealmTest` also starts Keycloak with `keycloak/myself-manager-realm.json`, signs in the way the app does, and checks that the api takes the token.

## The code

| File | What |
| --- | --- |
| `Main.kt`, `Config.kt` | Start-up and the settings, from the environment |
| `Server.kt` | The routes |
| `Store.kt` | Everything kept, and the rules: roles, invites, the feed |
| `Auth.kt` | The tokens (Ktor JWT, the issuer's keys) |
| `Mcp.kt` | The MCP: its tools, and where an assistant signs in |
| `Events.kt` | What the apps listening hear |
| `Media.kt`, `S3Media.kt` | The files: `MediaStore`, in S3 (`S3MediaStore`) or, for the tests, a folder |
| `MediaBackup.kt` | The files' copy beside the dumps, and putting them back |
| `Export.kt` | The daily JSON copy |
| `JoinPage.kt` | The invite's page |
| `Dockerfile` | The api's image, built from the repository's root with nothing but Docker (`docker.settings.gradle.kts`) |
| `db/` | PostgreSQL's image: the two databases and their users (`init.sh`), and the daily dump (`backup.sh`) |
| `keycloak/` | Keycloak's image: the realm `myself-manager` and the theme |
| `resources/db/migration/` | The database's schema (Flyway) |

What the app and the server send each other is in `:sharelink`, which both use.
