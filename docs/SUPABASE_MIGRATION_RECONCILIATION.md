# Reconciliación de migraciones Supabase — staging

**Proyecto:** `tcwmardhrdappdpygyha`  
**Repositorio/ref:** `danielitoCode/solux` / `ui-updates`  
**Corte de auditoría:** 2026-12-24  
**Alcance:** migraciones `001–050`; lectura de esquema, catálogo PostgreSQL, historial Supabase y logs.  
**Impacto:** solo consultas de lectura. No se ejecutó DDL/DML, no se modificaron datos ni historial.

## Conclusión

El usuario confirma que `001–050` fueron aplicadas. El esquema actual contiene objetos representativos de esas migraciones y de las posteriores. Sin embargo, la tabla `supabase_migrations.schema_migrations` contiene únicamente seis registros, correspondientes a `051–056`.

Por tanto:

- `001–050`: **aplicación declarada por el responsable y respaldada parcialmente por estado del esquema; ejecución histórica individual no demostrable con el historial actual**.
- `051–056`: **aplicación registrada formalmente** en `schema_migrations`.
- No volver a ejecutar `001–050`.
- No insertar registros artificiales en `schema_migrations`.
- No declarar equivalencia completa entre SQL histórico y esquema actual solo por existencia de objetos.

## Evidencia directa

### Historial registrado en base de datos

Consulta ejecutada:

```sql
select version, name
from supabase_migrations.schema_migrations
order by version;
```

Resultado:

| Version | Migration |
|---|---|
| 20261223160710 | finance_read_scope_and_currency_summary |
| 20261223161346 | public_view_and_rpc_security_hardening |
| 20261223161411 | public_rls_helper_anon_execution |
| 20261224194108 | engineer_reservation_auto_assignment_054 |
| 20261224194115 | engineer_responsible_reservation_status_rpc_055 |
| 20261224201553 | quotation_pending_confirmed_only_056 |

La tabla incluye columna `statements`; su contenido corresponde a SQL almacenado para esas seis entradas. No existen entradas con versiones asociables a los archivos `001–050`.

### Repositorio

La rama `ui-updates` contiene archivos SQL `001–056`. Los nombres y blobs de `001–050` se verificaron en el árbol GitHub. Esto prueba que el código de migración está versionado, no que cada archivo se ejecutara en staging.

### Estado actual del esquema

Consulta de catálogo PostgreSQL:

| Indicador | Resultado |
|---|---:|
| Tablas públicas base | 40 |
| Tablas con RLS habilitado | 40 |
| Tablas sin RLS | 0 |
| Tablas con RLS forzado | 0 |
| Tablas RLS sin políticas | 2 |

Tablas RLS sin políticas detectadas:

- `offline_installations`
- `offline_installation_proofs`

Objetos representativos existentes:

- Núcleo: `profiles`, `reservations`, `support_tickets`, `ticket_messages`, `catalog_items`, `services`, `projects`.
- Finanzas e inventario: `financial_operations`, `financial_settings`, `inventory_movements`, `employees`, `job_labor`, `job_closeouts`.
- Operación: `reservation_materials`, `reservation_consumable_estimates`, `business_estimate_sync_state`, `offline_installations`, `offline_installation_proofs`, `job_action_catalog`, `job_action_permissions`, `operational_roles`, `operational_role_actions`.
- Encuesta/cotización: `reservation_technical_surveys`, `reservation_quotations`.
- Consumibles: `consumable_products`, `consumable_price_reports`; existe `consumable_products.max_reported_price).
- Auditoría de reserva: existe `reservations.created_by).

Funciones representativas existentes:

- `admin_create_reservation(uuid,text,text,text,text,date,text,text,text)`
- `save_reservation_quotation(uuid,jsonb,boolean,text)`
- `save_reservation_technical_survey(uuid,jsonb)`
- `get_financial_summary_by_currency(timestamptz,timestamptz)`
- `notify_whatsapp_webhook()`

