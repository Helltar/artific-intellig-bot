#!/bin/sh
# starts the image against an empty postgres and looks for the tables: the jar with everything in it is only ever
# put together there. the token is made up, so the bot then exits.
set -eu

image=$1
postgres=$(sed -n 's/^ *image: \(postgres:.*\)$/\1/p' compose.yaml)
name=aibot-smoke-$$

cleanup() {
    docker rm -f "$name-bot" "$name-db" >/dev/null 2>&1 || true
    docker network rm "$name" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker network create "$name" >/dev/null
docker run -d --name "$name-db" --network "$name" -e POSTGRES_DB=bot -e POSTGRES_USER=bot -e POSTGRES_PASSWORD=bot "$postgres" >/dev/null

# through tcp: during its first start postgres listens on the socket alone, before it restarts
until docker exec "$name-db" pg_isready -q -h 127.0.0.1 -U bot -d bot; do sleep 1; done

docker run --name "$name-bot" --network "$name" \
    -e CREATOR_ID=1 -e BOT_TOKEN=1:made-up -e BOT_USERNAME=bot -e OPENAI_API_KEY=made-up \
    -e POSTGRESQL_HOST="$name-db" -e DATABASE_NAME=bot -e DATABASE_USER=bot -e DATABASE_PASSWORD=bot \
    "$image" && code=0 || code=$?

# a crash of any other kind ends with the same code
docker logs "$name-bot" 2>&1 | grep -q TelegramApiErrorResponseException || { echo "the bot did not get as far as telegram"; exit 1; }

admins=$(docker exec "$name-db" psql -U bot -d bot -tAc 'SELECT count(*) FROM admins')

[ "$admins" = 1 ] || { echo "the bot did not set up its database"; exit 1; }
[ "$code" = 1 ] || { echo "with a made-up token the bot must exit with 1, not $code"; exit 1; }

echo "the image starts and sets up its database"
