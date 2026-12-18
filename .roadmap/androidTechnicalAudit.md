# Auditoría técnica Android — Facturador

**Rama:** `ui-updates`  
**HEAD auditado:** `876a4bccc75dbad56940278e78cb0c67ad3d9cb5`  
**Fecha del registro:** 2026-12-16  
**Alcance:** revisión estática de código, configuración, migraciones, tests y flujos Android. Sin cambios funcionales, ejecución local de Gradle ni acceso a Supabase remoto.

## Resultado

Arquitectura y flujos principales trazados. Se confirman bloqueos de datos compartidos, permisos operativos, atribución offline y migraciones. No declarar Fase 1 cerrada hasta completar los puntos pendientes del checklist.

## 1. Arquitectura y dependencias

Módulo Android único: `facturador/app`, Kotlin, Compose, Koin, Room 3, WorkManager y Supabase Kotlin SDK.

| Capa | Ubicación / componentes |
|---|---|
| Entrada y navegación | `MainActivity.kt`, `FacturadorApp.kt`, `infrastructure/ui/navigation/AppNavShell.kt`, `FeatureNavMapping.kt` |
| Auth | `features/auth/data/repository/AuthRepositoryImpl.kt`, `AuthRemoteDataSource.kt`, `AuthViewModel.kt`, casos de uso de sesión/permisos |
| Jobs | `features/reservations/data/repository/ReservationRepositoryImpl.kt`, `ReservationWorkRepositoryImpl.kt`, `BusinessEstimateRepositoryImpl.kt` |
| Dominio | `ReservationAuthorization.kt`, `LaborPricingCalculator.kt`, `ConsumableForecast.kt`, entidades y casos de uso de reservations |
| Datos remotos | `ReservationRemoteDataSource.kt`, `ReservationWorkRemoteDataSource.kt`, `BusinessEstimateRemoteDataSource.kt`, `FinanceRemoteDataSource.kt` |
| Persistencia local | `FacturadorDatabase.kt`, DAOs en `infrastructure/cache`, `PendingMutationDao.kt` |
| Sync | `MutationQueue.kt`, `MutationExecutor.kt`, `SyncWorker.kt`, `SyncScheduler.kt`, `SyncBootstrap.kt` |
| Identidad offline | `OfflineLeaseClient.kt`, `OfflineLeaseStore.kt`, `OfflineInstallationKey.kt` |
| Documentos | `InvoiceSnapshotCache.kt`, `InvoicePdfGenerator.kt`, `InvoiceSnapshotDao` |

Features Android identificadas: auth, catalog, consumables, exchange, finance, inventory, projects y reservations. El ciclo de trabajo principal atraviesa reservations, estimates, consumables, closeout, finance y PDF.

## 2. Supabase: tablas y RPC consumidos por Android

| Área | Tablas / RPC |
|---|---|
| Sesión y permisos | `profiles`, `user_permissions`; no se consulta `job_action_permissions` desde Android |
| Trabajos | `reservations`; `admin_create_reservation`, `admin_update_reservation_status`, `admin_assign_reservation_engineer`, `list_operational_users`, `get_reservation_work_assignments` |
| Asignaciones | `reservation_operators` y eventos consultados por `get_reservation_work_assignments`; `engineer_set_reservation_operator` |
| Consumibles reales | `consumable_products`, `reservation_materials`; `add_reservation_material`; eliminación directa por DELETE |
| Presupuesto | `labor_estimates`, `reservation_consumable_estimates`, `customer_provided_materials`, `business_estimate_sync_state`; `admin_get_business_estimate`, `admin_save_business_estimate_v2` |
| Cierre | `job_labor`, `job_closeouts`; `close_reservation_job`, `cancel_reservation_job` |
| Finanzas | `financial_operations`; `record_customer_payment`, `get_financial_summary` |
| Lease | `offline_installations`, `offline_installation_proofs`; Edge Function `offline-lease` |

La rama contiene migraciones 041/042 con RLS, triggers y grants `jobs.*`. Android sigue usando grants modulares `user_permissions`; la autorización definitiva debe permanecer en RPC/RLS. Los DTO Kotlin están en `features/*/data/dto` y mappers correspondientes.

## 3. Web que comparte datos

