# Reconciliación de migraciones Supabase — staging

**Proyecto:** `tcwmardhrdappdpygyha`  
**Repositorio/ref:** `danielitoCode/solux` / `ui-updates`  
**Corte:** 2026-12-27  
**Alcance:** migraciones `001–058`, catálogo PostgreSQL, RLS, Storage, grants, semillas, historial y evidencia externa.  
**Impacto:** auditoría read-only; staging registra `051–058` con versiones timestamped. `001–050` no tienen historial individual. No se ejecutaron migraciones históricas ni se modificó producción.

## Dictamen

El responsable confirma aplicación de `001–050`. El estado actual contiene la mayoría de objetos representativos, pero hay desviaciones concretas y la ejecución histórica individual no puede demostrarse.

- `001–050`: aplicación declarada; inventario contrastado parcialmente con PostgreSQL; trazabilidad histórica no demostrada.
- `051–058`: ocho entradas presentes en `supabase_migrations.schema_migrations`, con versiones timestamped alineadas ahora con archivos locales.
- `057` y `058`: aplicadas en staging según historial remoto.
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
| 20261224232124 | restore_notification_settings_and_company_assets_057 |
| 20261225000127 | whatsapp_vault_hmac_webhook_058 |

No hay registros para `001–050`. La tabla contiene columna `statements`; las ocho entradas remotas conservan SQL registrado.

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

La migración 018 crea `public.notification_settings`, consultada por la función. La función captura cualquier excepción y devuelve `NEW`; con la tabla ausente, las altas pueden continuar sin notificación y generar warning.

**Corrección preparada en 057:** tabla restaurada con estructura de 018, RLS habilitado, sin policies de acceso directo y privilegios revocados a `PUBLIC`, `anon` y `authenticated`. La función `SECURITY DEFINER` existente conserva lectura mediante su propietario. URL y secreto deben configurarse fuera de GitHub después de aplicar la migración. Prueba: `supabase/tests/notification_and_company_assets_057.sql`. Aplicada en staging; configuración de URL y prueba funcional de webhook pendientes.

### P1 — Migraciones 005 y 041: falta bucket público `company-assets`

`storage.buckets` contiene `job-attachments` (privado, 20 MiB, MIME esperados), pero no `company-assets`.

Además, no existe policy Storage `Public can read company assets`, creada por migración 005 y no eliminada explícitamente por 041.

**Corrección preparada en 057:** bucket público `company-assets`, límite 2 MiB, MIME PNG/JPEG/WebP; lectura pública y escritura/actualización/eliminación solo para Admin activo. La migración no elimina ni sobrescribe objetos existentes. Prueba: `supabase/tests/notification_and_company_assets_057.sql`. Aplicada en staging; prueba de carga/lectura pendiente.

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
- `company-assets` y su policy de lectura pública faltaban en auditoría inicial; corrección definida en 057, pendiente de aplicación.

La comparación de inventario y definiciones de catálogo no sustituye una prueba funcional de cada RPC, ni demuestra que los backfills de cada migración histórica se ejecutaran exactamente una vez.

## 5. Seeds y datos

No se ejecutaron inserts de prueba. Consultas de conteo y lectura solamente. Se verificó presencia de los seeds principales descritos arriba. No se modificó ni normalizó contenido comercial.

## 6. Registros externos, CI y respaldos

### GitHub

- Rama `ui-updates` contiene los SQL `001–057`; la migración 057 y prueba asociada se añadieron en commits separados.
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
3. Ejecutar `supabase/tests/notification_and_company_assets_057.sql`; completar configuración y prueba funcional de notificaciones.
4. Confirmar diseño RLS de tablas offline; no abrir policies sin decisión de seguridad.
5. Obtener desde Dashboard/CLI evidencia de backups: último backup, PITR disponible, retención y prueba de restauración en entorno aislado.
6. Conservar `001–050` como aplicadas según confirmación del responsable, pero sin trazabilidad individual verificable.
7. Para futuras migraciones, registrar versión, nombre, checksum Git, proyecto, actor, timestamp, resultado y commit.

**Estado actual (2026-12-27):** `057` y `058` aparecen aplicadas en staging. `001–050` continúan sin registros. No se ejecutaron migraciones históricas. La conciliación de nombres/versiones sigue pendiente de `supabase migration repair`. La revisión RLS de tablas offline permanece abierta. Equivalencia semántica total de `001–050` no certificada.


## 8. Migración 058 — autenticación segura WhatsApp

**Rama:** `ui-updates`  
**Migración:** `supabase/migrations/058_whatsapp_vault_hmac_webhook.sql`  
**Prueba:** `supabase/tests/whatsapp_vault_hmac_058.sql`

- Sustituye secreto literal anterior del trigger; función lee `NOTIFY_WEBHOOK_SECRET` desde `vault.decrypted_secrets`.
- Elimina columna obsoleta `notification_settings.whatsapp_notify_secret`; Vault queda como única fuente del secreto.
- Mantiene URL configurable en `notification_settings.whatsapp_function_url`; la fila singleton se crea sin URL para evitar valores de entorno dentro del repositorio.
- Firma `timestamp.body` con HMAC-SHA256 usando `extensions.hmac`.
- La petición `pg_net` transporta firma y timestamp, nunca el secreto en cabeceras.
- Actualiza `supabase/functions/notify-whatsapp/index.ts` para validar firma, timestamp con tolerancia de 300 segundos y secreto obligatorio.
- Conserva los tres triggers existentes y `SECURITY DEFINER`; fija `search_path = ''`.
- Fallos de configuración/encolamiento generan WARNING y no bloquean inserciones de negocio.
- La prueba verifica Vault por nombre/presencia sin devolver el secreto, configuración URL, permisos, HMAC conocido, función y triggers.

