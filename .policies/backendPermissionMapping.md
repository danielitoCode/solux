# Auditoría de permisos: claves funcionales, grants, RPC y RLS

**Branch auditada:** `ui-updates`  
**HEAD auditado:** `cf550c73ea94d4bb2d3f3922bedbabca64e790f3`  
**Alcance:** migraciones SQL del repositorio y modelos de permisos Android/web. No se consultó el estado remoto desplegado de Supabase.  
**Resultado:** mapeo de implementación existente; no representa una autorización para aplicar cambios SQL.

## 1. Modelo de grants existente

### Identidad y roles

- `profiles.role` usa `user_role = admin | support | sales`.
- Migración `032_work_assignment_roles.sql` añade `profiles.operational_role`, cuyos valores permitidos son `engineer | operator | NULL`. El Administrador operativo se representa mediante `profiles.role = 'admin'`, no mediante un valor propio de `operational_role`.
- `reservation_operators` almacena asignaciones activas e historial de baja; `reservation_assignment_events` conserva actor, destinatario, tipo y fecha.
- No existe una columna/grant por cada clave `jobs.*`.

### Grants por módulo

Migración `025_user_permissions.sql` crea:

- `features(key)`: catálogo de módulos.
- `user_permissions(user_id, feature_key, can_read, can_write, expires_at, revoked_at, granted_by)`.
- Claves registradas: `dashboard`, `reservations`, `support`, `messages`, `catalog`, `consumables`, `inventory`, `finance`, `presentation`, `team`, `projects`, `users`.
- No están registradas las claves funcionales `jobs.read_team`, `jobs.create`, etc.
- `public.has_feature(text,text)` consulta estos grants, pero devuelve `true` para cualquier feature cuando `current_user_role() = 'admin'`. Es un bypass global, no un grant explícito por acción.
- RLS de `user_permissions`: usuario lee sus propios grants; admin lee y gestiona todos. RLS de `features`: staff lee; admin gestiona.

Por tanto, `user_permissions` es autorización de módulos back office, no contrato de autorización granular de trabajos.

## 2. Mapeo de claves funcionales

