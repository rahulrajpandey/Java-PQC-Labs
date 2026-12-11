# Chapter 5 hybrid crypto-agility output

**Command:** `docker compose run --build --rm settlesafe ch05`

**Environment:** Repository container, Java feature version 25; `SunJCE` for ML-KEM-768, HKDF-SHA256, and AES-GCM; Bouncy Castle 1.87 (`BC`) lightweight API for X-Wing

**Captured:** 2026-12-11

The container built and passed `mvn verify`. Both suites recovered the synthetic payout instruction. The receiver rejected an ML-KEM-only envelope when hybrid mode was required, rejected modified ciphertext, and rejected an unsupported envelope version. The output contains no payout data, keys, or ciphertext bytes.

```json
{
  "javaFeatureVersion": 25,
  "formatVersion": 2,
  "plaintextBytes": 120,
  "pqOnly": {
    "suite": "ML-KEM-768",
    "hybrid": false,
    "kemProvider": "SunJCE",
    "kdfProvider": "SunJCE",
    "aeadProvider": "SunJCE",
    "encapsulationBytes": 1088,
    "wireBytes": 1280,
    "overheadBytes": 1160,
    "roundTripMatches": true
  },
  "hybrid": {
    "suite": "X-WING-ML-KEM-768-X25519",
    "hybrid": true,
    "kemProvider": "BC",
    "kdfProvider": "SunJCE",
    "aeadProvider": "SunJCE",
    "encapsulationBytes": 1120,
    "wireBytes": 1312,
    "overheadBytes": 1192,
    "roundTripMatches": true
  },
  "pqOnlyRoundTripMatches": true,
  "hybridRoundTripMatches": true,
  "downgradeAttemptRejected": true,
  "tamperedCiphertextRejected": true,
  "unsupportedVersionRejected": true
}
```
