# Site

The Myself Manager landing page: one static page in `public/`, served by nginx in a Docker container. It runs as the `website` of the [Myself Manager platform](../../platform/README.md), at `SITE_URL`.

| File | What |
| --- | --- |
| `public/` | The page: `index.html`, the hero's landscape (`hero.js`), the privacy policy, the icon, the font and the screens |
| `Dockerfile` | nginx with `public/` |
| `nginx.conf` | Caching, gzip, security headers, HTTP → HTTPS behind the proxy |

## The screens

They are the Roborazzi screenshots from the tests, with sample data. After `./gradlew testAndroidHostTest` they are in each module's `build/outputs/roborazzi`. Convert one with:

```bash
cwebp -q 80 -crop 0 0 780 1688 modules/<module>/build/outputs/roborazzi/<name>.png -o apps/site/public/screens/<name>.webp
```

The crop keeps the top of a screenshot taller than a phone screen.

## Motion

Each section moves like what it shows, in plain CSS with a short script and no library. It is all in the "Motion" block of `public/index.html`:

- **On sight:** an `.io` element waits on its animations' first frame until the script adds `.in`. A new section needs the class and its animations in that block.
- **With the scroll:** scroll timelines open the bands and pile up the modules. The pile needs a window of 1100 × 720 or more; the cards must stay under 600 px tall there.
- **A new module:** give it an `.at` anchor with the next `--n`, and add its `--m` timeline.

- **The hero:** `hero.js` draws one day in a pixel-art valley, with a place for each module and no images. The `.day` buttons in the page are the stops, in order, with their hour; a new one also needs a place in `foreground()`, its spot in `stand` and what the person does there in `person()`. The watch follows the workout: waiting before that stop, a set, its rest and a timed hold during it, finished after it. It stops when paused, off screen or in a hidden tab.

With reduced motion the page is whole and still, and the buttons go straight to each hour.

## On your computer

Open `public/index.html` in a browser, or run the platform ([platform/README.md](../../platform/README.md#on-your-computer)): the site is at `http://localhost:4012`. After a change:

```bash
docker compose -f platform/docker-compose.yml up -d --build --wait website
```

On a server, `platform/deploy.sh website` deploys only the site.
