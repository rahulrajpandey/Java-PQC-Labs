# Security policy

This repository is an educational lab, not a production payment or cryptographic service. Use only synthetic data and test keys.

## Reporting a vulnerability

Until a private reporting channel is configured for the public repository, do not include exploit details, credentials, private keys, or personal data in public issues. Contact the repository owner privately through their GitHub profile.

## Lab safety

- Inspect unfamiliar Compose changes before starting containers.
- Do not mount the Docker socket or sensitive host directories into lab containers.
- Do not commit credentials, private keys, `.env` files, or unredacted logs.
- Treat cryptographic examples as demonstrations; do not reuse them in production without expert review.
