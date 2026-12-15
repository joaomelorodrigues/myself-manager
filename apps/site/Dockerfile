# The Myself landing page: static files served by nginx.
# The build context is this folder:  docker build -t myself-website:latest apps/site
# Works with the classic builder of the NAS's Docker 24 (no COPY --link, no heredocs).

FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/nginx.conf
COPY public/ /usr/share/nginx/html/
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -q --spider http://127.0.0.1/ || exit 1
