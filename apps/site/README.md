# Site

The Myself landing page: one static page in `public/`, served by nginx in a Docker container on a NAS.

| File | What |
| --- | --- |
| `public/` | The page: `index.html`, the icon, the font and the screens |
| `Dockerfile` | nginx with `public/` |
| `nginx.conf` | Caching, gzip, security headers, HTTP → HTTPS behind the proxy |
| `docker-compose.yml` | The stack, the same on the Mac and on the NAS |
| `deploy-portainer.sh` | Builds the image on the NAS and creates or updates the stack |

## The screens

They are the Roborazzi screenshots from the tests, with sample data. After `./gradlew testAndroidHostTest` they are in each module's `build/outputs/roborazzi`. Convert one with:

```bash
cwebp -q 80 -crop 0 0 780 1688 modules/<module>/build/outputs/roborazzi/<name>.png -o apps/site/public/screens/<name>.webp
```

The crop keeps the top of a screenshot taller than a phone screen.

## On the Mac

Open `public/index.html` in a browser, or run the container:

```bash
docker build -t myself-website:latest apps/site
docker compose -f apps/site/docker-compose.yml up -d --wait    # http://127.0.0.1:4002
docker compose -f apps/site/docker-compose.yml down
```

## On the NAS

The image is built on the NAS, Portainer runs it as the stack `myself`, and a reverse proxy in front adds the domain and HTTPS. The script reads `apps/site/.env.production`, which stays out of git:

```bash
PORTAINER_URL=https://<portainer host>:<port>
HOST_PORT=<the site's port on the NAS>
```

The Portainer token comes from `$PORTAINER_TOKEN` or `~/.portainer-token` (Portainer → My account → Access tokens). The VPN to the NAS must be on, and `jq` installed.

```bash
CHECK_ONLY=1 apps/site/deploy-portainer.sh   # checks the token, Portainer and the port; changes nothing
apps/site/deploy-portainer.sh                # builds the image on the NAS and creates or updates the stack
```

The script:

- packs `Dockerfile`, `nginx.conf` and `public/`, and builds `myself-website:latest` on the NAS;
- creates the stack the first time, and updates it after that;
- refuses a port that a container of another stack already uses;
- waits until the site's container is `healthy`.

The domain and its certificate live in the reverse proxy (a proxy host to `http://<NAS>:<HOST_PORT>`, with Force SSL). The script doesn't touch them.
