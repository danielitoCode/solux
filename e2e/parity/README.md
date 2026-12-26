# Evidencia de paridad

Cada runner publica `artifacts/e2e/<platform>-checkpoint.json`:

```json
{
  "contractVersion": 1,
  "fixtureSet": "solux-p0-reservation-payment-v1",
  "platform": "web",
  "reservationId": "UUID",
  "status": "completed",
  "assignedEngineerId": "UUID",
  "forecast": {"consumablesCup": 800, "laborUsd": 50, "exchangeRate": 400},
  "closeout": {"totalChargeUsd": 67.5, "exchangeRate": 400, "customerChargeCount": 1},
  "payments": {"count": 2, "paidUsd": 67.5, "balanceUsd": 0},
  "assertions": {"closeoutCreatedPayment": false, "idempotentReplay": true}
}
```

El comparador excluye `platform`, timestamps no contractuales y metadatos UI. No excluye importes, UUID de fixture, asignación, estado, snapshots FX ni cardinalidad de operaciones. Un checkpoint ausente o de versión distinta falla cerrado.
