# P0 E2E: reserva, Android y pago

## Contrato compartido

Fuente canónica: `e2e/contracts/reservation-lifecycle.v1.json`. Versión de contrato: 1. Identificador de fixture: `solux-p0-reservation-payment-v1`.

Web y Android deben validar los mismos resultados persistidos en Supabase. No se exige igualdad de navegación: Web crea reserva pública; Android representa creación en sitio por Engineer y trabajo asignado.

## Datos deterministas

- Fecha de visita fija: 2035-01-20. Snapshot FX generado por runner con offset de -300 s para cumplir frescura de cierre.
- Tasa fija de prueba: 400 CUP/USD, fuente `DIRECTORIO_CUBANO`.
- Consumibles: 800 CUP previstos; mano de obra prevista: 50 USD.
- Cierre: 1.000 CUP cargo consumibles, 60 USD mano de obra, 5 USD otros; total esperado: 67,50 USD.
- Pagos: 30 USD + 37,50 USD; saldo final 0 USD.
- Identidades y UUID reservados para E2E. Correos bajo `.invalid`; nunca usar cuentas reales.

Los importes del fixture son contrato de cálculo, no seed SQL. El aprovisionamiento debe crear identidades Auth y grants en Supabase local desechable. No reutilizar fixture en staging/producción.

## Flujo y checkpoints

1. Cliente anónimo crea reserva Web; status `pending`; tracking permite consulta pública sin exponer UUID ni PII adicional.
2. Admin asigna Engineer.
3. Engineer Android consulta reserva asignada; registra levantamiento, previsión y cotización preliminar.
4. Admin asigna Operator; Operator registra consumo real según permisos.
5. Engineer responsable cierra reserva con snapshot FX nuevo; backend crea exactamente un `customer_charge`, status `completed`.
6. Registrar pagos parcial y final con `operation_key` estable; saldo final cero.
7. Repetir pago con misma clave: sin duplicado. Confirmar estado operativo no cambia al pagar.

## Paridad

Comparar entre ejecuciones Web y Android: status/assignment, survey, quotation JSON y snapshot FX, consumos reales, closeout total y snapshot FX, customer_charge, pagos, paid amount y balance. UUID de reserva puede diferir porque la RPC pública genera UUID en servidor y Android usa UUID cliente; cada checkpoint debe aportar UUID válido, pero comparador omite ese campo. Usar mismo set de identidades y fixture lógico. Normalizar timestamps a UTC y decimales a escala de DB antes de comparar.

## Evidencia requerida

- JUnit/Vitest/Playwright y Android instrumentation XML.
- JSON de checkpoints por plataforma con `fixtureSet`, `contractVersion`, IDs, importes, snapshots, status y claves de idempotencia.
- Diff de paridad generado desde checkpoints.
- Capturas UI solo como evidencia complementaria; no sustituyen verificaciones DB.

## Límites de seguridad

- Solo Supabase local descartable; no staging ni producción.
- No enviar WhatsApp ni ejecutar pasarela real. Registro de pagos es contable.
- No usar `service_role` desde navegador o Android. Aprovisionamiento privilegiado exclusivamente en proceso local de test.
- No modificar estados terminales ni borrar datos fuera de la base local.
- La API de tasas externa queda fuera del test: usar snapshot fijo del contrato.