| Clave funcional | Implementación SQL existente | Grant/rol real | RLS / validación real | Resultado frente a política aprobada |
|---|---|---|---|---|
| `jobs.read_team` | `can_access_reservation_work(uuid)` | No hay grant `jobs.read_team`. Admin global; support/sales sin rol operativo; Engineer/Operator solo asignados. | `Scoped read reservations`; políticas de lectura de materiales, previsiones, cierre, cancelación y mano de obra llaman a `can_access_reservation_work`. | **No cumple.** Ingenieros y Operadores no asignados no pueden leer trabajos. |
| `jobs.create` | `admin_create_reservation(...)` (`029_admin_create_reservation.sql`) | Comprueba `current_user_role() = 'admin'`; EXECUTE para authenticated. | RPC SECURITY DEFINER; no depende de INSERT directo de staff. | Coincide con Admin; no hay grant independiente `jobs.create`. |
| `jobs.assign_engineer` | `admin_assign_reservation_engineer(uuid,uuid)` (`032_work_assignment_roles.sql`) | Comprueba rol global admin; EXECUTE para authenticated. | Actualiza `reservations.assigned_to`, revoca operadores anteriores y registra eventos. | Coincide. |
| `jobs.assign_operators` | `engineer_set_reservation_operator(uuid,uuid,boolean)` | Exige que actor sea Ingeniero asignado al trabajo; EXECUTE para authenticated. | Escribe `reservation_operators` y `reservation_assignment_events`; RLS permite SELECT según `can_access_reservation_work`, sin DML directo. | Coincide. |
| `jobs.labor.write` | `admin_save_business_estimate(...)` y `admin_save_business_estimate_v2(...)` | Solo la rama `is_reservation_engineer` escribe/elimina `labor_estimates`. | RPC SECURITY DEFINER; RLS de tablas de estimación solo lectura asignada. | Coincide para Ingeniero responsable. No existe grant específico de mano de obra. |
| `jobs.budget.write` | `admin_save_business_estimate_v2(...)` llama a `admin_save_business_estimate(...)`. | Sin grant `jobs.budget.write`. Engineer y Operator pasan la comprobación externa; Operator no puede escribir mano de obra, pero sí puede escribir líneas de consumibles estimados. | RPC reemplaza snapshot de previsión y usa control de versión/idempotencia. | **No cumple.** Operador puede modificar previsión de consumibles, prohibido por política. |
| `jobs.forecast.write` | `admin_save_business_estimate_v2(...)` / `admin_save_business_estimate(...)`. | Engineer u Operator asignados. | Las tablas `labor_estimates`, `reservation_consumable_estimates` y `customer_provided_materials` tienen RLS de lectura asignada; escritura se concentra en RPC SECURITY DEFINER. | **No cumple.** Operador puede modificar previsión y materiales de cliente. Debe limitarse a Engineer. |
| `jobs.consumption.write` | `add_reservation_material(...)`; helper `can_edit_reservation_consumables(uuid)`. | Engineer u Operator asignados, trabajo `in_progress`. | RLS INSERT/UPDATE/DELETE de `reservation_materials` usa `can_edit_reservation_consumables`; función limita edición de Operator a cantidades/selección y conserva precio/ajuste/notas de líneas existentes. | **No cumple.** Política aprobada reserva escritura de consumo real al Operador asignado; backend también permite Engineer. |
| `jobs.status.write` | `admin_update_reservation_status(uuid,reservation_status)` en migración 033. | Comprueba `can_manage_reservation_work`, que equivale a Ingeniero responsable. | RLS UPDATE `Assigned engineer update reservations`; trigger `guard_operational_reservation_updates` protege estado/asignación/campos. | Coincide para Ingeniero responsable. Nombre RPC `admin_*` es engañoso; migración 028 anterior era Admin-only, 033 la reemplaza. |
| `jobs.close` | `close_reservation_job(text,uuid,numeric,numeric,text)`. | Comprueba `can_manage_reservation_work`, Ingeniero responsable. EXECUTE para authenticated. | SECURITY DEFINER; exige `in_progress`, genera cargo y cierre, marca completed. | Coincide. No existe grant específico de cierre. |
| `jobs.admin_correction` | No se encontró RPC/grant específico. | Ninguno explícito. | No existe política específica de corrección administrativa operativa. | Sin implementar; mantener denegado por defecto. |

## 3. Helpers y políticas RLS efectivos

### Helpers de asignación — migración 032

- `current_operational_role()`: obtiene rol operativo de perfil activo.
- `is_reservation_engineer(id)`: true solo para `reservations.assigned_to = auth.uid()` y perfil activo `engineer`.
- `is_reservation_operator(id)`: true solo con asignación activa en `reservation_operators` y perfil activo `operator`.
- `can_access_reservation_work(id)`: true para rol global admin, support/sales sin rol operativo, Ingeniero responsable u Operador asignado.
- `can_manage_reservation_work(id)`: solo Ingeniero responsable.
- `can_edit_reservation_consumables(id)`: Ingeniero responsable u Operador asignado, solo si trabajo está `in_progress`.

Estas funciones tienen EXECUTE concedido a `authenticated`; la autorización efectiva reside en las condiciones internas y RLS.

### Políticas principales — migración 033

- `reservations`: SELECT `Scoped read reservations` usa `can_access_reservation_work(id)`; UPDATE `Assigned engineer update reservations` usa `is_reservation_engineer(id)`.
- `reservation_materials`: SELECT usa `can_access_reservation_work`; INSERT/UPDATE/DELETE usan `can_edit_reservation_consumables`. Se revoca INSERT/UPDATE directo a authenticated y se concede SELECT/DELETE; inserción vía RPC.
- `labor_estimates`, `reservation_consumable_estimates`, `customer_provided_materials`, `business_estimate_sync_state`: SELECT solo usuarios que pasan `can_access_reservation_work`.
- `job_closeouts`, `job_cancellations`, `job_labor`: lectura asignada mediante `can_access_reservation_work`.
- `financial_operations`: lectura vinculada a trabajo usa `can_access_reservation_work`; operaciones sin `reservation_id` quedan para admin y back office support/sales sin rol operativo.
- Asignaciones: tablas `reservation_operators` y `reservation_assignment_events` revocan DML directo; authenticated recibe SELECT y los RPC realizan mutaciones.

