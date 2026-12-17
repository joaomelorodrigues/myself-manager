# Site

The Myself landing page: one static page in `public/`, served by nginx in a Docker container. It runs as the `website` of the [Myself platform](../../platform/README.md), at `SITE_URL`.

| File | What |
| --- | --- |
| `public/` | The page: `index.html`, the icon, the font and the screens |
| `Dockerfile` | nginx with `public/` |
| `nginx.conf` | Caching, gzip, security headers, HTTP → HTTPS behind the proxy |

## The screens

They are the Roborazzi screenshots from the tests, with sample data. After `./gradlew testAndroidHostTest` they are in each module's `build/outputs/roborazzi`. Convert one with:

```bash
cwebp -q 80 -crop 0 0 780 1688 modules/<module>/build/outputs/roborazzi/<name>.png -o apps/site/public/screens/<name>.webp
```

The crop keeps the top of a screenshot taller than a phone screen.

## On your computer

Open `public/index.html` in a browser, or run the platform ([platform/README.md](../../platform/README.md#on-your-computer)): the site is at `http://localhost:4012`. After a change:

```bash
docker compose -f platform/docker-compose.yml up -d --build --wait website
```

On a server, `platform/deploy.sh website` deploys only the site.
