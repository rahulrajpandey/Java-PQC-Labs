# Chapter 2 Java toolbox output

**Command:** `docker compose run --build --rm settlesafe ch02`

**Environment:** Repository container, Java feature version 25

**Captured:** 2026-12-11

The image built successfully and both examples completed. Provider names, encoded public-key lengths, and output lengths can vary with the runtime or provider.

```json
{
  "javaFeatureVersion": 25,
  "kem": {
    "algorithm": "ML-KEM",
    "parameterSet": "ML-KEM-768",
    "provider": "SunJCE",
    "publicKeyEncodingBytes": 1206,
    "encapsulationBytes": 1088,
    "sharedSecretBytes": 32,
    "sharedSecretsMatch": true
  },
  "signature": {
    "algorithm": "ML-DSA",
    "parameterSet": "ML-DSA-65",
    "provider": "SUN",
    "publicKeyEncodingBytes": 1974,
    "signatureBytes": 3309,
    "verified": true,
    "tamperedMessageRejected": true
  }
}
```
