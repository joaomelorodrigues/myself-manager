# Myself Server

The server that keeps every module's data and lets people share it. Phones reach it over the VPN; no public domain is needed. It is one Docker stack, `myself-server`, and nothing in it is tied to a Synology:

| Service | What |
| --- | --- |
| `api` | The Myself Server (Kotlin, Ktor): spaces, people and roles, invites, entries, files, the daily JSON copy |
| `keycloak` | Sign-in (OpenID Connect): accounts, passwords, 2-step verification. The realm `myself` comes from `keycloak/myself-realm.json` |
| `db` | PostgreSQL 18: the api's database and Keycloak's, each with its own user |
| `backup` | Once a day, a dump of both databases to `BACKUP_DIR`, kept for `KEEP_DAYS` |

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
  - The invite is a link, `PUBLIC_URL/join/<code>`. Its page opens the app with `myself://join?server=…&code=…`.
  - A link works once and lasts 7 days, and its owner can withdraw it.
  - The server keeps only the code's hash.
  - An owner can also add, without an invite, someone they already share a space with (`GET /people`).
- **Entries.**
  - A module's things (a list's items, recipes) are entries: a collection, an id and the module's JSON.
  - The last write of an entry wins.
  - Each space numbers its changes (`seq`). A phone asks for what changed after the last number it has (`GET /spaces/<id>/entries?since=`) and sends its own changes in batches (`POST`).
  - It can ask for some collections only (`&collection=food`, repeated for more), and for one entry as it is now (`GET /spaces/<id>/entries/<collection>/<id>`, `404 no_entry` when there is none). Health reads the food and the days the phone doesn't have this way.
  - A deleted entry stays, without data, so every phone hears of it.
- **Live.** While the app is open it listens to `GET /events` (server-sent events). It hears when a space it is in changed, and when its spaces did.
- **Files.**
  - Photos and PDFs (`POST /spaces/<id>/media`, at most 25 MB) are kept in `MEDIA_DIR/<module>/<space>/<sha256>`.
  - The people of the space read them with `GET /media/<id>`.
- **The daily copy.**
  - At 03:30 (`EXPORT_AT`, in `TZ`), every space is written to `EXPORT_DIR/<module>/<file>.json`, with its people and its entries.
  - The copy is only for reading. Changes go through the app (or the MCP).
- **Sign-in.**
  - The app signs in through the phone's browser: the `myself-app` client, authorization code with PKCE, back to `myself://auth/callback`.
  - It asks for `offline_access`, so the syncs in the background keep working. An offline session ends after 90 days without use.
  - Anyone who reaches Keycloak may register. Only the VPN reaches it, and an account without an invite sees nothing.
  - Each person can add 2-step verification (an authenticator app) in their account page, `AUTH_URL/realms/myself/account`.
  - The api takes tokens signed by the realm's keys, issued by `AUTH_URL/realms/myself`, for the audience `myself-server`.

## The MCP

An assistant such as Claude Code reaches Myself through `POST /mcp`. This is the Model Context Protocol over Streamable HTTP, without a stream: each message gets its answer in JSON, and `GET /mcp` is `405`. The assistant acts as the person who signed in, with that person's role in each space.

| Tool | What |
| --- | --- |
| `list_spaces` | The person's spaces (of one module, or all), with their role in each |
| `get_entries`, `get_entry` | A space's entries, a page at a time (of one collection, or all), or one entry |
| `search` | Entries in any of the person's spaces with some text in them, newest change first (at most 40) |
| `put_entry`, `delete_entry` | Writes an entry whole, or deletes one |
| `add_task` | A task in the person's own Tasks, in a project's first section if one is named |
| `add_to_list` | An item in a list, by its name. A collection's item gets the state the list adds with |
| `log_food` | A meal on a day in Health, then the day's totals again. Health's page shows it |
| `add_recipe` | A recipe in the person's household's Meal Planner, or their own. The assistant reads the recipe page and gives its parts: the server fetches nothing |

- **What may be written.** Each write must have its module's shape (`EntrySchemas`, in `:sharelink`). That covers Tasks, Lists, Meal Planner and Health's food. A workout, a day of Mind and a day of health are the phone's records: the assistant can read them, but can't write or delete them.
- **What is refused.** A viewer's write and an entry that doesn't fit are refused. The tool answers with what is wrong, and the assistant can try again.
- **Pages in a browser.** A request from a page on another origin (`Origin` other than `PUBLIC_URL`) is refused.
- **Sign-in.**
  - A request without a token gets `401` with `WWW-Authenticate: Bearer resource_metadata="PUBLIC_URL/.well-known/oauth-protected-resource"`. That page (RFC 9728) names Keycloak as the place to sign in.
  - The realm has a client for this, `myself-mcp`: public, authorization code with PKCE, back to `http://localhost:33418/callback`.

