# Preserve the official PostgreSQL 16 Alpine entrypoint and data layout.
# Rebuild its upstream privilege-drop helper using a patched Go toolchain.
FROM golang:1.27.3-alpine AS gosu-build
ENV CGO_ENABLED=0 GOTOOLCHAIN=local GOBIN=/out
RUN go install github.com/tianon/gosu@29b939aa5bd4dc588af765b8248f6e39150d2565
FROM postgres:16-alpine
RUN apk upgrade --no-cache
COPY --from=gosu-build /out/gosu /usr/local/bin/gosu
RUN gosu --version && gosu postgres true
