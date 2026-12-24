# Reconciliación de migraciones Supabase — staging

**Proyecto:** `tcwmardhrdappdpygyha`  
**Repositorio/ref:** `danielitoCode/solux` / `ui-updates`  
**Corte:** 2026-12-24  
**Alcance:** archivos `001–050`, catálogo PostgreSQL, RLS, Storage, grants, semillas, historial y evidencia externa.  
**Impacto:** auditoría read-only. Sin DDL/DML; sin cambios de esquema, datos, configuración o historial.

## Dictamen

El responsable confirma aplicación de `001–050`. El estado actual contiene la mayoría de objetos representativos, pero hay desviaciones concretas y la ejecución histórica individual no puede demostrarse.

- `001–050`: aplicación declarada; inventario contrastado parcialmente con PostgreSQL; trazabilidad histórica no demostrada.
- `051–056`: seis entradas presentes en `supabase_migrations.schema_migrations`.
- No reejecutar migraciones antiguas.
- No insertar filas artificiales en `schema_migrations`.
- No declarar equivalencia total hasta resolver desviaciones y validar semántica de funciones/policies.

## 1. Historial

Consulta directa:

```sql
select version, name
from supabase_migrations.schema_migrations
order by version;
```

| Version | Migration |
|---|---|
| 20261223160710 | finance_read_scope_and_currency_summary |
| 20261223161346 | public_view_and_rpc_security_hardening |
| 20261223161411 | public_rls_helper_anon_execution |
| 20261224194108 | engineer_reservation_auto_assignment_054 |
| 20261224194115 | engineer_responsible_reservation_status_rpc_055 |
| 20261224201553 | quotation_pending_confirmed_only_056 |

No hay registros para `001–050`. La tabla contiene columna `statements`; las seis entradas anteriores sí conservan SQL registrado.

## 2. Inventario de PostgreSQL

| Objeto | Cantidad |
|---|---:|
| Tablas públicas | 40 |
| Tablas con RLS | 40 |
| Tablas sin RLS | 0 |
| Tablas con FORCE RLS | 0 |
| Policies públicas | 67 |
| Triggers públicos | 69 |
| Constraints públicas | 200 |
| Índices públicos | 92 |
| Funciones públicas | 74 |
| Grants de tabla | 785 |
| Grants de columna | 5.068 |

Dos tablas tienen RLS habilitado, pero ninguna policy:

- `offline_installations`
- `offline_installation_proofs`

Este estado coincide con tablas creadas por migración 036; migración 037 añade unicidad global de `key_thumbprint`. Índices observados: `offline_installations_user_active_idx`, `offline_installations_key_thumbprint_global_uidx`, `offline_installation_proofs_expiry_idx`. La ausencia de policies deja acceso directo bloqueado por RLS, pero debe confirmarse si el diseño esperado era acceso exclusivo por Edge Function/service role.

### Tablas, funciones y columnas representativas

Presentes:

- Base: `profiles`, `company_profile`, `services`, `projects`, `contact_info`, `business_hours`, `contact_messages`, `catalog_items`, `reservations`, `support_tickets`, `ticket_messages`.
- Finanzas: `financial_settings`, `employees`, `financial_operations`, `inventory_movements`, `job_labor`, `job_closeouts`, `job_cancellations`.
- Operación: `consumable_products`, `reservation_materials`, `labor_estimates`, `reservation_consumable_estimates`, `customer_provided_materials`, `business_estimate_sync_state`, `reservation_operators`, `reservation_assignment_events`, `job_action_catalog`, `job_action_permissions`, `operational_roles`, `operational_role_actions`.
- Offline: `offline_installations`, `offline_installation_proofs`.
- Cotización/levantamiento: `reservation_quotations`, `reservation_technical_surveys`.
- Precios: `consumable_price_reports`, `consumable_products.max_reported_price`.
- Auditoría: `reservations.created_by`.

Funciones representativas presentes:

- `admin_create_reservation(...)`
- `admin_update_reservation_status(...)`
- `save_reservation_quotation(...)`
- `record_reservation_quotation_share(...)`
- `save_reservation_technical_survey(...)`
- `get_financial_summary_by_currency(...)`
- `notify_whatsapp_webhook()`

Los cuerpos actuales incluyen reemplazos posteriores a las migraciones iniciales. La presencia de una firma no acredita igualdad semántica con cada versión histórica. Los cambios posteriores 038, 041–050 y 051–056 deben tratarse como capas de reemplazo, no como ausencia de las versiones originales.

## 3. Desviaciones concretas

### P0 — Migración 018: falta `notification_settings`

El catálogo devuelve:

- `to_regclass('public.notification_settings') = NULL`.
- Función `notify_whatsapp_webhook()` presente.
- Tres triggers `trg_notify_reservations`, `trg_notify_tickets`, `trg_notify_contact` presentes.
- Extensión `pg_net` instalada.

La migración 018 crea `public.notification_settings`, la consulta dentro de la función. La función captura cualquier excepción y devuelve `NEW`; con la tabla ausente, las altas pueden continuar sin notificación y generar warning. Es desviación funcional confirmada. No se corrigió.

### P1 — Migraciones 005 y 041: falta bucket público `company-assets`

`storage.buckets` contiene `job-attachments` (privado, 20 MiB, MIME esperados), pero no `company-assets`.

Además, no existe policy Storage `Public can read company assets`, creada por migración 005 y no eliminada explícitamente por 041. Las tres policies Admin activas de escritura sí existen. Esto puede romper lectura pública de logo/activos corporativos. No se corrigió.

### P1 — Migración 036: tablas offline sin policies RLS

