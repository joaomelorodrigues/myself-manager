# Site

The Myself landing page: one static page in `public/`. GitHub Pages publishes it at https://joaomelorodrigues.github.io/Myself/. It can also run on a NAS, served by nginx in a Docker container.

## GitHub Pages

[.github/workflows/site.yml](../.github/workflows/site.yml) publishes `public/` whenever it changes on `main`, or by hand under Actions → Site → Run workflow. It does nothing while the repository is private.

Pages is turned on once, with the workflow as its source (Settings → Pages → Source: GitHub Actions), or:

```bash
gh api -X POST repos/joaomelorodrigues/Myself/pages -f build_type=workflow
gh workflow run site.yml
```

A domain of your own goes in Settings → Pages → Custom domain, with a CNAME record pointing to `joaomelorodrigues.github.io`.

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
cwebp -q 80 -crop 0 0 780 1688 modules/<module>/build/outputs/roborazzi/<name>.png -o site/public/screens/<name>.webp
```

The crop keeps the top of a screenshot taller than a phone screen.

## On the Mac

Open `public/index.html` in a browser, or run the container:

```bash
docker build -t myself-website:latest site
docker compose -f site/docker-compose.yml up -d --wait    # http://127.0.0.1:4002
docker compose -f site/docker-compose.yml down
```

## On a NAS

The image is built on the NAS, Portainer runs it as the stack `myself`, and a reverse proxy in front adds the domain and HTTPS. The script reads `site/.env.production`, which stays out of git:

```bash
PORTAINER_URL=https://<portainer host>:<port>
HOST_PORT=<the site's port on the NAS>
```

The Portainer token comes from `$PORTAINER_TOKEN` or `~/.portainer-token` (Portainer → My account → Access tokens). The VPN to the NAS must be on, and `jq` installed.

```bash
CHECK_ONLY=1 site/deploy-portainer.sh   # checks the token, Portainer and the port; changes nothing
site/deploy-portainer.sh                # builds the image on the NAS and creates or updates the stack
```

The script:

- packs `Dockerfile`, `nginx.conf` and `public/`, and builds `myself-website:latest` on the NAS;
- creates the stack the first time, and updates it after that;
- refuses a port that a container of another stack already uses;
- waits until the site's container is `healthy`.

The domain and its certificate live in the reverse proxy (a proxy host to `http://<NAS>:<HOST_PORT>`, with Force SSL). The script doesn't touch them.
