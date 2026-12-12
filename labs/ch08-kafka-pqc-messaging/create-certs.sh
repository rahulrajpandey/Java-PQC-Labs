#!/usr/bin/env bash
set -euo pipefail

cert_dir=${KAFKA_CERT_DIR:-/run/kafka-certs}
store_password=changeit

mkdir -p "$cert_dir"

artifacts=(
  server.p12
  kafka.pem
  client-trust.p12
  key-password.txt
  keystore-password.txt
)
existing_artifacts=0
for artifact in "${artifacts[@]}"; do
  if [[ -e "$cert_dir/$artifact" ]]; then
    existing_artifacts=$((existing_artifacts + 1))
  fi
done

if (( existing_artifacts == ${#artifacts[@]} )); then
  temporary_dir=$(mktemp -d)
  trap 'rm -rf "$temporary_dir"' EXIT
  keytool -exportcert -alias kafka -keystore "$cert_dir/server.p12" \
    -storepass "$store_password" -rfc -file "$temporary_dir/server.pem"
  keytool -exportcert -alias kafka -keystore "$cert_dir/client-trust.p12" \
    -storetype PKCS12 -storepass "$store_password" -rfc \
    -file "$temporary_dir/trusted.pem"
  if ! cmp -s "$temporary_dir/server.pem" "$temporary_dir/trusted.pem"; then
    echo "Kafka certificate and client truststore do not match." >&2
    echo "Run 'docker compose down -v' to reset the Chapter 8 certificates, then retry." >&2
    exit 1
  fi
  echo "Reusing the existing matching Kafka certificate and truststore."
  exit 0
fi

if (( existing_artifacts > 0 )); then
  echo "Chapter 8 certificate volume is incomplete." >&2
  echo "Run 'docker compose down -v' to reset it, then retry." >&2
  exit 1
fi

keytool -genkeypair -alias kafka -dname 'CN=kafka' \
  -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA \
  -ext SAN=dns:kafka -validity 365 \
  -keystore "$cert_dir/server.p12" -storetype PKCS12 \
  -storepass "$store_password" -keypass "$store_password"

keytool -exportcert -alias kafka -keystore "$cert_dir/server.p12" \
  -storepass "$store_password" -rfc -file "$cert_dir/kafka.pem"

keytool -importcert -alias kafka -keystore "$cert_dir/client-trust.p12" \
  -storetype PKCS12 -storepass "$store_password" \
  -file "$cert_dir/kafka.pem" -noprompt

chmod 0444 "$cert_dir/server.p12" "$cert_dir/client-trust.p12"
printf '%s' "$store_password" > "$cert_dir/key-password.txt"
printf '%s' "$store_password" > "$cert_dir/keystore-password.txt"
chmod 0444 "$cert_dir/key-password.txt" "$cert_dir/keystore-password.txt"
