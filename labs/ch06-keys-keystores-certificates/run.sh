#!/usr/bin/env bash
set -euo pipefail

work_dir="$(mktemp -d /tmp/settlesafe-ch06.XXXXXX)"
trap 'rm -rf "$work_dir"' EXIT
cd "$work_dir"

store_password='changeit'

keytool -genkeypair -alias local-ca -dname 'CN=SettleSafe Local CA' \
  -keyalg ML-DSA -groupname ML-DSA-65 -sigalg ML-DSA-65 \
  -ext bc:c -ext ku=keyCertSign,cRLSign -validity 30 \
  -keystore ca.p12 -storetype PKCS12 \
  -storepass "$store_password" -keypass "$store_password"

keytool -exportcert -alias local-ca -keystore ca.p12 \
  -storepass "$store_password" -rfc -file ca.pem

keytool -genkeypair -alias merchant -dname 'CN=SettleSafe Merchant' \
  -keyalg ML-DSA -groupname ML-DSA-65 -sigalg ML-DSA-65 \
  -validity 30 -keystore merchant.p12 -storetype PKCS12 \
  -storepass "$store_password" -keypass "$store_password"

keytool -certreq -alias merchant -keystore merchant.p12 \
  -storepass "$store_password" -file merchant.csr

keytool -gencert -alias local-ca -keystore ca.p12 \
  -storepass "$store_password" -infile merchant.csr -outfile merchant.pem -rfc \
  -validity 30 -ext ku=digitalSignature

keytool -importcert -alias local-ca -keystore merchant.p12 \
  -storepass "$store_password" -file ca.pem -noprompt

keytool -importcert -alias merchant -keystore merchant.p12 \
  -storepass "$store_password" -file merchant.pem -noprompt

java -jar /app/settlesafe.jar ch06 "$work_dir/merchant.p12" "$work_dir/ca.pem"
