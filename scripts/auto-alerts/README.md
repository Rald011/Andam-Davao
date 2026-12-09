# Auto alerts (offline core)

Parses the GDACS RSS CAP feed into alerts, filters for Orange or Red events that
affect the Philippines, and maps them to announcement documents for the admin
dashboard. Batch 1: no Firebase and no network.

```sh
npm install
npm test
```

Tests use the real sample in `fixtures/` and synthetic alerts in `tests/synthetic.mjs`.