- `src/features/reservations/data/datasources/remote/reservation-work-remote-datasource.ts` consume `consumable_products`, `reservation_materials`, `job_labor`, `job_closeouts` y RPC de consumo, cierre y cancelación.
- `src/features/reservations/ui/components/JobCloseoutPanel.svelte` calcula importes de cierre y presenta factura desde esos mismos registros.
- Android y web mutan registros operativos compartidos. No se encontró evidencia suficiente de paridad automatizada de fórmulas Android/web; debe probarse con fixtures comunes.

## 4. Sesión, permisos y caché

### Hallazgos

**P0 — pérdida de datos compartidos.** `UserScopedCacheCleaner.ensureOwner()` purga al cambiar `owner_user_id`: reservas, accesos de trabajo, materiales, finanzas, presupuestos, estados de sync, snapshots e índice de documentos; también borra `filesDir/invoices`. `AuthRepositoryImpl.signOut()` ejecuta `cacheCleaner.clear()`. Esto contradice el modelo aprobado de datos compartidos entre empleados.

**P0 — cambio de cuenta bloqueado por cola global.** `AuthRepositoryImpl.signIn()` y `signOut()` consultan `pendingMutationDao.countAll()`. Una mutación de cualquier actor bloquea login/logout; incluye estados que no son sincronizables automáticamente, como REJECTED o CONFLICT. No implementa retener y pausar cola por actor al cambiar de cuenta.

**P0 — bypass Admin en UI.** `AuthRepositoryImpl.hasFeature()` devuelve `true` para cualquier feature cuando `user.role == ADMIN`. `FeatureNavMapping.kt` usa `FeatureKey.RESERVATIONS` para Jobs. Esto puede mostrar acciones que el backend rechazará; no sustituye autorización backend, pero contradice Admin sin grants operativos.

**P0 — grants `jobs.*` no integrados.** `AuthRemoteDataSource.getUserPermissions()` consulta solo `user_permissions`; `FeatureKey` solo contiene módulos y no acciones `jobs.*`. No hay carga ni UI Android para `job_action_permissions`. La Edge Function `offline-lease` también carga `user_permissions`, no grants `jobs.*`.

**P1 — caché y lectura compartida.** Entidades de reservas/materiales y snapshots incluyen `accessUserId`; DAO consulta por usuario. `ReservationRepositoryImpl.getIncoming()` obtiene `listAll()` remoto, pero cachea por usuario y filtra completados/cancelados de la lista entrante. El modelo local no conserva una caché compartida de equipo.

### Trazado de sesión

- Login: Supabase Auth, perfil activo, `user_permissions`, cache owner y emisión best-effort de lease.
- Restauración: perfil/grants remotos; si falla red, valida lease y restaura snapshot cifrado.
- Renovación: `AuthRepositoryImpl` renueva/emite lease best-effort; refresh de tokens Supabase queda delegado al SDK.
- Logout: bloquea si hay mutaciones, cierra sesión remota, invalida lease/clave y purga cachés.
- Cambio de cuenta: limpia lease si el usuario difiere y cambia propietario de caché; esto purga datos operativos.

## 5. Cola offline y sincronización

### Comportamientos existentes

- `PendingMutationEntity.actorUserId` es obligatorio; índice único por actor + idempotency key.
- `PendingMutationDao.listReady/updateProgress/delete` filtran por actor.
- `MutationQueue` captura actor al encolar, valida lease offline, filtra lote por actor y vuelve a comprobar sesión antes de cada operación.
- `SyncWorker` exige sesión online revalidada, recupera RUNNING del actor y procesa su cola; WorkManager requiere red.
- Estados: PENDING, RUNNING, FAILED, REJECTED y CONFLICT. Lista ready procesa PENDING/FAILED; conflictos y rechazos son terminales.
- `BusinessEstimateRepositoryImpl.enqueuePendingLocalChanges()` recorre presupuestos locales sucios y encola snapshots; exige owner de caché actual.
- La cola ordena por `createdAtMs, id`; claves idempotentes por actor. Estimaciones usan revisión local y versión remota para detectar conflicto.
- `PendingSyncBanner` muestra conteo pendiente y rechazado. `listRejected()` existe, pero banner no expone detalle ni causa de rechazo.

### Hallazgos

**P0 — ventana de carrera de actor.** `MutationQueue.processPending()` verifica actor antes de ejecutar, pero `MutationExecutor.execute(type, payload)` vuelve a leer sesión sin recibir ni comparar `expectedActorUserId`. Existe una ventana TOCTOU entre última comprobación y ejecución.

