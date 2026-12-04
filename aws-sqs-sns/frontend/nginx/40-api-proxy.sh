#!/bin/sh
# Writes the optional /api/ reverse-proxy block included by default.conf.
# API_UPSTREAM example: http://registration-service:8080
set -eu

mkdir -p /etc/nginx/snippets
target=/etc/nginx/snippets/api-proxy.conf

if [ -n "${API_UPSTREAM:-}" ]; then
    cat > "$target" <<CONF
location /api/ {
    proxy_pass ${API_UPSTREAM};
    proxy_http_version 1.1;
    proxy_set_header Host \$host;
    proxy_set_header X-Real-IP \$remote_addr;
    proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto \$scheme;
    proxy_read_timeout 30s;
}
CONF
    echo "40-api-proxy.sh: proxying /api/ to ${API_UPSTREAM}"
else
    : > "$target"
    echo "40-api-proxy.sh: API_UPSTREAM not set, /api/ is not proxied"
fi
