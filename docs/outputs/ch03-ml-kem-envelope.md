# Chapter 3 ML-KEM payout-envelope output

**Command:** `docker compose run --build --rm settlesafe ch03`

**Environment:** Repository container, Java feature version 25, SunJCE provider

**Captured:** 2026-12-11

The container built successfully. The recipient recovered the synthetic instruction, while a different recipient key and a modified ciphertext were rejected. No plaintext or secret key material appears in the output.

```json
{
  "javaFeatureVersion": 25,
  "kem": "ML-KEM",
  "parameterSet": "ML-KEM-768",
  "kdf": "HKDF-SHA256",
  "aead": "AES/GCM/NoPadding",
  "kemProvider": "SunJCE",
  "kdfProvider": "SunJCE",
  "cipherProvider": "SunJCE",
  "plaintextBytes": 120,
  "encapsulationBytes": 1088,
  "hkdfSaltBytes": 32,
  "gcmNonceBytes": 12,
  "ciphertextBytesIncludingTag": 136,
  "binaryFieldBytesExcludingFraming": 1268,
  "binaryFieldOverheadBytes": 1148,
  "payoutRoundTripMatches": true,
  "wrongRecipientRejected": true,
  "tamperedCiphertextRejected": true
}
```