**P1 — payload incompleto para el contrato previsto.** La fila guarda actor, tipo, payload, clave, estado y timestamps; no guarda target ni entity version como columnas. `reservationId` y revisión de presupuesto van dentro del payload. No hay garantía común de versión para todas las mutaciones.

**P1 — cobertura offline parcial.** `ensureOfflineLeaseScope()` exige `jobs.read.assigned` y solo permite `add_reservation_material` con `materials.update.assigned` o `close_reservation_job` con `jobs.close.assigned`. Presupuesto, creación, cancelación, estado y pagos no pueden encolarse offline. La Edge Function emite scopes legacy por rol, no desde grants `jobs.*`.

**P1 — conflictos/rechazos con UX limitada.** Banner muestra conteos, no causa ni resolución. `CONFLICT` y `REJECTED` no cuentan como pendientes para el Worker. El Worker reintenta hasta cinco intentos; los errores permanentes pasan a REJECTED.

**P1 — cambios locales de presupuesto sin actor persistido.** `business_estimate_sync_state` y líneas locales no tienen actor de edición; `enqueuePendingLocalChanges()` asocia snapshot al actor autenticado en el momento del encolado. El borrado de caché por cambio de cuenta agrava riesgo de pérdida.

## 6. Room y migraciones

- `FacturadorDatabase`: una DB `facturador.db`, versión 15.
- `MIGRATION_14_15`: elimina/recrea `pending_mutations`, elimina/recrea `invoice_snapshots` y purga reservas, materiales, accesos, finanzas, presupuestos y estados locales sin owner verificable.
- `fallbackToDestructiveMigration(dropAllTables = true)` permite borrar todas las tablas ante una ruta de migración no soportada.
- No hay `facturador/app/schemas/` versionado en árbol; no se encontraron tests de migración Room.
- El historial real de instalaciones y despliegue de versión 14/15 no puede determinarse desde el repo. Si migración destructiva ya se ejecutó, datos eliminados no se reconstruyen automáticamente.

## 7. Cálculos, consumo y documentos

- Mano de obra: `LaborPricingCalculator.kt`; tests de límites en `LaborPricingCalculatorTest.kt`.
- Previsión: `ConsumableForecast.kt`; tests de techo, paneles, bases, soldadura y catálogo en `ConsumableForecastCalculatorTest.kt`.
- Presupuesto y consumo real están separados en entidades/DAO/repositorios; presupuesto sincroniza con `admin_save_business_estimate_v2`, consumo real con `add_reservation_material`.
- Cierre y cancelación usan RPC distintos. Cargo final está en `job_closeouts`; pago en `financial_operations` mediante `record_customer_payment`.
- PDF Android: `InvoicePdfGenerator.generate()` exige cierre y `materialsConfirmedAt`; snapshots se guardan por `reservationId + accessUserId`. Tests: `InvoiceSnapshotCacheTest.kt`, `InvoicePdfInstrumentedTest.kt`.
- El PDF se genera localmente y FileProvider entrega URI compartible. El test instrumentado verifica URI/MIME/cabecera; no verifica Android Sharesheet real.
- No se completó trazado integral de reporte parcial ni de todos los callers de calculadoras; quedan abiertos en checklist.

## 8. Tests y CI

- 13 archivos de unit tests Android en `facturador/app/src/test`.
- 2 archivos instrumentados en `facturador/app/src/androidTest`.
- No se encontraron tests de AuthRepository/session switching, MutationQueue/SyncWorker, actor attribution, Room migrations ni matriz de grants `jobs.*`.
- CI Android definido en `.github/workflows/facturador-ci.yml`: `./gradlew :app:testDebugUnitTest --stacktrace` y `./gradlew :app:assembleDebug --stacktrace`.
- Instrumentados: `.github/workflows/facturador-e2e.yml`, ejecución manual en runner self-hosted Android con `./gradlew :app:connectedDebugAndroidTest --stacktrace`.
- HEAD auditado es documentación; run asociado `49884824264` ejecutó workflow web `CI` (Node/npm), no Android. No hay resultado Android atribuible a este HEAD.
- No se ejecutaron comandos Gradle en esta auditoría.

## 9. Riesgos priorizados

