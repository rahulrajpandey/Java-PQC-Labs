# Chapter 4 digital-signature output

**Command:** `docker compose run --build --rm settlesafe ch04`

**Environment:** Repository container, Java feature version 25; `SUN` provider for ML-DSA and Bouncy Castle 1.87 (`BC`) for SLH-DSA

**Captured:** 2026-12-11

The container built and verified successfully. Both signatures verified for the original synthetic payout authorization, and both rejected the altered message. The output contains no payout contents, private keys, or signature bytes.

```json
{
  "javaFeatureVersion": 25,
  "payoutAuthorizationBytes": 120,
  "mlDsa": {
    "algorithm": "ML-DSA",
    "parameterSet": "ML-DSA-65",
    "provider": "SUN",
    "publicKeyEncodingBytes": 1974,
    "signatureBytes": 3309,
    "verified": true,
    "alteredMessageRejected": true
  },
  "slhDsa": {
    "algorithm": "SLH-DSA",
    "parameterSet": "SLH-DSA-SHA2-192F",
    "provider": "BC",
    "publicKeyEncodingBytes": 66,
    "signatureBytes": 35664,
    "verified": true,
    "alteredMessageRejected": true
  }
}
```
