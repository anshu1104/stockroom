#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
if [ -e .env ]; then
    echo 'Keeping the existing .env file.'
    exit 0
fi
umask 077
user="u$(openssl rand -hex 8)"
password=$(openssl rand -hex 24)
set -C
cat > .env <<ENV
POSTGRES_DB=inventory
POSTGRES_USER=$user
POSTGRES_PASSWORD=$password
DB_PORT=5432
APP_PORT=8080
ENV
echo 'Generated local database settings in .env.'