### RPC relevantes y EXECUTE

Migración 032 concede EXECUTE a authenticated para:
`current_operational_role`, `is_reservation_engineer`, `is_reservation_operator`, `can_access_reservation_work`, `can_manage_reservation_work`, `can_edit_reservation_consumables`, `admin_assign_reservation_engineer`, `engineer_set_reservation_operator`, `list_operational_users`, `get_reservation_work_assignments`.

Migración 033 revoca PUBLIC/anon y concede EXECUTE a authenticated para:
- `admin_update_reservation_status`
- `add_reservation_material`
- `close_reservation_job`
- `cancel_reservation_job`
- `admin_get_business_estimate`
- `admin_save_business_estimate_v2`

Migración 029 concede EXECUTE a authenticated para `admin_create_reservation`. El permiso EXECUTE no concede por sí solo autorización: cada RPC aplica validaciones internas.

## 4. Desalineaciones que bloquean aprobación

1. **Lectura compartida:** migración 032/033 mantiene lectura por asignación. Debe cambiarse a lectura de equipo para los roles operativos activos, también en todas las tablas hijas y datos financieros asociados. No basta con cambiar RLS de `reservations`.
2. **Admin sin bypass operativo:** `has_feature()` en 025 devuelve true para admin en todos los módulos. Android `AuthRepositoryImpl.hasFeature()` también devuelve true para `UserRole.ADMIN`. Ambos bypass deben separarse de permisos administrativos y grants operativos.
3. **Grants granulares:** `user_permissions` contiene módulos, no claves `jobs.*`. Debe añadirse catálogo y grants por acción (o una tabla de capacidades equivalente), con expiración/revocación y actor que concede. No reutilizar `reservations.can_write` como autorización total.
4. **Previsión:** `admin_save_business_estimate_v2` permite que Operator actualice líneas de previsión/materiales cliente. Bloquear Operator completamente en esa RPC y en la función interna de guardado.
5. **Consumo real:** `can_edit_reservation_consumables` y `add_reservation_material` permiten Ingeniero y Operador. Política aprobada exige Operator asignado; retirar permiso al Ingeniero salvo que se apruebe explícitamente excepción.
6. **Admin y lectura:** Admin debe conservar lectura global y asignación/creación administrativa, sin heredar cambios operativos de estado, previsión, mano de obra, consumos o cierre.
7. **Support/sales:** conservar lectura administrativa global en los módulos administrativos existentes; no confundirla con pertenencia al equipo operativo ni habilitar mutaciones operativas.
8. **Cobertura de datos:** revisar RLS de cada tabla hija, adjuntos/storage y vistas/RPC SECURITY DEFINER. La auditoría de migraciones no demuestra que Storage buckets o despliegue remoto tengan políticas equivalentes.
9. **Android/web:** Android enumera las mismas claves de módulo que web, no las claves `jobs.*`. La comprobación de UI no sustituye la autorización SQL.

## 5. Diseño objetivo de autorización

Las claves `jobs.*` documentan capacidades de dominio, no roles. Resolver cada llamada en backend con:
- identidad activa `auth.uid()`;
- rol global y rol operativo separados;
- grant vigente para la acción;
- contexto de trabajo (Ingeniero responsable u Operador asignado);
- estado del trabajo;
- actor auditado.

Matriz objetivo:
- Admin: `jobs.read_team`, `jobs.create`, `jobs.assign_engineer`; no grants operativos por defecto.
- Engineer: `jobs.read_team`; `jobs.assign_operators`, `jobs.labor.write`, `jobs.budget.write`, `jobs.forecast.write`, `jobs.status.write`, `jobs.close` solo en trabajos propios.
- Operator: `jobs.read_team`, `jobs.consumption.write` solo en trabajos asignados y en estado `in_progress`.
- support/sales: lectura administrativa global según sus módulos; sin grants `jobs.*` de escritura.

La existencia de un grant no omite comprobaciones contextuales. No se debe dar `jobs.*` a un rol solo por el nombre del rol.

## 6. Limitaciones de la auditoría

