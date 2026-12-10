#!/bin/sh
set -eu

certificate_directory=/etc/letsencrypt/live/mylife
https_configuration=/etc/nginx/conf.d/https.conf

if [ -s "$certificate_directory/fullchain.pem" ] && [ -s "$certificate_directory/privkey.pem" ]; then
    envsubst '${MYLIFE_SITE_ADDRESS}' < /etc/nginx/https.conf.template > "$https_configuration"
else
    rm -f "$https_configuration"
fi
