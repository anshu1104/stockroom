#!/bin/bash
# Double-click in Finder to verify the project and start the local stack.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
export PATH="$HOME/.docker/bin:/Applications/Docker.app/Contents/Resources/bin:/opt/homebrew/bin:$PATH"
JAVA_HOME=$(/usr/libexec/java_home -v 21)
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p target
(
trap 'echo "Stopped at line $LINENO. See target/mac-run.log for details."' ERR

if ! command -v docker >/dev/null; then
    echo 'Install Docker Desktop for Apple silicon in Applications first.'
    exit 1
fi
if ! docker info >/dev/null 2>&1; then
    echo 'Starting Docker Desktop. Finish any first-run prompts in Docker.'
    open -a Docker
    for ((i=0; i<120; i++)); do
        if docker info >/dev/null 2>&1; then break; fi
        sleep 2
    done
fi
docker version --format 'Docker Engine {{.Server.Version}}'
docker compose version
./scripts/init-env.sh
docker compose config --quiet

# Use the active local Desktop socket for both the CLI and Java tests.
socket=$(docker context inspect --format '{{.Endpoints.docker.Host}}')
case "${DOCKER_HOST:-$socket}" in
    unix://*) export DOCKER_HOST="${DOCKER_HOST:-$socket}" ;;
    *) echo 'Select the local Docker Desktop context first.'; exit 1 ;;
esac
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
echo 'Running unit and PostgreSQL tests with Java 21...'
./mvnw -B -ntp verify
echo 'Building and starting PostgreSQL and the inventory API...'
docker compose up -d --build
docker compose ps
port=$(docker compose port app 8080)
url="http://$port"
if ! curl -fsS --retry 24 --retry-delay 2 --retry-all-errors --connect-timeout 3 \
        --max-time 10 "$url/v3/api-docs" -o /dev/null; then
    docker compose logs --tail 70 app
    exit 1
fi
curl -fsS "$url/api/products?size=1" -o /dev/null
curl -fsS "$url/api/dashboard?days=14" -o /dev/null
curl -fsS "$url/" -o /dev/null
echo "Application ready at $url/"
open "$url/"
) 2>&1 | tee target/mac-run.log
