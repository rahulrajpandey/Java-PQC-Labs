# Chapter 1 setup check output

**Command:** `docker compose run --build --rm settlesafe`

**Environment:** Repository container, Java feature version 25

**Captured:** 2026-12-11

The image built successfully and the setup check exited successfully. INFO logs were written to stderr; this is the JSON written to stdout:

```json
{"application":"SettleSafe","javaFeatureVersion":25,"message":"Java and Maven setup is running","milestone":"setup-v3"}
```