- Fuentes inspeccionadas: migraciones 001, 002, 025, 028, 029, 032, 033 y 038; modelos de permisos Android/web y repositorio Android de autenticación.
- No se consultó la base Supabase desplegada ni su catálogo real de policies/grants/functions.
- No se inspeccionó exhaustivamente cada bucket Storage, vista, función SQL ni todos los consumidores web/Android.
- No se aplicó migración ni se cambió autorización ejecutable.
- No se ejecutaron tests SQL/RLS ni pruebas de integración.

## 7. Auditoría complementaria: Storage, vistas, RPC y Edge Functions

**HEAD revisado:** `5fbba81d64458114ea34249a51b884b995980be5`  
**Archivos:** migraciones SQL 001–040 presentes en el árbol; Edge Functions `admin-create-user`, `offline-lease`, `notify-whatsapp`. Revisión estática del repositorio; no se inspeccionó catálogo remoto de Supabase.

### Hallazgos críticos

1. **Storage `company-assets` — escritura demasiado amplia.** Migración 005 crea bucket público y policies que permiten INSERT/UPDATE/DELETE a cualquier rol `authenticated`, sin comprobar `profiles.is_active` ni rol Admin. La lectura pública parece intencional para logos/activos públicos. Restringir escritura y borrado a Admin activo; revisar ownership, rutas y política de reemplazo. No ampliar este bucket a adjuntos privados de trabajos.
2. **Storage de adjuntos operativos — sin implementación declarada.** No se encontraron buckets ni policies para adjuntos de trabajos en migraciones 001–040. La matriz aprobada exige lectura de equipo; todavía no hay diseño de bucket privado, paths por trabajo ni RPC/policy para descarga/subida. No asumir que los adjuntos ya están cubiertos.
3. **`notify-whatsapp` — autorización fail-open.** Si `NOTIFY_WEBHOOK_SECRET` no está configurado, `isAuthorized()` devuelve `true`. La función acepta payload manual `custom` y puede enviar mensajes arbitrarios; CORS es `*`. Hacer secreto obligatorio para webhooks, fallar cerrado si falta, separar payload manual con JWT/rol Admin y limitar tipos/campos. Revisar exposición de PII a CallMeBot y minimización de payload.
4. **RPC pública de tracking.** `get_reservation_by_tracking`, `get_ticket_by_tracking`, `get_ticket_messages_by_tracking` son SECURITY DEFINER y EXECUTE para anon. Migración 038 redacta columnas privadas de reserva/ticket y materiales, pero no reemplaza `get_ticket_messages_by_tracking`. Esta última filtra `is_internal = false`, pero devuelve composite completo `ticket_messages`; revisar columnas actuales/futuras, limitar proyección explícita y añadir rate limiting. El tracking code se reforzó a 128 bits en migración 038.
5. **`public_catalog` — vista pública con bypass potencial de RLS.** Única vista SQL encontrada. `security_barrier=true` no equivale a `security_invoker=true`; una vista estándar puede evaluar como owner y saltar RLS de tabla base. La proyección actual solo expone columnas públicas explícitas y filtra productos activos disponibles, por lo que no se observó fuga directa de costes internos. Preferir `security_invoker=true` si versión PostgreSQL lo soporta y probar anon/authenticated.
6. **`offline-lease` — scopes desalineados.** Los claims usan `jobs.read.assigned`, aunque política aprobada exige lectura global de equipo. Ingeniero recibe `labor.update.assigned`; Operador recibe `materials.update.assigned`. Revisar claims, versionado y validación server-side al sincronizar. La duración máxima es 7 días; cambios/revocaciones de permisos no invalidan por sí solos un lease ya emitido.
7. **RPC `accrue_job_labor`.** Permite Admin y Sales sin rol operativo para insertar costes `job_labor` ligados a trabajo. La matriz aprobada define back office sin mutaciones operativas por defecto. Aclarar si nómina/coste de empleado es acción financiera administrativa separada; si no, restringir y auditar.
8. **RPC financieras separadas del ciclo operativo.** `receive_catalog_purchase`, `record_catalog_sale`, `record_operating_expense`, `accrue_job_labor`, `pay_employee`, `record_customer_payment` y `get_financial_summary` aplican checks propios de rol. No deben heredarse ni cambiarse automáticamente al corregir `jobs.*`; definir permisos de módulos financieros/inventario por separado. `record_customer_payment` permite Admin/Sales; es mutación financiera, no cambio de estado operativo.
9. **Creación pública.** `create_reservation`, `create_support_ticket`, `create_contact_message` y `create_ticket_message_by_tracking` son SECURITY DEFINER con EXECUTE anon/authenticated. Son superficies públicas deliberadas; añadir validación de payload, límites antiabuso y rate limiting. No convertirlas en permisos internos de trabajos.
10. **Aprovisionamiento.** `admin-create-user` valida JWT y perfil Admin activo antes de usar service role. Acepta `operationalRole` para perfiles support/sales, coherente con separar rol global y operativo; validar explícitamente combinaciones permitidas y grants. `handle_new_user` en 038 elimina asignación de rol desde metadata no confiable.
11. **Notificaciones DB.** `notify_whatsapp_webhook()` usa SECURITY DEFINER y secreto guardado en `notification_settings`; la policy de migración 033 restringe configuración a Admin. La función captura errores y no bloquea INSERT. Mantener URL/secret fuera del repositorio y validar dominio de destino para evitar SSRF por configuración comprometida.