| Prioridad | Riesgo | Evidencia | Trabajo requerido |
|---|---|---|---|
| P0 | Borrado de datos de equipo al cambiar cuenta/logout | `UserScopedCacheCleaner.kt`, `AuthRepositoryImpl.kt` | Separar sesión/caché privada de datos compartidos; no purgar registros de equipo |
| P0 | Admin bypass y ausencia de grants `jobs.*` en Android | `AuthRepositoryImpl.kt`, `Permissions.kt`, `AuthRemoteDataSource.kt` | Cargar grants de acción y retirar bypass operativo |
| P0 | Pérdida de cola/snapshots en Room 14→15 y fallback destructivo | `CacheIsolationMigration.kt`, `FacturadorDatabase.kt` | Verificar despliegue real, migraciones soportadas y estrategia de preservación |
| P0 | Carrera de identidad durante sync | `MutationQueue.kt`, `MutationExecutor.kt` | Pasar actor esperado al executor y validar inmediatamente antes de RPC |
| P1 | Lease usa scopes legacy, no grants `jobs.*` | `offline-lease/index.ts`, `OfflineLeaseStore.kt`, `MutationQueue.kt` | Rediseñar claims y validación por acción; alinear offline con policy |
| P1 | Cambio de cuenta bloqueado por cola global | `AuthRepositoryImpl.kt`, `PendingMutationDao.kt` | Retener/pausar cola por actor y permitir cambiar sesión sin ejecutar cola ajena |
| P1 | Caché/estados de presupuesto sin actor | `BusinessEstimateRepositoryImpl.kt`, `BusinessEstimateDao.kt` | Persistir actor original y evitar atribución al usuario que sincroniza |
| P1 | Rechazos/conflictos sin resolución UX completa | `MutationQueue.kt`, `PendingSyncBanner.kt` | Mostrar causa, acción de resolución y estado terminal |
| P1 | Offline solo cubre consumos y cierre | `MutationQueue.kt`, `offline-lease/index.ts` | Definir operaciones offline permitidas y persistencia idempotente |
| P2 | Paridad de cálculos y reportes Android/web sin fixtures comunes | calculadoras Android y componentes web | Compartir casos de prueba y verificar reportes parciales/finales |

## 10. Estado de auditoría

**Completado:** mapa de arquitectura, datasources/RPC principales, repositorios de jobs, sesión y lease, flujo de cola, migración Room 14→15, fórmulas principales, cierre/cargo/pago y PDF final.

**Fase 1 cerrada:** revisión estática ampliada y baseline CI ejecutado en HEAD `876a4bccc75dbad56940278e78cb0c67ad3d9cb5`. La auditoría no corrige riesgos funcionales; los riesgos P0/P1 permanecen como trabajo de fases posteriores.

## 11. Ampliación de auditoría y baseline — HEAD 876a4bc

### Caché y sesión: inventario completo de consumidores

- `AppModule.kt`: única instancia singleton de `UserScopedCacheCleaner`.
- `AuthRepositoryImpl.kt`: `ensureOwner()` durante login, restauración/validación de sesión y revalidación para sync; `clear()` en logout y ante perfil remoto confirmado como inexistente/inactivo.
- `ReservationWorkRepositoryImpl.kt`: `ensureOwner()` desde `currentUserId()`, usado por lecturas/escrituras de materiales, cierre y cancelación.
- `BusinessEstimateRepositoryImpl.kt`: `assertOwner()` antes de leer/actualizar previsiones.
- No se encontraron otros consumidores en el inventario Android de fuentes Kotlin.
- Estado actual: `ensureOwner()` solo persiste `owner_user_id`; `assertOwner()` solo valida ID no vacío; `clear()` elimina metadata SharedPreferences. Ninguno borra Room ni `filesDir/invoices`.
- `UserScopedCacheCleaner.database` está inyectado pero no utilizado. El nombre/clase conserva semántica obsoleta de caché por usuario.
- Riesgo restante: filas operativas siguen conteniendo `accessUserId` en algunos modelos/DAOs; consultas compartidas usan predicados tautológicos para ignorar ese ámbito. Requiere limpieza posterior, no bloquea trazado Phase 1.

### Permisos y shortcuts por rol

