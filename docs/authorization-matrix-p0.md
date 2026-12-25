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
- `completed` y `cancelled`: lectura conservada; reserva y registros operativos inmutables.
- Consumo real: solo Operator asignado y `in_progress`.
- Cotización: Admin o Engineer responsable; solo `pending`/ `confirmed`.
- Asignación de Engineer: Admin activo con `jobs.assign_engineer`; no modifica reservas terminales.
- Adjuntos: Engineer responsable u Operator asignado; denegados tras estado terminal.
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
| Grant revocado/expirado | Helper central filtra ambos; test SQL verifica helper | Web revalida antes de guardar/cerrar/compartir/consumir; Android depende de RPC/lease backend |
| Engineer no responsable | Contexto de reserva | Guardas Android consultan asignación |
| Operator retirado | Asignación activa requerida | Guardas Android consultan operadores activos |
| Consumo fuera de `in_progress` | Denegado | Modelo Android deniega |
| Reserva terminal | Helper y trigger de registros | Modelo Android deniega; controles Web consultan backend |
| Reasignación | RPC Admin, retira Operators y registra eventos; fixtures deterministas | Panel Web recarga permiso por reserva y actor; Android prueba transferencia local de responsable |
| Support/Sales | Solo `jobs.read_team` | Sin controles de escritura operativa |

## Cobertura añadida en la rama P0

- Fixtures SQL usan exclusivamente los seis UUID generados por el propio test; no seleccionan perfiles preexistentes.
- Fixtures Engineer incluyen `jobs.create` y todos los grants requeridos por los escenarios.
- Test SQL comprueba reasignación, revocación, expiración, retirada de Operator, estados terminales y presencia del trigger de inmutabilidad en tablas operativas.
- Web revalida grants inmediatamente antes de guardar cotización, compartir, cerrar trabajo y agregar/eliminar consumo.
- Panel de asignaciones Web invalida permisos al cambiar reserva, actor o estado; no reutiliza autorización contextual anterior.
- Android amplía pruebas de reasignación de Engineer y sustitución/retirada de Operator. Estas pruebas validan contexto local; no prueban grants remotos.

## Pendientes de validación

- Ejecutar migración 059 y `authorization_matrix_059.sql` en PostgreSQL local desechable. Supabase Branch no está disponible sin plan Pro.
- El test SQL invoca `admin_save_business_estimate_v2` con `SET LOCAL ROLE authenticated` y JWT simulado: primero con `jobs.forecast.write` expirado y después con `jobs.budget.write` revocado. Además verifica helper y RPC de creación, asignación, estado, consumo, cancelación y cierre.
- Las tablas hijas conceden `SELECT` a `authenticated`, no INSERT/UPDATE/DELETE directos; escrituras operativas pasan por RPC `SECURITY DEFINER` con validación interna. Por tanto, pruebas de RPC son el camino real de escritura; DML directo se bloquea por privilegios/RLS.
- El test ejecuta INSERT/UPDATE/DELETE contra registros operativos asociados a reserva `cancelled`, y UPDATE/DELETE de `job_closeouts` asociado a reserva `completed`; comprueba también trigger instalado en las diez tablas objetivo.
- Pendiente: ejecutar el test en PostgreSQL local para confirmar sintaxis, grants y comportamiento del rol `authenticated`; no se pudo ejecutar en este entorno porque no hay `psql`, Docker ni Supabase CLI.

### Validación local (PowerShell)

Requisitos: Docker Desktop, Supabase CLI, `psql`; ejecutar desde raíz del repositorio. El reset elimina datos de la DB local Supabase. El script bloquea URLs que no sean `localhost:54322`.

```powershell
.\\scripts\\test-authorization-059.ps1 -ResetLocalDatabase
```

`supabase db reset` reconstruye la DB local y aplica migraciones del repositorio, incluida 059. Después ejecuta `supabase/tests/authorization_matrix_059.sql`; fixtures y cambios de grants terminan en `ROLLBACK`.
- Ejecutar CI Web y Android sobre el HEAD actualizado. El workflow Android no se dispara por push a esta rama sin PR.
- Aplicar 059 en staging solo tras superar DB desechable y CI, según autorización previa. No aplicar en producción.

## Auditoría SECURITY DEFINER (staging, 2026-12-25)

Security Advisor baseline: 11 funciones ejecutables por `anon` y 48 por `authenticated`. No se revocan permisos en bloque: las políticas RLS existentes invocan varios helpers como parte de sus predicados.

### Exposición anon intencional

- Formularios públicos: `create_contact_message`, `create_reservation`, `create_support_ticket`.
- Seguimiento mediante código opaco: `get_reservation_by_tracking`, `get_reservation_materials_by_tracking`, `get_reservation_materials_total_by_tracking`, `get_ticket_by_tracking`, `get_ticket_messages_by_tracking`.
- Helpers de políticas públicas: `current_user_role` devuelve NULL sin usuario autenticado; `is_staff` devuelve false. Políticas de lectura pública los invocan para ocultar filas privadas. Revocar EXECUTE a anon rompería esas lecturas.

### Exposición authenticated intencional

- Helpers RLS/Storage: `current_user_role`, `current_operational_role`, `is_staff`, `has_feature`, `can_access_reservation_work`, `can_edit_reservation_consumables`, `can_manage_reservation_work`, `is_reservation_engineer`, `is_reservation_operator`, `has_job_action_permission`, `can_access_job_attachment`.
- RPC operativas y financieras: mantienen EXECUTE para authenticated; cada escritura debe validar actor/rol/grant/contexto mediante la propia RPC, triggers o ambos.
- Helpers internos de triggers: sin EXECUTE para anon/authenticated.

### Controles revisados

- `public` y `extensions` no conceden CREATE a anon ni authenticated; no se detectó posibilidad de shadowing por esos roles.
- RPC críticas de reasignación, creación Engineer, asignación Operator, cierre y consulta de previsión revisadas contra perfil activo, asignación, grants y estado.
- Migración 059 centraliza validación de grants vigentes, contexto y estados terminales.
- No eliminar SECURITY DEFINER ni revocar EXECUTE indiscriminadamente: rompería RLS/Storage y flujos públicos.
- Repetir Security Advisor después de aplicar 059. Objetivo: conservar únicamente las exposiciones intencionales documentadas; investigar cada delta.
