#!/bin/sh
# Certificates of nginx (D53), run by the nginx image before it starts, then every 12 hours (50-tls-renew.sh).
#   TLS_MODE=local        a certificate authority of the installation, made once and kept in the tls volume;
#                         it signs the certificate of SERVER_NAME. Each computer installs the authority once,
#                         downloaded from http://SERVER_NAME/ca.crt.
#   TLS_MODE=letsencrypt  the certificate of the certbot service for the domain SERVER_NAME; a temporary one
#                         is used until certbot got it.
# SERVER_NAME: the names or IP addresses the computers type, separated by commas (the first one for Let's Encrypt).
set -eu

MODE="${TLS_MODE:-local}"
NAMES="${SERVER_NAME:-localhost}"
HTTPS_PORT="${HTTPS_PORT:-443}"
DIR=/etc/nginx/tls
FIRST="$(echo "$NAMES" | cut -d, -f1 | tr -d ' ')"
mkdir -p "$DIR/local" "$DIR/temp" "$DIR/public" /var/www/certbot

log() { echo "40-tls: $*"; }

# The port of the address bar only when it is not the usual one.
if [ "$HTTPS_PORT" = "443" ]; then
  echo 'return 301 https://$host$request_uri;' > "$DIR/redirect.conf"
else
  echo "return 301 https://\$host:$HTTPS_PORT\$request_uri;" > "$DIR/redirect.conf"
fi

# "DNS:localhost,IP:127.0.0.1,..." from SERVER_NAME.
alt_names() {
  list="DNS:localhost,IP:127.0.0.1"
  for name in $(echo "$NAMES" | tr ',' ' '); do
    if echo "$name" | grep -Eq '^[0-9]+(\.[0-9]+){3}$'; then
      list="$list,IP:$name"
    else
      list="$list,DNS:$name"
    fi
  done
  echo "$list"
}

use() {
  printf 'ssl_certificate %s;\nssl_certificate_key %s;\n' "$1" "$2" > "$DIR/tls.conf"
}

# A certificate signed by nobody, so that nginx starts before Let's Encrypt answered.
temporary() {
  if [ ! -s "$DIR/temp/cert.pem" ]; then
    openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=$FIRST" \
      -addext "subjectAltName=$(alt_names)" \
      -keyout "$DIR/temp/key.pem" -out "$DIR/temp/cert.pem" 2>/dev/null
    log "temporary certificate for $FIRST"
  fi
  use "$DIR/temp/cert.pem" "$DIR/temp/key.pem"
}

if [ "$MODE" = "letsencrypt" ]; then
  live="/etc/letsencrypt/live/$FIRST"
  if [ -s "$live/fullchain.pem" ] && [ -s "$live/privkey.pem" ]; then
    use "$live/fullchain.pem" "$live/privkey.pem"
  else
    log "waiting for the Let's Encrypt certificate of $FIRST"
    temporary
  fi
  exit 0
fi

if [ "$MODE" != "local" ]; then
  log "unknown TLS_MODE '$MODE' (local or letsencrypt)"
  exit 1
fi

cd "$DIR/local"
# The authority is made once: replacing it would mean installing it again on every computer.
if [ ! -s ca.key ] || [ ! -s ca.crt ]; then
  openssl req -x509 -newkey rsa:3072 -nodes -days 3650 -sha256 \
    -subj "/CN=Business Management - autorite locale ($FIRST)" \
    -addext "basicConstraints=critical,CA:TRUE" -addext "keyUsage=critical,keyCertSign,cRLSign" \
    -keyout ca.key -out ca.crt 2>/dev/null
  chmod 600 ca.key
  rm -f server.crt
  log "new local certificate authority: install http://$FIRST/ca.crt on each computer"
fi
cp ca.crt "$DIR/public/ca.crt"

# The certificate of the server: made again when the names change or 30 days before it ends (825 days).
wanted="$(alt_names)"
if [ ! -s server.crt ] || [ "$(cat server.names 2>/dev/null)" != "$wanted" ] \
   || ! openssl x509 -checkend 2592000 -noout -in server.crt >/dev/null 2>&1; then
  openssl req -newkey rsa:2048 -nodes -subj "/CN=$FIRST" -keyout server.key -out server.csr 2>/dev/null
  printf 'subjectAltName=%s\nbasicConstraints=CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\n' \
    "$wanted" > server.ext
  openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial -days 825 -sha256 \
    -extfile server.ext -out server.crt 2>/dev/null
  chmod 600 server.key
  echo "$wanted" > server.names
  rm -f server.csr server.ext
  log "certificate of the server for $wanted"
fi
use "$DIR/local/server.crt" "$DIR/local/server.key"
