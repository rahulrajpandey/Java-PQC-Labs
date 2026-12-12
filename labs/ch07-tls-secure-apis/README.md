# Chapter 7 — Hybrid TLS and Secure Java APIs

**Code snapshot:** `ch07-tls-secure-apis` (tag after the chapter is complete)

**Lab command:** `docker compose run --build --rm ch07`

## Chapter goal

Chapter 6 introduced certificates and trust. This chapter moves that identity into a live TLS 1.3 connection and demonstrates the separate role of hybrid key exchange. SettleSafe exposes a small local HTTPS status API, and a Java client calls it while requiring the `X25519MLKEM768` group.

By the end, readers can:

- describe where TLS negotiates key exchange and where it authenticates the peer;
- configure key-exchange named groups with Java's `SSLParameters`;
- require a hybrid TLS 1.3 group so the connection cannot silently use a classical group;
- use JSSE handshake debugging to confirm the group selected in `ServerHello`; and
- get a first look at mutual TLS (mTLS), where the server also requires a client certificate; and
- recognize failures caused by untrusted certificates, a missing client certificate, and incompatible TLS protocol settings.

## Big idea: hybrid key exchange does not make every TLS component post-quantum

TLS 1.3 key exchange derives the session keys. Certificates and their signatures authenticate the peers. A hybrid group such as `X25519MLKEM768` combines X25519 ECDHE with ML-KEM-768 for key establishment; this lab uses conventional ECDSA certificates for server and client authentication. The example therefore demonstrates **hybrid key exchange**, not an all-post-quantum TLS session.

The JDK 25.0.5 update adds TLS 1.3 hybrid key exchange groups. The base Java 25 release did not yet include this update. Confirm the actual runtime version rather than relying on the major version alone. In the tested update, `X25519MLKEM768` is the preferred default when both peers support it. This lab restricts both peers to that one group to make the outcome explicit and prevent fallback.

## Coverage map

| Covered here | Deferred |
| --- | --- |
| TLS 1.3 HTTPS with Java's built-in JSSE and `HttpClient` | Spring Boot, production reverse proxies, ingress, and service meshes |
| Hybrid key exchange using `X25519MLKEM768` | ML-DSA certificate authentication in TLS |
| Temporary ECDSA server and client certificates with reciprocal trust | Production CA lifecycle, revocation, and client identity governance |
| mTLS success and missing-client-certificate rejection | Mapping certificate identities to users, roles, and application permissions |
| A hybrid-only policy and a TLS protocol mismatch failure | Fleet-wide negotiation, rollout telemetry, and client inventory |
| JSSE handshake debug to inspect the selected group | Detailed TLS transcript analysis and performance benchmarking |

## In the wild

