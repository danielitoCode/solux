# P0 — Matriz de autorización operativa

## Fuente de verdad

Backend Supabase es autoridad. La UI consulta `has_job_action_permission(action_key, reservation_id)` para ocultar o bloquear acciones; las RPC, RLS y triggers vuelven a validar cada escritura. Los permisos de módulos (`user_permissions`) no sustituyen grants operativos `jobs.*`.

## Matriz efectiva

| Actor | Lectura | Escritura permitida |
|---|---|---|
| Admin activo | Equipo completo | Crear reserva sin asignación; asignar/reasignar Ingeniero; crear/editar/compartir cotización en `pending` o `confirmed`. No cambia estado ni registra operación de Engineer/Operator. |
| Support/Sales activos sin rol operativo | Equipo completo | Sin escritura operativa. |
| Perfil con rol operativo Engineer u Operator | Equipo completo | Acciones del rol operativo, sujetas a asignación y grant vigente. |
| Engineer activo | Equipo completo | Crear reserva autoasignada; previsión, mano de obra, levantamiento, estado, cierre, cancelación, cotización y asignación de Operators, únicamente en reserva asignada y con grant vigente. |
| Operator activo | Equipo completo | Consumo real y adjuntos, únicamente en reserva con asignación activa y estado `in_progress`. |

## Reglas transversales

- Perfil inactivo: denegación total.
- Grant revocado o expirado: denegación inmediata; historial no concede acceso.
- Cambio de rol o desactivación: revoca grants incompatibles; restaurar rol no restaura grants.
- Reasignación: Engineer anterior pierde acceso contextual al confirmarse nuevo `assigned_to`; RPC retira Operators activos y registra eventos. Nuevo Engineer requiere grant vigente.
- `completed` y `cancelled`: lectura conservada; mutaciones operativas denegadas.
- Consumo real: solo Operator asignado y `in_progress`.
- Cotización: Admin o Engineer responsable; solo `pending`/ `confirmed`.
- Asignación de Engineer: Admin activo con `jobs.assign_engineer`; no modifica reservas terminales.
- Adjuntos: Engineer responsable en estado no terminal; Operator asignado durante `in_progress`.
- La UI no reemplaza autorización backend. Un fallo al consultar permiso se interpreta como denegación.

## Cambios incluidos en 059

- Revalida perfil activo, rol operativo activo, acción permitida y grant no revocado/no expirado.
- Centraliza contexto de asignación y estado terminal en `has_job_action_permission`.
- Extiende inmutabilidad terminal a previsiones, levantamientos, cotizaciones, asignaciones, historial, cierres y cancelaciones.
- Alinea Storage de adjuntos con la misma autorización contextual.
- No crea ni modifica perfiles, grants, reservas, secretos ni datos de staging.

## Cobertura

| Caso | Backend | Android/UI |
|---|---|---|
| Grant activo por acción | RPC/trigger | Mapper y guardas locales; backend consultado por Web |
| Grant revocado/expirado | Helper central filtra ambos | Mapper Android descarta revocados/expirados |
| Engineer no responsable | Contexto de reserva | Guardas Android consultan asignación |
| Operator retirado | Asignación activa requerida | Guardas Android consultan operadores activos |
| Consumo fuera de `in_progress` | Denegado | Modelo Android deniega |
| Reserva terminal | Helper y trigger de registros | Modelo Android deniega; controles Web consultan backend |
| Reasignación | RPC Admin, retira Operators y registra eventos | Panel Web solo Admin; Engineer solo responsable |
| Support/Sales | Solo `jobs.read_team` | Sin controles de escritura operativa |

## Pendientes de validación

- Ejecutar pruebas SQL de migración en base desechable con fixtures Admin, dos Engineers y Operator.
- Validar grant revocado y expirado con JWT de cada actor.
- Validar reasignación: acceso del Engineer anterior denegado, nuevo responsable autorizado, Operators anteriores retirados.
- Validar cada mutación tras `completed` y `cancelled`.
- Ejecutar pruebas unitarias Android y build/test Web.
- Aplicar 059 en staging solo con autorización separada. No aplicar en producción.
