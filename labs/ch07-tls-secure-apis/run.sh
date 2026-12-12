#!/usr/bin/env bash
set -euo pipefail

work_dir="$(mktemp -d /tmp/settlesafe-ch07.XXXXXX)"
trap 'rm -rf "$work_dir"' EXIT
cd "$work_dir"

store_password='changeit'

keytool -genkeypair -alias api-server -dname 'CN=localhost' \
  -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA \
  -ext SAN=dns:localhost,ip:127.0.0.1 -validity 30 \
  -keystore server.p12 -storetype PKCS12 \
  -storepass "$store_password" -keypass "$store_password"

keytool -exportcert -alias api-server -keystore server.p12 \
  -storepass "$store_password" -rfc -file server.pem

keytool -importcert -alias api-server -keystore trust.p12 -storetype PKCS12 \
  -storepass "$store_password" -file server.pem -noprompt

keytool -genkeypair -alias api-client -dname 'CN=SettleSafe API Client' \
  -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA \
  -validity 30 -keystore client.p12 -storetype PKCS12 \
  -storepass "$store_password" -keypass "$store_password"

keytool -exportcert -alias api-client -keystore client.p12 \
  -storepass "$store_password" -rfc -file client.pem

keytool -importcert -alias api-client -keystore client-trust.p12 -storetype PKCS12 \
  -storepass "$store_password" -file client.pem -noprompt

java -version
if java --add-modules jdk.httpserver -Djavax.net.debug=ssl:handshake \
  -jar /app/settlesafe.jar ch07 \
  "$work_dir/server.p12" "$work_dir/trust.p12" \
  "$work_dir/client.p12" "$work_dir/client-trust.p12" \
  >"$work_dir/result.json" 2>"$work_dir/jsse-debug.log"; then
  cat "$work_dir/result.json"
  if ! grep -i -A5 -B1 'server_share' "$work_dir/jsse-debug.log" \
    | grep -i 'named group' | sed -n '1p'; then
    echo "Could not find the selected ServerHello key share in JSSE diagnostics."
    tail -n 80 "$work_dir/jsse-debug.log"
    exit 1
  fi
else
  java_status=$?
  echo "Chapter 7 TLS demo failed. Final JSSE diagnostics:"
  tail -n 80 "$work_dir/jsse-debug.log"
  exit "$java_status"
fi