### Inventario SQL observado

- Vistas: `public.public_catalog`.
- RPC de trabajos: `admin_create_reservation`, `admin_assign_reservation_engineer`, `engineer_set_reservation_operator`, `admin_update_reservation_status`, `add_reservation_material`, `close_reservation_job`, `cancel_reservation_job`, `admin_get_business_estimate`, `admin_save_business_estimate`, `admin_save_business_estimate_v2`, `get_reservation_work_assignments`, `list_operational_users`.
- RPC financieras/inventario: `receive_catalog_purchase`, `record_catalog_sale`, `record_operating_expense`, `accrue_job_labor`, `pay_employee`, `record_customer_payment`, `get_financial_summary`.
- RPC públicas: tracking de reservas/tickets/mensajes, creación de reserva/ticket/contacto y respuesta por tracking.
- No se encontraron otras vistas/materialized views ni bucket de adjuntos de trabajos en migraciones inspeccionadas.

### Consecuencia para migración correctiva

La migración de permisos de trabajos debe incluir policies de lectura compartida para todas las tablas hijas, pero no debe modificar automáticamente Storage público, finanzas, RPC públicas ni funciones de notificación. Resolver primero el bucket privado de adjuntos y el fail-open de WhatsApp como correcciones de seguridad separadas. No se consultó Supabase remoto, no se aplicó SQL y no se ejecutaron tests.

## 8. Correcciones aplicadas en `ui-updates`

**Commits:** Edge Function `970ca1d184a09805ee2576e7cb5a5b0b86c74714`; migración `041_operational_permissions_and_private_attachments.sql` `45c311851e89118e6b914cafa60f40e3c10e457e`.

### `notify-whatsapp`

- Secreto `NOTIFY_WEBHOOK_SECRET` obligatorio; ausencia o discrepancia rechaza la petición.
- Solo acepta INSERT de `reservations`, `support_tickets`, `contact_messages` y `catalog_items`; eliminado payload manual `custom`.
- Eliminado CORS abierto y respuestas con detalles internos del proveedor.
- Mensajes reducidos a campos operativos mínimos; campos limitados y timeout de 10 s.
- Despliegue sigue requiriendo `--no-verify-jwt` porque autenticación usa secreto de webhook. Configurar el mismo secreto en Edge Function y `notification_settings.whatsapp_notify_secret`. Sin ambos valores, notificaciones fallan cerradas.

### Storage y RLS de trabajos — migración 041

- `company-assets` conserva lectura pública; INSERT/UPDATE/DELETE limitados a perfil Admin activo.
- Nuevo bucket privado `job-attachments`, límite 20 MiB, MIME allowlist JPEG/PNG/WebP/PDF.
- Contrato de path: `jobs/<reservation-uuid>/<file-uuid>.<ext>`.
- SELECT de adjuntos para cualquier miembro activo con lectura de equipo; INSERT/UPDATE/DELETE para Ingeniero responsable u Operador asignado. Descargas deben usar sesión autenticada o signed URL de corta duración; nunca URL pública.
- `can_access_reservation_work` cambia a lectura team-wide para miembros activos.
- `can_edit_reservation_consumables` y policies de `reservation_materials` limitan consumo real a Operador asignado y trabajo `in_progress`.

