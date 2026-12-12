# Chapter 7 output: Hybrid TLS and Secure Java APIs

**Command:** `docker compose run --build --rm ch07`

**Environment:** Eclipse Temurin JDK 25 container, Java feature version 25, Temurin `25.0.5.1+2-LTS`.

**Captured:** 2026-12-12.

The script generates temporary ECDSA server and client certificates and reciprocal trust stores inside the container, then removes them when it exits. The output confirms a successful TLS 1.3 mTLS request using the hybrid `X25519MLKEM768` key exchange group. It also confirms rejection of an untrusted server certificate, a missing client certificate, and a TLS protocol mismatch.

```text
Generating 256-bit EC (secp256r1) key pair and self-signed certificate (SHA256withECDSA) with a validity of 30 days
    for: CN=localhost
Certificate stored in file <server.pem>
Certificate was added to keystore
Generating 256-bit EC (secp256r1) key pair and self-signed certificate (SHA256withECDSA) with a validity of 30 days
    for: CN=SettleSafe API Client
Certificate stored in file <client.pem>
Certificate was added to keystore
openjdk version "25.0.5.1" 2026-11-17 LTS
OpenJDK Runtime Environment Temurin-25.0.5.1+2 (build 25.0.5.1+2-LTS)
OpenJDK 64-Bit Server VM Temurin-25.0.5.1+2 (build 25.0.5.1+2-LTS, mixed mode, sharing)
{"javaFeatureVersion":25,"tlsProtocol":"TLSv1.3","cipherSuite":"TLS_AES_256_GCM_SHA384","clientCertificateSubject":"CN=SettleSafe API Client","httpsStatus":200,"requiredNamedGroup":"X25519MLKEM768","hybridOnlyRequestSucceeded":true,"clientCertificatePresented":true,"untrustedCertificateRejected":true,"missingClientCertificateRejected":true,"protocolMismatchRejected":true}
    "named group": X25519MLKEM768
```

The certificate subject demonstrates the client identity received during the TLS handshake; it does not authorize application actions. The `named group` line confirms the negotiated hybrid key exchange. Both endpoint certificates in this lab use classical ECDSA signatures, so this output does not demonstrate post-quantum TLS authentication.
