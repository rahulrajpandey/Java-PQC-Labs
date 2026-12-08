# Chapter 1 — SettleSafe baseline

This lab establishes the application and container workflow before PQC changes begin. Later chapters will add one capability at a time and tag each stable milestone.

## Run

From the repository root:

```sh
docker compose up --build
```

In another terminal, capture:

```sh
curl --fail --silent http://localhost:8080/api/v1/status
curl --fail --silent http://localhost:8080/actuator/health
```

Expected API response:

```json
{"application":"SettleSafe","milestone":"ch01-baseline","message":"Educational baseline is running"}
```

The service is intentionally not yet handling payouts or cryptographic operations. The next lab will add the first cryptographic inventory and a baseline flow using synthetic data only.
