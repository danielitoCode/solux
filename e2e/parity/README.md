# Evidencia de paridad

El collector `e2e/support/collect-checkpoint.mjs` genera `artifacts/e2e/<platform>-checkpoint.json` consultando datos persistidos en Supabase local con `service_role` desde Node. No consume objetos esperados en memoria ni expone esa clave a browser/APK.

```json
{
  "contractVersion": 1,
  "fixtureSet": "solux-p0-reservation-payment-v1",
  "platform": "web",
  "reservationId": "UUID validado, no comparado entre plataformas",
  "status": "completed",
  "assignedEngineerId": "UUID compartido",
  "assignedOperatorId": "UUID compartido",
  "survey": {"panel_count": 1, "base_count": 1, "roof_type": "CONCRETE"},
  "forecast": {"consumablesCup": 800, "laborUsd": 50, "totalUsd": 52, "exchangeRate": 400},
  "quotation": {"materialsCup": 800, "laborUsd": 50, "totalUsd": 52, "exchangeRate": 400, "exchangeRateSource": "DIRECTORIO_CUBANO", "exchangeRateAt": "UTC timestamp"},
  "materials": {"count": 1, "quantity": 1, "costCup": 800},
  "closeout": {"totalChargeUsd": 67.5, "exchangeRate": 400, "exchangeRateSource": "DIRECTORIO_CUBANO", "exchangeRateAt": "UTC timestamp", "customerChargeCount": 1, "closeoutCount": 1},
  "payments": {"count": 2, "paidUsd": 67.5, "balanceUsd": 0},
  "assertions": {"closeoutCreatedPayment": false, "closeoutReplay": true, "idempotentReplay": true}
}
```

El comparador excluye `platform`, `reservationId` y timestamps FX exactos (cada snapshot se valida por separado: fresco, no futuro, fuente correcta y cierre posterior a cotización). Exige igualdad de identidades asignadas, levantamiento, previsión, cotización, consumo, cierre, pagos e invariantes. Valida formato no vacío de UUID en cada checkpoint. Diferencias numéricas o filas/cardinalidades fuera del contrato fallan antes de comparar.

Evidencia completa: reporte Playwright, XML Android instrumentation, checkpoint JSON por plataforma y resultado del comparador. Un checkpoint ausente, incompleto o de versión distinta falla cerrado.
