# The Myself Manager platform

Everything Myself Manager runs on a server, in one Docker Compose stack: the website, the Myself Manager Server (the api the app syncs with and shares through), its sign-in and its storage. It is built from this repository with nothing but Docker, and it isn't tied to any host or cloud. Anyone can run their own, and the app works with any of them.

| Service | Container | What |
| --- | --- | --- |
| `website` | `myself-manager-website` | The landing page ([apps/site](../apps/site)) |
| `api` | `myself-manager-api` | The Myself Manager Server ([apps/server](../apps/server)): spaces, people and roles, invites, the modules' data, files, the MCP |
| `keycloak` | `myself-manager-keycloak` | Sign-in (OpenID Connect): accounts, passwords, 2-step verification, in Myself Manager's look |
| `db` | `myself-manager-db` | PostgreSQL 18: the api's database and Keycloak's, each with its own user |
| `minio` | `myself-manager-minio` | The files (photos, PDFs), over S3. Only the api reaches it |
| `backup` | `myself-manager-backup` | A dump of both databases every day |
| `folders` | `myself-manager-folders` | Gives the backups' folder to `APP_UID`, then stops |
| `caddy` | `myself-manager-caddy` | Optional: HTTPS in front, with certificates from Let's Encrypt |

It lives at three addresses, each a name in your domain:

| Setting | Example | What is there |
| --- | --- | --- |
| `SITE_URL` | `https://example.com` | The website |
| `API_URL` | `https://api.example.com` | The api. This is the address people type in the app, and the one in invite links |
| `AUTH_URL` | `https://auth.example.com` | Sign-in, the account page (`/realms/myself-manager/account`) and Keycloak's console (`/admin`) |