### Límites pendientes

- Migración 042 añade catálogo y grants persistentes jobs.*, enforcement SQL por triggers y RPC administrativa para conceder/revocar. Sigue pendiente validar ejecución en Supabase remoto y adaptar UI para administrar grants.
- No se modificó cliente Android/web para subir/descargar usando el nuevo path/bucket.
- No se desplegó Edge Function ni se aplicó migración a Supabase remoto.
- No se ejecutaron tests SQL, RLS, Storage ni integración. Revisar especialmente compatibilidad de policies heredadas y flujo de subida antes de producción.

## 9. Grants persistentes por acción — migración 042

**Archivo:** supabase/migrations/042_persistent_job_action_permissions.sql  
**Edge Function:** supabase/functions/admin-create-user/index.ts

### Modelo de datos

- job_action_catalog: catálogo de acciones y roles globales/operativos autorizados.
- job_action_permissions: grants por usuario y acción; actor que concede, fecha, motivo, expiración, actor/fecha/motivo de revocación.
- Índice único parcial impide más de un grant activo por usuario/acción.
- RLS permite leer grants propios y a Admin activo consultar todos. DML directo denegado.
- admin_grant_job_action(user_id, action_key, expires_at, reason): solo Admin activo; valida compatibilidad de rol y registra nuevo grant.
- admin_revoke_job_action(grant_id, reason): solo Admin activo; revoca sin borrar historial.
- has_job_action_permission(action_key, reservation_id): valida perfil activo, grant vigente, rol permitido y, cuando aplica, asignación al trabajo y estado.

### Matriz inicial provisionada

| Perfil | Grants iniciales |
|---|---|
| Admin | jobs.read_team, jobs.create, jobs.assign_engineer |
| Engineer | jobs.read_team, jobs.assign_operators, jobs.labor.write, jobs.budget.write, jobs.forecast.write, jobs.status.write, jobs.close, jobs.cancel, jobs.attachments.write |
| Operator | jobs.read_team, jobs.consumption.write, jobs.attachments.write |
| Support/Sales sin rol operativo | jobs.read_team |

Los grants iniciales se insertan para perfiles activos existentes. admin-create-user asigna la matriz por defecto al crear usuarios nuevos; acepta jobPermissions para grants explícitos/limitados. Perfil inactivo no puede ejercer permisos; al desactivar o cambiar rol se revocan grants incompatibles y no se restauran automáticamente.

### Enforcement SQL

- Trigger central valida INSERT de reservations (jobs.create), cambio de responsable (jobs.assign_engineer) y cambios de estado (jobs.status.write, jobs.close o jobs.cancel). Los estados terminales exigen además su fila job_closeouts/job_cancellations dentro de la misma transacción.
- RPC admin_create_reservation, admin_assign_reservation_engineer, engineer_set_reservation_operator y admin_update_reservation_status validan grants al entrar, incluidos reintentos idempotentes.
- reservation_operators y reservation_assignment_events: jobs.assign_operators o jobs.assign_engineer según actor/evento.
- reservation_materials: jobs.consumption.write, además de Operador asignado y estado in_progress.
- labor_estimates: jobs.labor.write y jobs.budget.write.
- reservation_consumable_estimates, customer_provided_materials y business_estimate_sync_state: jobs.forecast.write y jobs.budget.write.
- job_closeouts y job_cancellations: jobs.close y jobs.cancel.
- Storage job-attachments: escritura exige jobs.attachments.write y asignación; lectura exige jobs.read_team.
- Se conserva entrada pública de reservas por RPC anon: INSERT con auth.uid() IS NULL no se trata como creación operativa autenticada. admin_create_reservation autenticado sí requiere grant.

### Límites y validación pendiente