Ambas tablas tienen RLS y cero policies. No equivale a ausencia de RLS: el acceso de roles normales queda denegado. Confirmar si el acceso debe permanecer exclusivamente mediado por Edge Function/service role. No se corrigió.

### P2 — Seeds

| Seed/tabla | Resultado | Lectura |
|---|---:|---|
| `company_profile` | 1 fila | Presencia compatible |
| `contact_info` | 1 fila | Presencia compatible |
| `business_hours` | 7 filas | Coincide con seed semanal 003 |
| `catalog_items` | 8 filas | Seed 003 insertaba 6; catálogo modificado/ampliado posteriormente |
| `site_content` | 4 filas | Coincide con páginas `inicio`, `servicios`, `proyectos`, `nosotros` |
| `site_projects` | 8 filas | Datos posteriores; migración 023 inserta contenido comercial |
| `team_members` | 3 filas | Tabla y contenido presentes |
| `features` | 12 filas | Catálogo de permisos presente |
| `financial_settings` | 1 fila | Coincide con bootstrap de migración 009 |
| `job_action_catalog` | 14 filas | Matriz actual presente |
| `operational_roles` | 2 filas | Roles operativos presentes |
| `operational_role_actions` | 15 filas | Matriz dinámica presente |
| `notification_settings` | Tabla ausente | Desviación confirmada de 018 |

Los seis productos/servicios iniciales no se comparan por nombre/precio con el catálogo actual: los datos fueron editados posteriormente. El conteo no prueba que los valores iniciales sigan intactos.

## 4. Policies, grants, triggers, constraints e índices

Se consultaron catálogos `pg_policies`, `information_schema.triggers`, `pg_constraint`, `pg_indexes`, `information_schema.role_table_grants`, `information_schema.role_column_grants` y privilegios de funciones.

Hallazgos:

- Las 40 tablas públicas tienen RLS habilitado.
- 67 policies públicas presentes; 2 tablas offline no tienen policy.
- 69 triggers públicos presentes, incluyendo guardas de workflow, grants operativos, snapshots FX, creación/asignación Engineer y actualización del máximo precio reportado.
- 200 constraints y 92 índices presentes.
- Grants de tabla/columna se encuentran definidos; conteo no demuestra que cada grant coincida con la política prevista.
- RPCs principales revisadas tienen EXECUTE para `authenticated` cuando corresponde. Funciones de tracking mantienen EXECUTE para `anon` y `authenticated`; `notify_whatsapp_webhook()` no se concede a esos roles.
- Policies antiguas con roles `{public}` siguen apareciendo en tablas protegidas; su condición interna limita acceso por rol. Revisar semántica individual antes de cambiar grants o policies.
- `job-attachments` existe como bucket privado y conserva las cuatro policies de acceso autenticado esperadas en 041.
- `company-assets` y su policy de lectura pública faltan.

La comparación de inventario y definiciones de catálogo no sustituye una prueba funcional de cada RPC, ni demuestra que los backfills de cada migración histórica se ejecutaran exactamente una vez.

## 5. Seeds y datos

No se ejecutaron inserts de prueba. Consultas de conteo y lectura solamente. Se verificó presencia de los seeds principales descritos arriba. No se modificó ni normalizó contenido comercial.

## 6. Registros externos, CI y respaldos

### GitHub

- Rama `ui-updates` contiene los SQL `001–056`.
- Commit de migración 018: `18da783f9931c062b2adcefb181cb2096d853130`, fecha `2026-10-21T00:29:05Z`. Acredita versionado, no aplicación en DB.
- Commit inicial de migración 001: `28d136eb596302401231883af9d6796b2ba87c51`, fecha `2026-10-14T18:36:50Z`. Acredita versionado, no aplicación.
- Workflow `facturador-supabase-staging.yml` es `workflow_dispatch` y ejecuta pruebas Android contra staging; no aplica migraciones.
- No se encontraron workflows, scripts ni referencias del repositorio a `pg_dump`, `supabase db dump` o backup automatizado.
- No se encontró evidencia CI/CD de ejecución de `001–050`.

### Logs Supabase

La consulta de retención disponible devolvió registros desde `2026-12-23T23:47:36Z` para pgbouncer y desde `2026-12-24T07:01:44Z` para postgres. No hay logs históricos disponibles en el conector para la ventana octubre–noviembre, cuando se crearon varias migraciones. La búsqueda de eventos de migración dentro de la ventana disponible no devolvió coincidencias.

### Backups

El conector Supabase disponible no expone listado/restauración ni metadata de backups PITR. No se accedió al Dashboard de backups ni a almacenamiento externo. No se puede afirmar existencia, fecha o restaurabilidad de un backup.

## 7. Criterio de cierre y acciones

1. Mantener `schema_migrations` intacta. No inventar versiones/checksums.
2. No reejecutar `001–050`.
3. Investigar restauración de `notification_settings`, bucket `company-assets` y policy de lectura pública. Corregir solo con autorización explícita y migración correctiva nueva.
4. Confirmar diseño RLS de tablas offline; no abrir policies sin decisión de seguridad.
5. Obtener desde Dashboard/CLI evidencia de backups: último backup, PITR disponible, retención y prueba de restauración en entorno aislado.
6. Conservar `001–050` como aplicadas según confirmación del responsable, pero sin trazabilidad individual verificable.
7. Para futuras migraciones, registrar versión, nombre, checksum Git, proyecto, actor, timestamp, resultado y commit.

**Estado de auditoría inicial:** reconciliación de inventario realizada; equivalencia semántica total no certificada. Se identificaron dos desviaciones funcionales de Storage/notificaciones y un punto de seguridad RLS offline. La migración correctiva 057 se añadió a `ui-updates`; su aplicación en staging y la configuración de secretos quedan pendientes.
