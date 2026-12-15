# Myself Server

The server that keeps every module's data and lets people share it. Phones reach it over the VPN; no public domain is needed. It is one Docker stack, `myself-server`, and nothing in it is tied to a Synology:

| Service | What |
| --- | --- |
| `api` | The Myself Server (Kotlin, Ktor): spaces, people and roles, invites, entries, files |
| `keycloak` | Sign-in (OpenID Connect): accounts, passwords, 2-step verification. The realm `myself` comes from `keycloak/myself-realm.json`, its pages' look from `keycloak/themes/myself` |
| `db` | PostgreSQL 18: the api's database and Keycloak's, each with its own user |
| `minio` | The files (photos, PDFs), over S3: MinIO, from Pigsty's maintained fork (`pgsty/silo`), because MinIO's own images are gone. Only the api reaches it |
| `backup` | Once a day, a dump of both databases to `DATA_DIR/backups`, kept for `KEEP_DAYS` |
| `certs` | Keycloak's certificate, from a CA of the stack's own ([Keycloak on HTTPS](#keycloak-on-https)) |
| `folders` | Gives `DATA_DIR/backups` to `APP_UID`, who the api and `backup` run as, then stops |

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
  - Photos and PDFs (`POST /spaces/<id>/media`, at most 25 MB) are kept in MinIO's bucket `myself-media`, at `<module>/<space>/<sha256>`. The api makes the bucket the first time.
  - The people of the space read them with `GET /media/<id>`.
  - Every night the api copies the new files to `DATA_DIR/backups/media`, beside the dumps ([Backups](#backups)).
  - Any S3 can take MinIO's place: `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, and `S3_REGION` if it needs one.
- **The daily copy** (off in the stack).
  - With `EXPORT_DIR` set, every space is written at 03:30 (`EXPORT_AT`, in `TZ`) to `EXPORT_DIR/<module>/<file>.json`, with its people and its entries. To turn it on, give the api a folder and `EXPORT_DIR` in `docker-compose.yml`.
  - The copy is only for reading. Changes go through the app (or the MCP).
- **Sign-in.**
  - The app signs in through the phone's browser: the `myself-app` client, authorization code with PKCE, back to `myself://auth/callback`.
  - It asks for `offline_access`, so the syncs in the background keep working. An offline session ends after 90 days without use.
  - Anyone who reaches Keycloak may register. Only the VPN reaches it, and an account without an invite sees nothing.
  - Each person can add 2-step verification (an authenticator app) in their account page, `AUTH_URL/realms/myself/account`.
  - The api takes tokens signed by the realm's keys, issued by `AUTH_URL/realms/myself`, for the audience `myself-server`.
  - Keycloak is on HTTPS, with a certificate from the stack's own CA. Each phone and computer installs that CA once ([Keycloak on HTTPS](#keycloak-on-https)).
  - The sign-in pages (sign in, create an account, the authenticator, errors, sign out) are Keycloak's own (`keycloak.v2`) in the app's look: the theme `myself`, in `keycloak/themes/myself/login`. It changes only the CSS and some words, so every page Keycloak has keeps working.
  - The account page (`/realms/myself/account`) and the admin console (`/admin`) take the same look from `keycloak/themes/myself/account` and `admin`: only colours, type and shapes over Keycloak's own pages, in `common/resources/css/console.css`. The font and the icon are in `common` too.
  - The image carries the theme, and the realm `myself` names it (`loginTheme`, `accountTheme`). A realm imported before that takes it in the console: **Realm settings → Themes**. The `master` realm, which is the admin console's own sign-in, is made by Keycloak and not imported: set its **Login**, **Account** and **Admin** themes to `myself` there once, and they stay.
  - `KEYCLOAK_ADMIN` is only Keycloak's first, temporary admin, made when `master` has no one yet; the console warns about it in a yellow bar. Once it is up, make a permanent admin in `master` (**Users → Add user**, a password, and the realm role `admin`), sign in as them, and delete the temporary one. Keycloak doesn't make it again while `master` has a user. On the NAS that admin is `joao`.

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

Claude Code sends sign-in credentials only to a token endpoint on HTTPS, so it must trust the stack's CA. Get the CA and tell Claude Code where it is (Node reads it at start, so put the line in `~/.zshrc`):

```bash
curl -o ~/.myself-ca.crt http://<NAS>:4010/ca.crt
export NODE_EXTRA_CA_CERTS=~/.myself-ca.crt
```

## On the Mac

You need Docker Desktop and JDK 21.

```bash
./gradlew :server:installDist
docker build -t myself-server:latest apps/server
docker build -t myself-db:latest apps/server/db
docker build -t myself-keycloak:latest apps/server/keycloak
cp apps/server/env.example apps/server/.env         # then set the passwords (letters and digits, 16 or more)
docker compose -f apps/server/docker-compose.yml --env-file apps/server/.env up -d --wait
curl http://127.0.0.1:4010/health          # the api
curl --cacert apps/server/data/certs/public/ca.crt https://127.0.0.1:4011/realms/myself   # Keycloak, on HTTPS
docker compose -f apps/server/docker-compose.yml --env-file apps/server/.env down
```

The data stays in `apps/server/data/`, which is not in git. Keycloak's console is at `https://127.0.0.1:4011/admin` (`KEYCLOAK_ADMIN`). The browser warns about the certificate there unless the Mac trusts `apps/server/data/certs/public/ca.crt`.

## On the NAS

Portainer runs the stack `myself-server`, and `apps/server/deploy-portainer.sh` builds the images on the NAS and creates or updates the stack. It reads `apps/server/.env.production` (not in git): `PORTAINER_URL`, plus every variable of `env.example`. Set these as follows:

| Variable | What to set |
| --- | --- |
| `PUBLIC_URL` | The NAS's address as phones on the VPN see it, with `API_PORT`. Example: `http://10.8.0.1:4010`. |
| `AUTH_URL` | Keycloak on HTTPS, at the same address, with `AUTH_PORT`. Example: `https://10.8.0.1:4011`. The tokens' issuer is built from it, so changing it later signs every phone out. |
| `CERT_NAMES` | Optional: more addresses Keycloak's certificate is for, space-separated (for example the NAS on the home LAN). Only private addresses. |
| `DATA_DIR` | Everything the stack keeps, the backups included. Outside the shared folders, never `/homes`. Example: `/volume1/docker/myself-server`. |
| `APP_UID`, `APP_GID` | The user the api and the backups run as. Any user will do: the stack makes `DATA_DIR/backups` theirs. |
| `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` | MinIO's user, which the api uses too. The password is letters and digits, 16 or more. |

The script makes `DATA_DIR` and its folders (Synology's Docker, unlike plain Docker, doesn't make a missing bind mount's folder), so there is no folder to make first. Then:

```bash
CHECK_ONLY=1 apps/server/deploy-portainer.sh   # checks the token, Portainer, the ports and the settings; changes nothing
apps/server/deploy-portainer.sh                # builds the three images on the NAS and creates or updates the stack
```

The Portainer token comes from `$PORTAINER_TOKEN` or `~/.portainer-token`. The VPN must be on, and `jq` installed.

### Keycloak on HTTPS

Phones and Claude Code sign in at Keycloak, so it is on HTTPS, straight over the VPN: no domain, no DNS, no proxy. A public certificate authority can't vouch for a private address such as `10.8.0.1`, so the stack has a CA of its own:

- **The certificates.**
  - The first time the stack starts, the `certs` service makes the CA and a certificate for `AUTH_URL`'s host (plus `CERT_NAMES`, `127.0.0.1` and `localhost`). They are in `DATA_DIR/certs`.
  - It makes Keycloak's certificate again when it has less than 60 days left (it lasts 825), or when the addresses change. Keycloak reads it again every hour.
  - The CA lasts 20 years. Its key never leaves `DATA_DIR/certs`, and only root reads it.
- **The CA's limits.** The CA can only sign for private addresses (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `127.0.0.0/8`) and `localhost`. A phone that trusts it trusts nothing else because of it.
- **Getting it.** The api serves the CA's certificate at `PUBLIC_URL/ca.crt`. The invite's page links to it.

Each phone and computer installs the CA once, with the VPN on:

| Where | How |
| --- | --- |
| Android | Open `http://10.8.0.1:4010/ca.crt` in Chrome to download it. Then go to **Settings → Security and privacy → More security settings → Install from device storage → CA certificate** and choose `myself-ca.crt`. Myself trusts the CAs installed this way. |
| iPhone | Open `http://10.8.0.1:4010/ca.crt` in Safari and allow the profile. Install it in **Settings → Profile Downloaded**. Then turn it on in **Settings → General → About → Certificate Trust Settings**. |
| Mac (Claude Code) | `NODE_EXTRA_CA_CERTS`, as in [The MCP](#the-mcp). |

To check it, with the VPN on:

```bash
curl -s --cacert ~/.myself-ca.crt https://10.8.0.1:4011/realms/myself/.well-known/openid-configuration | jq -r .issuer
```

It should print `https://10.8.0.1:4011/realms/myself`.

- **The api.** It stays on plain HTTP over the VPN, which encrypts it already. It reads Keycloak's keys inside the stack, also over HTTP.
- **A new CA.** Deleting `DATA_DIR/certs` makes a new CA on the next start. Every phone and computer must then install it again.

## Backups

`DATA_DIR/backups` has everything needed to start again:

- **`myself-<day>.sql.gz`**, once a day after 04:00: both databases, kept for `KEEP_DAYS`.
- **`media/<module>/<space>/<sha256>`**: every file in MinIO, copied at 03:30 (`EXPORT_AT`) when it is new. A file MinIO no longer has stays here for `KEEP_DAYS` more, as long as the dumps that know it.

To restore into an empty database:

```bash
gunzip -c myself-<day>.sql.gz | docker exec -i <db container> psql -U postgres -d postgres
```

Then restart the api. At start, it puts back into MinIO every file the database knows that MinIO lacks, from `DATA_DIR/backups/media`. That covers a MinIO that lost its data.

The backups sit beside the data. They cover a broken database, an update gone wrong or something deleted by mistake, but not losing `DATA_DIR` or the disk: for that, back up `DATA_DIR` somewhere else (on a Synology, Hyper Backup).

## Tests

```bash
./gradlew :server:test
```

The tests need Docker. They run on a real PostgreSQL through Testcontainers, with tokens signed by the test. `S3MediaStoreTest` runs against the stack's MinIO image. `KeycloakRealmTest` also starts Keycloak with `keycloak/myself-realm.json`, signs in the way the app does, and checks that the api takes the token.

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
| `db/certs.sh` | The stack's CA and Keycloak's certificate (the `certs` service) |
| `resources/db/migration/` | The database's schema (Flyway) |

What the app and the server send each other is in `:sharelink`, which both use.
