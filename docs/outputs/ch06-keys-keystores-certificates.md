# Chapter 6 output: Keys, Keystores, and Certificates

**Command:** `docker compose run --build --rm ch06`

**Environment:** Eclipse Temurin JDK 25 container, Java feature version 25.

**Captured:** 2026-12-12.

The temporary CA and merchant key were generated inside the container. The script removes both keystores and certificates when it exits.

```text
Generating ML-DSA-65 key pair and self-signed certificate (ML-DSA-65) with a validity of 30 days
    for: CN=SettleSafe Local CA
Certificate stored in file <ca.pem>
Generating ML-DSA-65 key pair and self-signed certificate (ML-DSA-65) with a validity of 30 days
    for: CN=SettleSafe Merchant
Certificate was added to keystore
Certificate reply was installed in keystore
{"javaFeatureVersion":25,"keystore":"PKCS12","privateKeyAlgorithm":"ML-DSA","certificateChainLength":2,"issuerMatchesTrustedCa":true,"merchantChainValid":true,"missingTrustRejected":true,"merchantSignatureValid":true,"changedPayoutRejected":true}
```

The merchant chain validates when the local CA is explicitly trusted. PKIX rejects validation without a trust anchor, the signed payout verifies, and a one-byte change to the payout is rejected. No key material, password, certificate fingerprint, or host-specific path is included here.