- jobs.admin_correction no está en catálogo; denegado por defecto.
- Administración de grants está restringida a perfil Admin activo, separada de grants operativos.
- has_feature() y shortcut Admin de Android no sustituyen ni conceden grants jobs.*; UI todavía debe consumir la nueva API para mostrar controles coherentes.
- No se aplicó migración a Supabase remoto ni se desplegó Edge Function.
- No se ejecutaron tests SQL/RLS/Storage ni tests de Edge Function. Validar: roles y grants expirados/revocados; reasignación de Ingeniero; cambios de rol/desactivación; mutaciones vía RPC SECURITY DEFINER; entrada pública; sincronización offline con revocación; subida/descarga de adjuntos.
- Commits de implementación: migración inicial `033a43c41a9997f628f9a960a3261f3e995d069f`; enforcement y lifecycle `20da252b6be89b2e39ae1a960cd417599c4992f7`, `2c04ffc8394ae2576774d7d5be60e43de37ead83`, `fadf53821b3b3137dde1876b7ad005a29b10d7be`, `2d1773b151ecaf47b6db404dcc129888bafb4cee`, `996bd7fea39abaed98f16bedf314a03e39d5b30a`, `dd944a9f983eca2d9bf716e6d5c0fa8f90adcd76`; provisioning `cf6053cbe35a5414fa1af472692b0c1b13f1537f`.

## 10. Requisito aprobado: cotización prevista

Este apartado complementa la auditoría anterior. Especifica el objetivo funcional aprobado; **no afirma que las RPC, grants, UI o migraciones ya implementen cotización**.

- Admin e Ingeniero responsable pueden generar, modificar y compartir cotizaciones previstas sin aprobación previa.
- Operador no puede crear ni modificar previsión ni cotización.
- Añadir al catálogo de acciones `jobs.quotation.write` y `jobs.quotation.share`, permitidas a Admin e Ingeniero. Validar Ingeniero responsable para operaciones ligadas a reserva. La matriz inicial de grants y el aprovisionamiento de usuarios deben incluir ambas acciones para esos perfiles.
- La cotización se asocia a `reservation_id`, no a una entidad `jobs` independiente. La reserva permanece `pending` mientras se prepara y comparte cotización y se espera decisión del cliente.
- PDF con consumibles previstos, cantidades, precios unitarios y subtotales por producto; mano de obra estimada; coste total previsto y precio preliminar al cliente. Desglose detallado de materiales y mano de obra opcional según solicitud del cliente; importe total siempre visible.
- Advertencia obligatoria: estimación no definitiva; importes, cantidades y alcance pueden variar por demanda/consumo real, comportamiento de materiales, montaje, condiciones detectadas y exigencias técnicas.
- Compartir desde Android mediante destinos disponibles: email, WhatsApp, Messenger y Telegram. La disponibilidad del destino depende del dispositivo. No afirmar envío completado sin confirmación del mecanismo de compartir/envío.
- Registrar autor, fecha y destinatario/destino cuando esté disponible.
- Cada modificación reemplaza cotización vigente. No conservar documentos ni snapshots de versiones anteriores. No confundir esta regla con historial de consumo real, cierre, cargos o facturas, que mantienen sus reglas propias.
- La previsión/cotización no registra consumo ni crea cargo final. Consumo real y mano de obra real permanecen separados.

### Trabajo técnico pendiente

1. Revisar modelo existente de business estimates y definir si las tablas actuales permiten persistir cotización y metadatos de compartición sin mezclar datos estimados con reales.
2. Diseñar persistencia de una sola cotización vigente por reserva, sustitución atómica y eliminación/invalidación del documento anterior, sin perder datos fuente de previsión.
3. Implementar grants `jobs.quotation.write` y `jobs.quotation.share` para Admin e Ingeniero responsable, incluidos provisioning, enforcement SQL/RPC, Android y web. No concederlos a Operator.
4. Implementar generación PDF y compartir por Android Sharesheet con los destinos compatibles. Verificar si email/WhatsApp/Messenger/Telegram requieren integraciones externas para envío directo; Sharesheet no equivale a API de envío integrada.
5. Añadir pruebas de autorización, sustitución de cotización, conservación de previsión/consumo real, offline/sync e idempotencia.
6. No aplicar cambios de Supabase ni desplegar hasta autorización y validación específica.
