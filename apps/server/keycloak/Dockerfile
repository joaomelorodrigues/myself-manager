# Keycloak for the Myself Manager Server: built for PostgreSQL, with the realm "myself-manager" imported the
# first time it starts (an existing realm is left as it is) and the sign-in pages in Myself Manager's look
# (themes/myself-manager).
#   docker build -t myself-manager-keycloak:latest apps/server/keycloak

FROM quay.io/keycloak/keycloak:26.8.2 AS builder
# One Keycloak, so its caches stay local: no cluster to form or to split.
ENV KC_DB=postgres \
    KC_HEALTH_ENABLED=true \
    KC_CACHE=local
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:26.8.2
# Myself Manager's look wherever a realm names no theme: the realm master too, whose sign-in is the console's.
ENV KC_CACHE=local \
    KC_SPI_THEME__DEFAULT=myself-manager
COPY --from=builder /opt/keycloak/ /opt/keycloak/
COPY myself-manager-realm.json /opt/keycloak/data/import/myself-manager-realm.json
COPY themes/ /opt/keycloak/themes/
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]
