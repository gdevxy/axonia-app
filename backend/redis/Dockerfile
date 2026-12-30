# Pinned to the Redis 8 minor for the reason backend/keycloak/Dockerfile records about Keycloak:
# dev and prod on the same minor avoids untested drift. Redis 8 ships stable on even minors, and
# 8.8.1 is current. NOT `latest` - a rebuild months from now would silently change major with
# nothing in the history recording it. Not a full patch pin either, or every security patch
# becomes a manual bump.
FROM redis:8.8-alpine

# Context-relative, so this image must be built with `backend/redis` as the build context and not
# with the repository root. On Railway that means the service's Root Directory is `/backend/redis`;
# pointing RAILWAY_DOCKERFILE_PATH at this file while leaving the root at `/` fails the build here
# with `"/redis.conf": not found`. backend/keycloak/Dockerfile carries the same requirement.
COPY redis.conf /usr/local/etc/redis/redis.conf

# requirepass cannot live in redis.conf, which does not expand environment variables. The `:?`
# fails the container on an unset value rather than starting an unauthenticated Redis on a network
# that, on Railway, every other service in the project can reach.
ENTRYPOINT ["sh", "-c", "exec redis-server /usr/local/etc/redis/redis.conf --requirepass \"${REDIS_PASSWORD:?REDIS_PASSWORD must be set}\""]