Estos resultados demuestran presencia, no equivalencia de definición, permisos, políticas, triggers, constraints, índices, semillas o efectos de cada migración.

## Matriz de reconciliación 001–050

| Rango | Contenido identificado en archivos | Evidencia de estado actual | Dictamen |
|---|---|---|---|
| 001–007 | Esquema inicial, RLS inicial, seeds, catálogo, perfil empresa, contenido y proyectos del sitio | Tablas base y objetos de presentación presentes | Parcial; validar columnas, políticas y datos seed |
| 008–015 | Consumibles, núcleo financiero, inventario, mano de obra, reportes y cierre | Tablas financieras, inventario, materiales y cierre presentes | Parcial; validar constraints, RPC, triggers y snapshots |
| 016–020 | Integridad del workflow, mensajes internos, webhook WhatsApp, RPC públicas y tracking | Funciones de tracking y webhook presentes; reservas/tickets presentes | Parcial; validar cuerpos, grants y trigger bindings |
| 021–029 | Intención/origen, catálogo, proyectos comerciales, equipo, permisos, descuentos, estado y creación de reservas | Tablas de equipo/permisos y RPC de reserva presentes | Parcial; las RPC actuales pueden haber sido reemplazadas por migraciones posteriores |
| 030–035 | Previsión, concurrencia, asignación, permisos operativos, consumo y snapshot de factura | Tablas de previsión, asignación, materiales y cierre presentes | Parcial; validar semántica y restricciones |
| 036–040 | Instalaciones offline, aislamiento, hardening público, clasificación consumibles y guardas de previsión | Dos tablas offline y funciones de guard existen; las dos tablas offline no tienen políticas RLS | Parcial; requiere revisión de seguridad |
| 041–044 | Permisos operativos, adjuntos privados, permisos persistentes, roles dinámicos y sincronización de email | Tablas/matriz de permisos y roles dinámicos presentes | Parcial; validar Storage policies, triggers y grants |
| 045–050 | Cotizaciones, encuesta técnica, escritura de previsión, snapshots FX, cierre dual, creación Engineer y reportes de precios | Tablas/RPC/campos clave presentes | Parcial; validar definición completa y reglas |

## Logs y trazabilidad histórica

Se consultó el flujo unificado de logs para el intervalo disponible del 2026-12-23 al 2026-12-24 buscando referencias a `migration` y `schema_migrations`. No devolvió eventos coincidentes. Esto no prueba que las migraciones no se ejecutaran: el intervalo consultado no cubre necesariamente fechas anteriores ni garantiza retención de auditoría histórica.

No hay evidencia suficiente para reconstruir actor, timestamp, método de aplicación o checksum histórico de `001–050`.

## Plan seguro para cerrar brecha

1. Mantener `001–050` como **aplicadas según confirmación del responsable, sin registro histórico verificable**.
2. No reejecutar archivos ni editar `schema_migrations` manualmente.
3. Comparar, por migración, definiciones completas de tablas, columnas, tipos, constraints, índices, funciones, triggers, policies, grants, Storage y seeds frente a PostgreSQL actual.
4. Revisar especialmente migraciones con efectos de datos o seguridad; presencia de objetos no acredita backfill, grants ni contenido.
5. Buscar evidencia externa de ejecución (historial del Dashboard/CLI, CI/CD, logs archivados, respaldos o exportaciones contemporáneas). Si no existe, conservar la clasificación anterior como límite de trazabilidad.
6. Registrar desde ahora cada aplicación futura con versión, nombre, checksum Git, proyecto destino, actor, timestamp, resultado y commit asociado.

## Límites

Esta reconciliación no certifica equivalencia SQL completa de `001–050`. Tampoco autoriza cambios de RLS, grants, funciones, Storage ni historial. Las dos tablas offline sin políticas RLS constituyen un hallazgo independiente que requiere evaluación de acceso; no se corrigió en esta auditoría.
