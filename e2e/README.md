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
- Identidades lógicas y correos bajo `.invalid`; el seeder crea UUID Auth/producto al iniciar DB. Cada plataforma genera UUID de reserva independiente; collector los registra y valida. Nunca usar cuentas reales.

Los importes del fixture son contrato de cálculo, no seed SQL. El aprovisionamiento debe crear identidades Auth y grants en Supabase local desechable. No reutilizar fixture en staging/producción.

## Flujo y checkpoints

1. Playwright crea reserva pública desde formulario Web; comprueba `pending`, tracking y seguimiento.
2. Playwright autentica Admin/Engineer/Operator separados y asigna Engineer mediante RPC administrativa.
3. Engineer guarda estado `confirmed`, levantamiento técnico, previsión versionada y cotización preliminar con snapshot FX.
4. Engineer pasa a `in_progress` y asigna Operator; Operator registra consumo real vía RPC.
5. Engineer responsable ejecuta cierre con snapshot FX nuevo; backend crea exactamente un `customer_charge`, status `completed`.
6. Admin registra pagos parcial y final con `operation_key` estable; saldo final cero.
7. Repetir cierre y pago con mismas claves: sin duplicados. Confirmar estado operativo no cambia al pagar.

Playwright maneja formulario/seguimiento en navegador y ejecuta operaciones autenticadas mediante RPC Supabase. Android instrumentation ejecuta ciclo on-device con Supabase Kotlin SDK y tres sesiones Auth; no utiliza `service_role`. Ambos recorridos usan misma DB local y mismo set de usuarios/producto.

## Paridad

Comparar entre ejecuciones Web y Android: status/assignment, survey, quotation JSON y snapshot FX, consumos reales, closeout total y snapshot FX, customer_charge, pagos, paid amount y balance. UUID de reserva puede diferir porque la RPC pública genera UUID en servidor y Android usa UUID cliente; cada checkpoint debe aportar UUID válido, pero comparador omite ese campo. Usar mismo set de identidades y fixture lógico. Normalizar timestamps a UTC y decimales a escala de DB antes de comparar.

## Evidencia requerida

- Reporte Playwright, Android instrumentation XML y logcat con ID de reserva Android.
- JSON de checkpoints generado desde DB, no desde estado esperado en memoria.
- Comparador Web/Android exige misma versión, asignaciones, levantamiento, importes, snapshots FX, cierre, pagos e invariantes; UUID de reserva se valida pero se excluye porque cada plataforma crea reserva independiente.
- Workflow manual `Solux Web + Android lifecycle parity E2E` ejecuta ambos recorridos contra misma DB local y publica diff/evidencias.
- Capturas UI solo como evidencia complementaria; no sustituyen verificaciones DB.

## Límites de seguridad

- Solo Supabase local descartable; no staging ni producción.
- No enviar WhatsApp ni ejecutar pasarela real. Registro de pagos es contable.
- `service_role` solo en seeder/collector Node del runner local; nunca en navegador, APK o Android instrumentation.
- No modificar estados terminales ni borrar datos fuera de la base local.
- La API de tasas externa queda fuera del test: usar snapshot fijo del contrato.
