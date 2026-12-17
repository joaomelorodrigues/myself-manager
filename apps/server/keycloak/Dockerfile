# Keycloak for the Myself Server: built for PostgreSQL, with the realm "myself" imported the
# first time it starts (an existing realm is left as it is) and the sign-in pages in Myself's look
# (themes/myself).
#   docker build -t myself-keycloak:latest apps/server/keycloak

FROM quay.io/keycloak/keycloak:26.8.2 AS builder
# One Keycloak, so its caches stay local: no cluster to form or to split.
ENV KC_DB=postgres \
    KC_HEALTH_ENABLED=true \
    KC_CACHE=local
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:26.8.2
# Myself's look wherever a realm names no theme: the realm master too, whose sign-in is the console's.
ENV KC_CACHE=local \
    KC_SPI_THEME__DEFAULT=myself
COPY --from=builder /opt/keycloak/ /opt/keycloak/
COPY myself-realm.json /opt/keycloak/data/import/myself-realm.json
COPY themes/ /opt/keycloak/themes/
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]