**Estado staging verificado:** `058` figura en `supabase_migrations.schema_migrations` con versión `20261225000127`. El registro acredita aplicación de migración; no acredita por sí solo que URL, Edge Function y envío real estén operativos.


## 9. Seguridad de la cadena de migraciones y conciliación pendiente

- `supabase/migrations/000_reset.sql` fue retirado de la cadena. Su contenido destructivo queda en `supabase/scripts/local-reset.sql`, destinado exclusivamente a bases locales descartables.
- Los INSERT de desarrollo de `003_seed.sql` se movieron a `supabase/seed.sql`.
- `supabase/migrations/003_seed_moved_to_seed_sql.sql` conserva el slot/versionado `003` como migración vacía; evita volver a ejecutar INSERTs históricos.
- No ejecutar `supabase db push` hasta completar conciliación y revisar el listado local/remoto.
- Historial remoto actual: ocho versiones timestamped: `20261223160710`, `20261223161346`, `20261223161411`, `20261224194108`, `20261224194115`, `20261224201553`, `20261224232124`, `20261225000127`.
- Los archivos locales `051–058` se renombraron para usar exactamente las ocho versiones timestamped ya registradas en staging. Así se preservan filas y SQL histórico de `schema_migrations`; no se revierten ni recrean. Solo falta marcar `001`, `002`, `003`, `004–050` como `applied` mediante `supabase migration repair`, sin ejecutar SQL. Nunca usar INSERT/DELETE manual sobre `schema_migrations`.
- Antes de ejecutar repair: verificar que CLI enlaza exclusivamente con staging `tcwmardhrdappdpygyha`, guardar salida de `supabase migration list --remote` y confirmar respaldo/restauración disponible. Ejecutar repair únicamente para versiones locales `001–050`; después repetir `supabase migration list --remote` y comprobar correspondencia exacta entre `001–050` y ocho timestamps existentes.

## 10. Auditoría SECURITY DEFINER — staging

Consulta de catálogo PostgreSQL realizada el 2026-12-27:

- 67 funciones `SECURITY DEFINER` en `public`.
- 52 fijan `search_path=public`; 8 fijan `search_path=''`; restantes usan rutas explícitas como `pg_catalog`, `extensions`, `storage` o `auth`.
- Ninguna carece de `search_path`.
- `anon` tiene EXECUTE explícito en endpoints públicos de formularios/tracking y helpers RLS. `authenticated` tiene EXECUTE en RPCs operativas.
- Dos funciones conservan EXECUTE para `PUBLIC`: `get_ticket_messages_by_tracking(text)` y `get_reservation_materials_total_by_tracking(text)`. Sus permisos deben reducirse a `anon` y `authenticated` explícitamente, manteniendo contrato público, antes de cerrar auditoría.
- `anon`, `authenticated` y `PUBLIC` no tienen privilegio CREATE sobre schema `public`; reduce riesgo de shadowing pese a `search_path=public`.
- Funciones de negocio sensibles verifican rol/permisos dentro del cuerpo o delegan en `has_job_action_permission`; falta una matriz automatizada que pruebe cada firma con Admin, Engineer, Operator, Sales, anon y usuario sin grants.
- No se revocaron permisos ni se alteraron funciones durante esta auditoría. No modificar funciones trigger en bloque.


## 11. Cierre de conciliación local/staging — 2026-12-27

**Decisión operativa:** no reconstruir ni actualizar `statements` para `001–050`. Las migraciones fueron ejecutadas manualmente y su aplicación fue confirmada por el responsable. No reejecutarlas.

- Historial staging contiene 58 versiones: `001–050` y ocho versiones timestamped correspondientes a `051–058`.
- Versiones y nombres `001–050` coinciden con los archivos locales de `ui-updates`.
- Las cuatro diferencias de nombre de `054–057` fueron corregidas en staging para coincidir con filenames locales.
- Las ocho versiones timestamped `051–058` conservan sus elementos `statements` existentes.
- Las filas `001–050` conservan `statements = '{}'`; no se rellenan porque no se volverán a ejecutar ni se necesita reconstruir ese campo para integrar código.
- Se verificó localmente `supabase migration list --local`: 58 versiones alineadas con el historial remoto.
- No se modificaron archivos SQL, esquema, datos de negocio ni configuración de producción durante esta conciliación.
- El manifiesto `solux_migration_manifest_001_050.json` registra hashes SHA-256, blobs Git, bytes y conteo léxico de sentencias para los 50 archivos originales. Es evidencia de integridad de archivos, no una orden de replay.

**Criterio de integración:** Supabase local y staging se consideran compatibles para continuar integración; diferencias históricas de nombres/metadatos quedan documentadas. No ejecutar `migration repair`, `db push`, SQL histórico ni actualización de `statements` como parte del merge de Git.

Esta sección sustituye instrucciones anteriores de esta auditoría que proponían insertar/reconstruir historial o ejecutar `migration repair`. Las observaciones de auditoría sobre objetos concretos permanecen como evidencia histórica; no implican autorización para alterar esquema durante el merge.