[IETF RFC 10024](https://www.rfc-editor.org/rfc/rfc10024.html) standardizes three post-quantum/traditional hybrid key-agreement groups for TLS 1.3, including `X25519MLKEM768`. The UK's National Cyber Security Centre discusses the groups for TLS deployments and recommends offering hybrid key shares when client configuration allows it. Support still depends on the JDK update, the peer implementation, and network devices between them; a successful connection alone does not tell an operator which group was used.

Oracle's [JDK 25.0.5 release notes](https://www.oracle.com/java/technologies/javase/25-0-5-relnotes.html) document the three groups and explain how JSSE handshake debug shows the selected `ServerHello` key share. Java's [`SSLParameters.setNamedGroups`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/net/ssl/SSLParameters.html) API allows an application to restrict the groups for a connection.

**Checked 2026-12-12.** Java 25.0.5 **Works today** for hybrid TLS key exchange in JSSE. Public support is update- and peer-dependent. The lab does not claim post-quantum TLS authentication or universal interoperability.

## SettleSafe story

SettleSafe adds a local HTTPS status endpoint for its payout service. It uses temporary ECDSA certificates: the client trusts the server certificate, and the server trusts the client certificate. The server requires the client certificate as part of the TLS handshake. Both peers require TLS 1.3 and `X25519MLKEM768` for key exchange. The response includes the synthetic client certificate subject so readers can see the identity the TLS layer presented; this subject alone does not authorize an API operation.

The server key and trust store are generated inside the restricted container and removed on exit. No network access is needed for the HTTPS request: client and server communicate over loopback.

## Hands-on lab

From the repository root, run:

```sh
docker compose run --build --rm ch07
```

The script creates temporary ECDSA server and client key pairs. It places the server certificate in the client's trust store and the client certificate in the server's trust store, then runs a local HTTPS request with mTLS required. It prints the Java runtime version, enables JSSE handshake debugging, and captures the verbose trace in a temporary file. It prints the JSON result and the `ServerHello` named-group line, then deletes the trace and key material. If the Java run fails, it prints the last 80 lines of the captured diagnostics before cleanup.

Expected observations:

- `tlsProtocol` is `TLSv1.3` and `httpsStatus` is `200`.
- `requiredNamedGroup` is `X25519MLKEM768` and `hybridOnlyRequestSucceeded` is `true`.
- The JSSE debug excerpt identifies `X25519MLKEM768` as the server's selected key share.
- `clientCertificatePresented` is `true`: the API response shows the synthetic client certificate subject received by the server.
- `untrustedCertificateRejected` is `true`: the default client trust store does not trust the temporary server certificate.
- `missingClientCertificateRejected` is `true`: the client cannot call this server without a certificate.
- `protocolMismatchRejected` is `true`: a client requiring TLS 1.3 cannot connect to a server that only allows TLS 1.2.

The API's successful TLS handshake uses classical ECDSA certificates for both endpoints. The group shown in the `ServerHello` confirms hybrid key exchange; it does not describe the certificate signature algorithms. mTLS authenticates the client certificate at the transport layer. The application still needs its own authorization policy before allowing sensitive operations.

See the [captured Java 25 container output](../../docs/outputs/ch07-tls-secure-apis.md). Temporary certificates and trust stores are regenerated for each run and are not included in the output file.

## What can go wrong

- **Java reports feature version 25, but the hybrid group is unavailable.** Check that the runtime is 25.0.5 or a later update and that the selected JDK distribution includes the backport. Java 25 GA alone is not enough.
- **The TLS handshake succeeds, so the reader assumes hybrid was negotiated.** Check the `ServerHello` key share in JSSE debug output, or require only the hybrid group as this lab does.
- **The server certificate is not trusted.** TLS fails during peer authentication, before the API request is delivered. Trust the specific expected certificate or CA using a trust-store policy.
- **The mTLS server rejects a client without a certificate.** The TLS handshake fails before HTTP. A client certificate proves possession of its private key and its chain can establish trust; the application must still decide what that identity may do.
- **The peers have no common TLS protocol.** The handshake fails when the client requires TLS 1.3 and the server only allows TLS 1.2. The demo exercises this configuration error separately from its hybrid key-exchange check.
- **The certificate is described as post-quantum because the key exchange is hybrid.** The ECDSA certificate here remains a classical authentication mechanism. Key establishment and authentication need separate migration plans.
- **A larger hybrid ClientHello is blocked or fragmented.** Hybrid public values increase handshake data. Check middleboxes, proxies, packet sizing, and real clients when moving beyond this local lab.

## Confidence check

1. Which TLS handshake field tells you the key-exchange group that the server selected?
2. What does the server learn from the client certificate, and what does that not authorize?
3. Why does restricting the client to only the hybrid group make fallback visible?
4. What fails when the client does not trust the server certificate, and at which stage?
5. What does this lab establish about Java 25, and what does it not establish about other TLS peers?

## Go deeper in a later edition

Compare JSSE behavior across Java vendors and patch levels; test OpenSSL, browser, proxy, and cloud endpoints; measure handshake sizes and fragmentation; add client identity mapping and authorization policy; and investigate PQ certificate authentication as provider and client support evolves. Keep hybrid key exchange separate from server authentication, trust policy, and application authorization.

## References

- [RFC 10024: PQ/T Hybrid Key Agreement Mechanisms for TLS 1.3](https://www.rfc-editor.org/rfc/rfc10024.html)
- [Oracle JDK 25.0.5 release notes](https://www.oracle.com/java/technologies/javase/25-0-5-relnotes.html)
- [Java 25 `SSLParameters` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/net/ssl/SSLParameters.html)
- [NCSC: Using TLS to protect data](https://www.ncsc.gov.uk/guidance/using-tls-to-protect-data)