- `AuthRepositoryImpl.hasFeature()`: Admin devuelve `true` para cualquier `FeatureKey`, tras validar usuario activo y lease offline. Es bypass de acceso a módulos/navegación, no grant de acción `jobs.*`.
- `AuthRepositoryImpl.hasJobActionPermission()`: no tiene bypass Admin; requiere grant explícito vigente, no revocado, y lease válido cuando la sesión es offline.
- `ConsumableEstimateEditorViewModel`: además del grant, limita edición de previsión/presupuesto a Engineer responsable y estados `PENDING/CONFIRMED`; lectura usa `jobs.read_team`.
- `JobCloseoutViewModel`: cierre exige rol Engineer, grant `jobs.close` y asignación como responsable.
- El bypass modular Admin fue restaurado en commit `2e4fb12`; el test de cierre fue corregido en `876a4bc`. El comportamiento debe quedar explícito en Phase 2: no inferir permiso de acción desde acceso a módulo. Alinear navegación Admin con política aprobada sin debilitar grants de backend.

### Calculadoras: implementación y callers

- `LaborPricingCalculator.calculate()`: único caller productivo encontrado en `LaborEstimateEditorViewModel`; pruebas en `LaborPricingCalculatorTest.kt`. Calcula importes de mano de obra; no define coste interno, que llega como dato independiente.
- `ConsumableForecastCalculator.calculate()`: único caller productivo encontrado en `ConsumableEstimateEditorPanel`; pruebas en `ConsumableForecastCalculatorTest.kt`. Genera previsión, no consumo real ni cargos.
- No se encontraron otros callers productivos Kotlin en el árbol Android del HEAD auditado.
- La paridad Android/web sigue sin fixtures comunes ni verificación automatizada.

### Reportes, factura, almacenamiento y compartir

- No se encontró implementación Android de reporte parcial de consumibles ni generador/flujo equivalente. Requisito Phase 7 permanece sin implementar.
- Factura final: `InvoicePdfGenerator.generate()`, invocado desde `JobCloseoutPanel` y `InvoiceHistoryScreen`.
- Generador exige `preview.closeout` y `materialsConfirmedAt`; usa snapshot de cierre confirmado, consumos confirmados, mano de obra, cargos y materiales aportados por cliente.
- Almacenamiento: `filesDir/invoices/{userId}/Factura_SOLUX_{reservationId}.pdf`; índice/snapshot Room por trabajo y usuario (con lectura de snapshot compartido en DAO).
- Compartir: `FileProvider` + `Intent.ACTION_SEND` + Android Sharesheet. No se encontró etiqueta PDF de “pendiente de sincronización”.
- Si cierre está encolado offline y no hay PDF final previo, `JobCloseoutPanel` bloquea generación/compartición hasta sincronización confirmada. No se genera candidato provisional offline.
- `InvoiceHistoryScreen` consulta cierres remotos confirmados y usa snapshot local como fallback. Test instrumentado comprueba URI/MIME/cabecera; no automatiza interacción real con Sharesheet.

### Inventario Room y baseline

- DB `facturador.db`, schema version 15.
- Cadena registrada en `FacturadorDatabase.create()`: migraciones 3→4, 4→5, 5→6, 6→7, 7→8, 8→9, 9→10, 10→11, 11→12, 12→13, 13→14 y 14→15.
- Definiciones repartidas en `BusinessEstimateMigration.kt` (3→9 y 10→14), `ExchangeMigration.kt` (9→10) y `CacheIsolationMigration.kt` (14→15).
- No existe directorio `facturador/app/schemas/` versionado ni tests Room migration en árbol. No se puede certificar upgrade real de todas las versiones.
- No se ejecutó Gradle localmente. CI del commit auditado: workflow `CI` run 1910 SUCCESS; `Facturador Android CI` run 531 SUCCESS. Job Android `Unit tests + assemble debug`: pasos `Unit tests` y `Assemble debug` completados SUCCESS. Instrumented/E2E no ejecutado.
- Comandos definidos por workflow Android: `./gradlew :app:testDebugUnitTest --stacktrace` y `./gradlew :app:assembleDebug --stacktrace`.

### Cierre de Phase 1

- [x] Consumers de `UserScopedCacheCleaner` inventariados.
- [x] Bypass de módulos y grants por acción diferenciados; shortcuts de rol relevantes registrados.
- [x] Caller productivo de cada calculadora inventariado.
- [x] Reporte parcial y factura final trazados; ausencia de reporte parcial registrada como gap.
- [x] Cadena de migraciones Room inventariada; ausencia de schemas/tests registrada como limitación.
- [x] Baseline Android verificado por CI en HEAD `876a4bc`; E2E/instrumented y upgrade Room siguen pendientes.

**Resultado:** auditoría estática Phase 1 completa. No equivale a validación runtime de Supabase/RLS, migraciones Room ni E2E.
