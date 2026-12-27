#!/bin/sh
# Every 12 hours (every minute while Let's Encrypt has not answered yet), prepares the certificates again and
# reloads nginx, which then serves a renewed certificate without a restart (D53).
(
  while :; do
    if grep -q "/temp/" /etc/nginx/tls/tls.conf 2>/dev/null; then sleep 60; else sleep 43200; fi
    /docker-entrypoint.d/40-tls.sh >/dev/null && nginx -s reload 2>/dev/null
  done
) &
