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
