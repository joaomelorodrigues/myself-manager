#!/bin/sh
# Keycloak's certificate, for HTTPS straight over the VPN, with no domain and no proxy:
#
# - A CA of the stack's own, made once. It may only sign for private addresses (10/8,
#   172.16/12, 192.168/16, 127/8) and localhost, so a phone that trusts it trusts nothing else.
#   Its certificate is public: the api serves it at /ca.crt for phones and computers to install.
# - Keycloak's certificate, signed by it, for AUTH_URL's host (and CERT_NAMES, and this machine).
#   Made again when it has less than 60 days left, or when the names change.
#
# It then looks again once a day. Keycloak reads its files again every hour.
#
# In /certs (DATA_DIR/certs): ca.key (only root), public/ca.crt, keycloak.key (Keycloak's user),
# keycloak.crt (with the CA after it) and names.
set -eu

DIR=/certs
PUBLIC="$DIR/public"
KEYCLOAK_UID=1000
DAYS=825
RENEW_DAYS=60

mkdir -p "$PUBLIC"
chmod 755 "$DIR" "$PUBLIC"

# AUTH_URL's host: "https://10.8.0.1:4011/x" → "10.8.0.1".
host="$(printf '%s' "${AUTH_URL:?}" | sed -E 's#^[a-zA-Z]+://##; s#[/?\#].*$##; s#:[0-9]+$##')"
[ -n "$host" ] || { echo "AUTH_URL has no host: $AUTH_URL" >&2; exit 1; }

# The leaf's names: IP:… for an address, DNS:… for a name; each once, in order.
names() {
  for name in "$host" ${CERT_NAMES:-} 127.0.0.1 localhost; do
    if printf '%s' "$name" | grep -Eq '^[0-9]+(\.[0-9]+){3}$'; then
      echo "IP:$name"
    else
      echo "DNS:$name"
    fi
  done | awk '!seen[$0]++' | paste -sd, -
}

make_ca() {
  echo "Making the CA"
  openssl ecparam -name prime256v1 -genkey -noout -out "$DIR/ca.key"
  chmod 600 "$DIR/ca.key"
  openssl req -x509 -new -key "$DIR/ca.key" -sha256 -days 7300 \
    -subj "/CN=Myself Server CA" \
    -addext "basicConstraints=critical,CA:TRUE,pathlen:0" \
    -addext "keyUsage=critical,keyCertSign,cRLSign" \
    -addext "subjectKeyIdentifier=hash" \
    -addext "nameConstraints=critical,permitted;IP:10.0.0.0/255.0.0.0,permitted;IP:172.16.0.0/255.240.0.0,permitted;IP:192.168.0.0/255.255.0.0,permitted;IP:127.0.0.0/255.0.0.0,permitted;DNS:localhost" \
    -out "$PUBLIC/ca.crt"
  chmod 644 "$PUBLIC/ca.crt"
  rm -f "$DIR/keycloak.crt"
}

make_leaf() {
  wanted="$1"
  echo "Making Keycloak's certificate for $wanted"
  work="$(mktemp -d)"
  openssl ecparam -name prime256v1 -genkey -noout -out "$work/key.pem"
  openssl req -new -key "$work/key.pem" -subj "/CN=Myself Server" -out "$work/req.pem"
  cat > "$work/ext.cnf" <<EOF
basicConstraints=critical,CA:FALSE
keyUsage=critical,digitalSignature
extendedKeyUsage=serverAuth
subjectAltName=$wanted
authorityKeyIdentifier=keyid
subjectKeyIdentifier=hash
EOF
  openssl x509 -req -in "$work/req.pem" -CA "$PUBLIC/ca.crt" -CAkey "$DIR/ca.key" -CAcreateserial \
    -CAserial "$work/ca.srl" -days "$DAYS" -sha256 -extfile "$work/ext.cnf" -out "$work/leaf.pem"
  openssl verify -CAfile "$PUBLIC/ca.crt" "$work/leaf.pem" > /dev/null
  # Written whole, then moved in: Keycloak never reads half a file.
  cat "$work/leaf.pem" "$PUBLIC/ca.crt" > "$DIR/keycloak.crt.new"
  cp "$work/key.pem" "$DIR/keycloak.key.new"
  chown "$KEYCLOAK_UID" "$DIR/keycloak.key.new"
  chmod 600 "$DIR/keycloak.key.new"
  chmod 644 "$DIR/keycloak.crt.new"
  mv "$DIR/keycloak.key.new" "$DIR/keycloak.key"
  mv "$DIR/keycloak.crt.new" "$DIR/keycloak.crt"
  printf '%s\n' "$wanted" > "$DIR/names"
  rm -rf "$work"
}

check() {
  [ -s "$DIR/ca.key" ] && [ -s "$PUBLIC/ca.crt" ] || make_ca
  wanted="$(names)"
  if [ ! -s "$DIR/keycloak.crt" ] || [ ! -s "$DIR/keycloak.key" ] \
    || [ "$(cat "$DIR/names" 2>/dev/null)" != "$wanted" ] \
    || ! openssl x509 -in "$DIR/keycloak.crt" -noout -checkend $((RENEW_DAYS * 86400)) > /dev/null; then
    make_leaf "$wanted"
  fi
}

check
echo "Keycloak's certificate is good until $(openssl x509 -in "$DIR/keycloak.crt" -noout -enddate | cut -d= -f2)"
[ "${1:-}" = "--once" ] && exit 0
while true; do
  sleep 86400
  check
done
