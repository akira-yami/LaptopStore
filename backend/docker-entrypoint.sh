#!/bin/sh
set -eu

UPLOAD_DIR="${UPLOAD_DIR:-/app/uploads}"
mkdir -p "$UPLOAD_DIR/products"

if [ -d /app/seed-uploads/products ]; then
  find /app/seed-uploads/products -type f \( -name '*.jpg' -o -name '*.jpeg' -o -name '*.png' -o -name '*.webp' \) |
    while IFS= read -r source; do
      relative="${source#/app/seed-uploads/products/}"
      destination="$UPLOAD_DIR/products/$relative"
      mkdir -p "$(dirname "$destination")"
      [ -e "$destination" ] || cp "$source" "$destination"
    done
fi

chown -R spring:spring "$UPLOAD_DIR"

exec su-exec spring java -XX:MaxRAMPercentage=75 -jar /app/app.jar