The app signs in only on HTTPS. Plain HTTP is allowed only for `localhost` (see [On your computer](#on-your-computer)).

## What you need

- **A Linux machine with Docker**, including the Compose plugin (v2.24 or later), with a public IP address.
  - It needs about 2 GB of memory free; the stack's limits add up to 3.2 GB.
  - The first build needs about 4 GB of disk free.
- **A domain**, with three DNS records pointing at that machine: the domain itself (or a subdomain of it, such as `myself.example.com`), `api.` and `auth.`. Use `A` records, plus `AAAA` records if the machine has IPv6.
- **HTTPS in front.** Use one of these:
  1. **Caddy, in this stack.** It gets the certificates by itself. Ports 80 and 443 must be open to the internet and not used by anything else.
  2. **A proxy already on the machine**, such as nginx or Apache. It forwards to `http://127.0.0.1` on `SITE_PORT`, `API_PORT` and `AUTH_PORT`. If that proxy runs in Docker on the default `bridge` network, set `BIND_ADDRESS` to that network's address (usually `172.17.0.1`) and forward there: the machine's own network doesn't reach it.
  3. **A proxy already running in Docker**, such as Nginx Proxy Manager or Traefik. It forwards to the containers by name, on its own Docker network.

## Setting it up

```bash
git clone <this repository> myself-manager && cd myself-manager/platform
cp .env.example .env
```

In `.env`:

1. **The addresses:** set `SITE_URL`, `API_URL` and `AUTH_URL` to yours. Tokens are issued in `AUTH_URL`'s name, so changing it later signs everyone out.
2. **The front:** choose how HTTPS reaches the stack.
   - For Caddy, keep `COMPOSE_PROFILES=caddy`.
   - For your own proxy (option 2 or 3), empty `COMPOSE_PROFILES`.
   - For option 3, also uncomment `COMPOSE_FILE` and set `PROXY_NETWORK` to the proxy's network (`docker network ls`).
3. **The data:** set `DATA_DIR`, where everything kept goes: the databases, the files, the backups and Caddy's certificates. Keep it outside the repository, for example `/srv/myself-manager`.
4. **The secrets:** fill them in, each a long random string. This fills the empty ones:

   ```bash
   for name in POSTGRES_PASSWORD MYSELF_MANAGER_DB_PASSWORD KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN_PASSWORD MINIO_ROOT_PASSWORD KEYCLOAK_API_SECRET; do
     sed -i "s/^$name=\$/$name=$(openssl rand -hex 24)/" .env
   done
   chmod 600 .env
   ```

Then build and start it all. The first time takes a few minutes, most of them building the api.

```bash
docker compose up -d --build --wait
```

### Your own proxy

**Option 2, a proxy on the machine.** Forward each address to `http://127.0.0.1:<port>`. The proxy must:

- send `Host`, `X-Forwarded-For` and `X-Forwarded-Proto`. Keycloak refuses sign-ins it thinks came over plain HTTP;
- let requests to `API_URL` carry 25 MB, the most a file can be (`client_max_body_size 26m;` in nginx);
- not hold back `API_URL/events`, the live updates. The api asks nginx not to with `X-Accel-Buffering: no`; turn response buffering off there in any other proxy;
- for nginx, give Keycloak's large headers room, in `AUTH_URL`'s server block:

```nginx
proxy_buffer_size 128k;
proxy_buffers 4 256k;
proxy_busy_buffers_size 256k;
```

**Option 3, Nginx Proxy Manager.** Add three proxy hosts:

| Domain | Forward to | Port |
| --- | --- | --- |
| `SITE_URL`'s name | `myself-manager-website` | 80 |
| `API_URL`'s name | `myself-manager-api` | 8080 |
| `AUTH_URL`'s name | `myself-manager-keycloak` | 8080 |

For each host:

- Use scheme `http`, with **Block Common Exploits** on.
- In the **SSL** tab, request a Let's Encrypt certificate, with **Force SSL** and **HTTP/2 Support**. Then open the host again and check those two: version 2.16 turns them off when it makes the certificate.
- For Keycloak's host, put the three `proxy_buffer…` lines above in **Advanced**.

### Checking it

```bash
curl https://api.example.com/health
# {"status":"ok"}
curl -s https://auth.example.com/realms/myself-manager/.well-known/openid-configuration | grep -o '"issuer":"[^"]*"'
# "issuer":"https://auth.example.com/realms/myself-manager"
```

If the issuer starts with `http://`, the proxy isn't sending `X-Forwarded-Proto: https`.

## After the first start

**Keycloak's admin.** `KEYCLOAK_ADMIN` is a temporary admin: Keycloak makes it only while it has no admin, and its console warns about it. Replace it:

1. Sign in at `AUTH_URL/admin` as `KEYCLOAK_ADMIN`.
2. In the realm **master**, go to **Users → Add user**. Give the user a password in **Credentials**, then the realm role `admin` in **Role mapping**.
3. Sign out, sign in as the new user, and delete the temporary one.

**Email.** Set `SMTP_HOST` and the rest of `SMTP_*` before the first start: with them, a new account confirms its email and a forgotten password can be changed. Keycloak reads them once, with the realm. Later they change in its console: **Realm settings → Email**, then **Forgot password** and **Verify email** in **Login**.

**The privacy policy.** Whoever runs a server for other people answers for their data. Fill in `apps/site/public/privacy.html` with who you are, where the server is and who else handles the data; the deploy scripts refuse to run while it has blanks (`[[…]]`).

**Who can sign up.** Anyone who reaches `AUTH_URL` can create an account. An account sees nothing until someone invites it. To close sign-ups, turn off **User registration** in the realm `myself-manager` (**Realm settings → Login**). People can still be added in **Users** and accept invites as before.

## The app

In a module's settings, under **Server**, the address is `API_URL`. Then use **Sign in**: Keycloak opens in the phone's browser, where you can also create an account. One sign-in serves every module on the same server.

An invite is a link, `API_URL/join/<code>`. Its page opens the app, and the app asks the person to sign in or sign up on that server. [apps/server/README.md](../apps/server/README.md) says how spaces, roles and invites work. It also covers the MCP, which lets an assistant such as Claude Code reach Myself Manager.

## Backups

`DATA_DIR/backups` has what you need to start again:

- `myself-manager-<day>.sql.gz`: both databases, every day after 04:00, kept for `KEEP_DAYS`.
- `media/`: every file, copied every night.

These backups sit beside the data, on the same disk. Set `OFFSITE_REPOSITORY`, `OFFSITE_ACCESS_KEY`, `OFFSITE_SECRET_KEY` and `OFFSITE_PASSWORD` in `.env`, and after each dump [restic](https://restic.net) copies `DATA_DIR/backups` there, encrypted, for 30 days. It takes any S3 storage; make the bucket first. `docker logs myself-manager-backup` says how it went, and it tries again every hour until it works. Keep `OFFSITE_PASSWORD` somewhere else too: without it the copy can't be read.

To get it back, on any machine with restic and the same four settings (as `RESTIC_REPOSITORY`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` and `RESTIC_PASSWORD`):

```bash
restic restore latest --target /restored
```

To restore, start from an empty `DATA_DIR/postgres`:

```bash
docker compose up -d --wait db
gunzip -c myself-manager-<day>.sql.gz | docker exec -i myself-manager-db psql -U postgres -d postgres
docker compose up -d --wait
```

At start, the api puts back into MinIO every file the database knows of but MinIO lacks, from `DATA_DIR/backups/media`.

## Updating

```bash
git pull
docker compose up -d --build --wait
```

The data, accounts and sessions stay. Keycloak reads `apps/server/keycloak/myself-manager-realm.json` only the first time, when the realm doesn't exist yet. A change to that file later has to be made by hand in the console too. The themes come with the image, so they update.

The last such change, in December 2026, lets any assistant sign in to the MCP. A realm from before needs what the file has under `components` (the registration policies), the client `myself-manager-server` with its role `use`, that role in `default-roles-myself-manager`, and in the scope mappings of the client scope `roles`.

## Deploying from your computer

`deploy.sh` does the same on a server over SSH. It sends only what the images are built from, builds them there and starts the stack. It keeps the server's `platform/.env` up to date and leaves its data alone. It reads two files in this folder, neither of them in git:

- **`deploy.env`:** `DEPLOY_HOST`, `DEPLOY_USER` (default `ubuntu`), `DEPLOY_SSH_KEY`, and `REMOTE_DIR` (default `myself-manager`, which is `~/myself-manager` on the server).
- **`.env.production`:** the server's `.env`. Set an absolute `DATA_DIR`, outside `REMOTE_DIR`.

```bash
CHECK_ONLY=1 platform/deploy.sh   # checks the settings, SSH, Docker and the disk; changes nothing
platform/deploy.sh                # everything
platform/deploy.sh api            # only the services named
```

## Deploying through Portainer

`deploy-portainer.sh` does it on a machine you reach only through Portainer, such as a Synology NAS. It builds the images there with Portainer's API and makes or updates the stack `myself-manager` from the same `docker-compose.yml`. The first time takes about 10 minutes on a NAS.

It needs `jq` on your computer, and reads:

- **`deploy.env`:** `PORTAINER_URL`, such as `https://nas.lan:9443`. Its certificate isn't checked, so use it only on a network you trust or over a VPN.
- **`.env.production`:** the platform's settings, which become the stack's variables. Set `DATA_DIR` to a full path in a folder the machine already has (`/volume1/docker/<name>` on a Synology), and the three ports.
- **`~/.portainer-token`:** an access token (Portainer → **My account → Access tokens**), readable only by you (`chmod 600`).

```bash
CHECK_ONLY=1 platform/deploy-portainer.sh   # checks the settings, the ports and Portainer; changes nothing
platform/deploy-portainer.sh                # everything
platform/deploy-portainer.sh api            # builds only the images of the services named
```

Whoever is an administrator in Portainer can read the stack's variables, secrets included.

## On your computer

The same stack runs locally for development, without HTTPS. In `.env`, use these settings:

```bash
SITE_URL=http://localhost:4012
API_URL=http://localhost:4010
AUTH_URL=http://localhost:4011
COMPOSE_PROFILES=
```

The app takes plain HTTP only from `localhost`, `127.0.0.1` and an emulator's `10.0.2.2`. For an Android emulator, or a phone on USB, pass both ports through and use `http://localhost:4010` as the server:

```bash
adb reverse tcp:4010 tcp:4010
adb reverse tcp:4011 tcp:4011
```

`docker compose down` stops it. The data stays in `DATA_DIR` (`./data`, which is not in git).