To add it to Claude Code, with the VPN on:

```bash
claude mcp add --transport http --client-id myself-mcp --callback-port 33418 myself http://<NAS>:4010/mcp
```

Then, in Claude Code, `/mcp`, **myself**, **Authenticate**. Keycloak opens in the browser.

Recent versions of Claude Code send sign-in credentials only to a token endpoint on HTTPS (or `localhost`). Over the VPN with plain HTTP, you have two choices:

- put Keycloak behind the reverse proxy with a certificate and set `AUTH_URL` to it (see [On the NAS](#on-the-nas));
- start Claude Code with `MCP_SDK_GENERATION=v1`.

## On the Mac

You need Docker Desktop and JDK 21.

```bash
./gradlew :server:installDist
docker build -t myself-server:latest server
docker build -t myself-db:latest server/db
docker build -t myself-keycloak:latest server/keycloak
cp server/env.example server/.env         # then set the passwords (letters and digits, 16 or more)
docker compose -f server/docker-compose.yml --env-file server/.env up -d --wait
curl http://127.0.0.1:4010/health          # the api
open http://127.0.0.1:4011/admin           # Keycloak's console (KEYCLOAK_ADMIN)
docker compose -f server/docker-compose.yml --env-file server/.env down
```

The data stays in `server/data/`, which is not in git.

## On the NAS

Portainer runs the stack `myself-server`, and `server/deploy-portainer.sh` builds the images on the NAS and creates or updates the stack. It reads `server/.env.production` (not in git): `PORTAINER_URL`, plus every variable of `env.example`. Set these as follows:

| Variable | What to set |
| --- | --- |
| `PUBLIC_URL`, `AUTH_URL` | The NAS's address as phones on the VPN see it, with `API_PORT` and `AUTH_PORT`. Example: `http://10.0.0.5:4010` and `http://10.0.0.5:4011`. The tokens' issuer is built from `AUTH_URL`, so changing it later signs every phone out. |
| `DATA_DIR` | Outside the shared folders. Example: `/volume1/docker/myself-server`. |
| `MEDIA_DIR`, `EXPORT_DIR`, `BACKUP_DIR` | With the Myself files. Example: `/volume1/joao-personal/Myself/Media`, `…/Export` and `…/Backups`. Never `/homes`. |
| `APP_UID`, `APP_GID` | A user who may write those three folders. |

The folders must exist before the first deploy. Then:

```bash
CHECK_ONLY=1 server/deploy-portainer.sh   # checks the token, Portainer, the ports and the settings; changes nothing
server/deploy-portainer.sh                # builds the three images on the NAS and creates or updates the stack
```

The Portainer token comes from `$PORTAINER_TOKEN` or `~/.portainer-token`. The VPN must be on, and `jq` installed.

HTTPS is optional over the VPN. To use it, put the api and Keycloak behind the reverse proxy with a certificate, and set `PUBLIC_URL` and `AUTH_URL` to the new addresses.

## Backups

`BACKUP_DIR` gets `myself-<day>.sql.gz` once a day, after 04:00. It holds both databases. To restore into an empty database:

```bash
gunzip -c myself-<day>.sql.gz | docker exec -i <db container> psql -U postgres -d postgres
```

The files are in `MEDIA_DIR`, and the daily copy is in `EXPORT_DIR`.

## Tests

```bash
./gradlew :server:test
```

The tests need Docker. They run on a real PostgreSQL through Testcontainers, with tokens signed by the test. `KeycloakRealmTest` also starts Keycloak with `keycloak/myself-realm.json`, signs in the way the app does, and checks that the api takes the token.

## The code

| File | What |
| --- | --- |
| `Main.kt`, `Config.kt` | Start-up and the settings, from the environment |
| `Server.kt` | The routes |
| `Store.kt` | Everything kept, and the rules: roles, invites, the feed |
| `Auth.kt` | The tokens (Ktor JWT, the issuer's keys) |
| `Mcp.kt` | The MCP: its tools, and where an assistant signs in |
| `Events.kt` | What the apps listening hear |
| `Media.kt` | The files (`MediaStore`; a folder for now) |
| `Export.kt` | The daily JSON copy |
| `JoinPage.kt` | The invite's page |
| `resources/db/migration/` | The database's schema (Flyway) |

What the app and the server send each other is in `:sharelink`, which both use.
