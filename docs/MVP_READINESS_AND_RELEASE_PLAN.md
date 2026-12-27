# Cierre técnico y criterios de MVP — SOLUX

**Fecha de auditoría:** 2026-12-23  
**Rama auditada:** ui-updates  
**Base:** master  
**Entorno Supabase:** staging tcwmardhrdappdpygyha  
**Decisión:** MVP funcionalmente cercano; no declarar listo para producción hasta superar puertas de aceptación.

## 1. Resumen ejecutivo

SOLUX dispone de sitio público, backoffice, app Android de campo y backend Supabase. El alcance funcional cubre captación, reservas, trabajos, permisos, previsiones, cotizaciones, consumibles, cierres, facturación y finanzas.

La disponibilidad de la página pública no demuestra disponibilidad integral del producto. La home de Render responde y expone navegación pública. No se ejecutó prueba sintética de extremo a extremo de formularios, tracking, backoffice, WhatsApp ni Android.

La rama ui-updates concentra 1.255 commits, 424 archivos y aproximadamente 43.359 adiciones frente a master. PR #16 no debe fusionarse como una sola entrega. PR #17 depende de ui-updates, está en draft y no es mergeable.

### Estado por dimensión

| Dimensión | Estado | Evidencia / brecha |
|---|---|---|
| Web pública | Disponible parcialmente verificada | Home Render responde; falta recorrido sintético de formularios y tracking. |
| Backoffice | Implementación amplia, aceptación pendiente | Falta matriz E2E completa por rol y módulo. |
| Android | Implementación amplia, aceptación pendiente | CI unitario/assemble existe; falta aceptación física y recorrido offline integral. |
| Backend | Staging actualizado parcialmente | Migraciones financieras 051 y endurecimiento 052/053 aplicados y comprobados. |
| Seguridad | Mejorada, no cerrada | Quedan secreto WhatsApp, leaked password protection y revisión RPC/Storage. |
| Paridad web/Android | Parcial | Requiere escenarios equivalentes de previsión, cotización, consumo, cierre y moneda. |
| Documentación | Inconsistente | Estados históricos de migraciones y auditorías contradicen trabajo posterior. |
| Release | Bloqueado | PR #16 excesivo; PR #17 dependiente y sin aceptación completa. |

## 2. Alcance funcional mínimo del MVP

El MVP debe completar un ciclo de trabajo real sin exigir módulos secundarios ni automatizaciones no esenciales.

### Flujo cliente
1. Consultar servicios y catálogo público.
2. Enviar contacto o solicitud de reserva sin crear cuenta.
3. Recibir código de seguimiento.
4. Consultar estado mediante código sin exponer datos privados.

### Flujo administrativo
1. Staff inicia sesión.
2. Admin consulta reservas y trabajos, administra usuarios y grants.
3. Admin asigna Ingeniero; no altera operaciones técnicas ni financieras sin grant explícito.
4. Support/Sales conservan lectura administrativa definida, sin permisos operativos implícitos.

### Flujo de campo
1. Ingeniero consulta trabajos de equipo y opera solo trabajos asignados.
2. Durante la visita, el Ingeniero crea la reserva desde Android; nace en `pending` y queda asignada automáticamente al Ingeniero autenticado que la creó (`assigned_to = auth.uid()`). El cliente no inicia una solicitud Android.
3. Ingeniero registra levantamiento y previsión en cualquier momento permitido, sin cambiar estado.
4. Admin/Ingeniero crean, sustituyen y comparten cotización preliminar sin aprobación adicional.
5. Ingeniero asigna Operadores.
6. Operador registra consumos reales solo en trabajo asignado y estado in_progress.
7. Ingeniero valida precios reales, mano de obra y cierre.
8. Cierre confirmado genera factura final. Pago recibido permanece separado del cargo.
9. completed y cancelled son terminales.

### Contrato financiero mínimo
- Consumibles y reportes de mercado en CUP.
- Mano de obra y factores definidos en USD.
- Previsión y cotización conservan snapshot cambiario propio.
- Cierre conserva snapshot independiente, inmutable y vigente al cierre.
- Mostrar importes de origen y equivalencias; nunca sumar CUP y USD sin conversión explícita.
- Previsión no es precio final, deuda, factura ni compromiso de cobro.
- Consumo real no hereda automáticamente máximo histórico de reportes.
- Precio real de cierre debe ser explícito y persistido.

### Offline mínimo
- Crear/editar datos permitidos localmente.
- Mantener cola idempotente, actor, trabajo, orden y versión.
- Mostrar estado local pendiente frente a confirmación remota.
- Revalidar rol, asignación, estado y grants al sincronizar.
- No duplicar reservas, consumos, cargos ni cierres.
- No presentar cierre pendiente como factura confirmada.

## 3. Puertas de aceptación para declarar MVP

Ningún módulo se declara listo por existir en código. Requiere evidencia reproducible.

### P0 — Bloqueantes de release

**Reglas y autorización**
- Migración forward-only 054 implementada en `ui-updates`: `admin_create_reservation` asigna `auth.uid()` cuando actor tiene rol operativo Engineer; Admin conserva `assigned_to = null`. Añade `created_by` inmutable, validación de actor/rol en INSERT y replay atómico por UUID.
- Replay exige mismo actor y payload. Actor distinto produce `reservation_actor_conflict`; payload distinto produce `reservation_id_conflict`; registros legacy sin autor demostrable producen `reservation_creator_unverifiable`. Replay no sobrescribe estado ni asignación posteriores.
- Migración 054 y pruebas SQL versionadas; aplicación en staging y ejecución de pruebas siguen pendientes. Validar Engineer online/offline, Admin, Operator, spoofing de asignación, replay mismo/otro actor, payload divergente y recuperación de registros legacy.

**Backend y seguridad**
- Aplicar y verificar historial completo de migraciones requerido por release; comparar archivos versionados con historial staging.
- Confirmar RLS en todas las tablas expuestas, tablas hijas, Storage y vistas.
- Auditar cada SECURITY DEFINER por autorización, search_path, privilegios y exposición anon/authenticated. No revocar en bloque endpoints públicos necesarios.
- Rotar secreto WhatsApp hardcodeado; guardar secreto solo en Supabase secrets/configuración protegida. Hacer que Edge Function y trigger fallen cerrados si falta.
- Activar leaked password protection.
- Verificar que ningún cliente contiene service_role ni secretos de servidor.
- Verificar backups, retención, recuperación y acceso a logs antes de producción.
- Revisar public_catalog con productos públicos reales; staging actual no contiene filas públicas, por lo que conteo 0 no prueba el contenido.
- Validar endpoints públicos contra abuso: rate limit, payload, enumeración de tracking y exposición de PII.

**Reglas y autorización**
- Ejecutar matriz completa Admin, Engineer responsable, Engineer no responsable, Operator asignado, Operator no asignado, Support, Sales y anon.
- Verificar grants expirados/revocados, usuario inactivo, cambio de rol, reasignación y trabajo terminal.
- Confirmar que UI y backend coinciden; la UI no sustituye RLS/RPC.
- Probar reserva pública y Android con el mismo ciclo operativo después de su creación. Android debe asignar automáticamente al Ingeniero creador; la reserva pública conserva su flujo de asignación administrativa.
- Confirmar que Admin no recibe mutaciones operativas implícitas.
- Verificar creación Android por Engineer: `pending`, `assigned_to = auth.uid()`, acceso operativo inmediato y persistencia tras replay offline. La creación por Admin no debe autoasignar ni conceder permisos operativos.
- Confirmar que Operator no modifica precios, mano de obra, previsión, cotización, estado ni cierre.

**Ciclo operativo y financiero**
- Probar flujo completo desde solicitud hasta factura y pago separado.
- Probar levantamiento y previsión parcial/completa en pending sin cambio de estado.
- Probar sustitución de única cotización activa; sin versionado de cotizaciones sustituidas.
- Probar consumo CUP, precio real, mano de obra USD, conversión, redondeo y snapshot.
- Probar cierre con tasa válida, antigua, futura, ausente y error HTTP.
- Comparar mismos datos en Android y Svelte; resultado debe ser idéntico.
- Probar cierre histórico sin snapshot sin inventar equivalencias.
- Probar offline/replay, idempotencia, pérdida de red, 401/403, revocación de grants y conflictos.

**Build y pruebas**
- Web: npm run check, npm run test, npm run build.
- Android: ./gradlew :app:testDebugUnitTest :app:assembleDebug.
- Instrumented tests en dispositivo/emulador.
- Pruebas Supabase staging con usuarios y fixtures dedicados.
- CI obligatorio para cada PR; ningún check pendiente o saltado puede interpretarse como aprobado.
- Resolver warnings nuevos; documentar los preexistentes aceptados.

### P1 — Usabilidad y operación

- Validar web en móvil, tablet y escritorio; formularios, tablas, diálogos, filtros y navegación.
- Validar Android en teléfono real (incluido Samsung S24 FE) y ventana expandida/tablet.
- Revisar teclado, foco, scroll, accesibilidad, contraste, estados vacíos, errores, carga y confirmaciones.
- Evitar márgenes que reduzcan innecesariamente área útil; usar ancho disponible sin estirar formularios a extremos.
- Diferenciar visualmente borrador local, pendiente de sincronización, guardado remoto y cierre confirmado.
- Revisar PDF de cotización, reporte parcial y factura en pantalla y papel.
- Confirmar que compartir por Sharesheet registra intento/canal, nunca entrega confirmada sin confirmación real.
- Añadir monitor sintético para home, reserva, tracking y endpoint de salud; alertas de errores y latencia.
- Definir responsable de incidencias y procedimiento de rollback.

### P2 — Puede quedar fuera del MVP

- Automatización de envíos externos si el flujo manual de compartir funciona y está documentado.
- Analítica avanzada y dashboards no esenciales.
- Historial/versionado de cotizaciones, expresamente excluido por política actual.
- Funciones comerciales no necesarias para completar el ciclo operativo principal.
- Pulido visual no bloqueante que no afecte legibilidad, accesibilidad ni tareas esenciales.

## 4. Cumplimiento de políticas de negocio

La política funcional es contrato común de web, Android y backend. No aceptar diferencias de implementación que cambien resultado.

| Política | Criterio de aceptación |
|---|---|
| Una entidad operativa | reservations representa solicitud y trabajo; no crear entidad jobs paralela. |
| Estados | Mantener pending, confirmed, in_progress, completed, cancelled y transiciones autorizadas. |
| Roles | Separar rol global de rol operativo. |
| Lectura | Visibilidad de equipo según política, sin revelar credenciales ni sesiones. |
| Escritura | Rol + grant + asignación + estado; siempre backend. |
| Levantamiento/previsión | Guardar independientemente del estado permitido; guardar no cambia estado. |
| Cotización | Admin/Engineer; una activa; sustitución, sin aprobación; Operator denegado. |
| Consumibles | CUP; avistamientos append-only; máximo reportado es referencia, no coste real. |
| Precio real | Ingeniero selecciona/valida precio real al cierre; persistir snapshot. |
| Mano de obra | USD; fórmulas y límites documentados; ajustes auditados. |
| Cierre | Solo Ingeniero responsable; snapshot FX propio; no equivale a pago. |
| Offline | Idempotencia, actor y contexto; revalidación backend en replay. |
| Terminales | Sin mutaciones tras completed o cancelled. |

### Inconsistencias documentales encontradas

- Mantener estado de migraciones diferenciado: 054 está versionada en `ui-updates`, pero no se considera aplicada ni validada en staging hasta ejecutar migración y suite SQL.
- .policies/backendPermissionMapping.md conserva secciones que describen 041/042 como no aplicadas y pendientes de despliegue; no es fotografía fiable del estado actual.
- docs/SUPABASE_SETUP.md todavía describe esquema inicial 001–003 y login backoffice como no implementado; actualizar para flujo actual y evitar instrucciones peligrosas de bootstrap.
- README mezcla funcionalidades completadas con deudas históricas y presenta ramas satélite como abiertas sin estado actual verificado.
- La documentación debe separar: política aprobada, implementación en código, migración versionada, migración aplicada en staging, despliegue producción y prueba de aceptación. Son estados distintos.

No cambiar una política funcional para que coincida con implementación incompleta. Corregir implementación o solicitar decisión explícita de negocio.

## 5. Plan para descomponer PR #16

### Situación observada

- PR #16: ui-updates → master, abierto, no draft, mergeable según GitHub.
- 1.255 commits, 424 archivos, +43.359/-1.282.
- Sin revisiones registradas.
- El último commit consultado tiene workflow web CI exitoso; esto no demuestra que todos los workflows Android/E2E/staging estén aprobados.
- La rama está 1.255 commits por delante y 0 detrás de master.
- PR #17: feat/closeout-dual-currency → ui-updates, draft, 25 commits, no mergeable. Depende de contratos y cambios de rama base.

### Decisión

No fusionar PR #16 ni PR #17 en su forma actual. Congelar ui-updates como referencia de integración y no añadir nuevas features allí.

No crear PRs temáticos que sigan teniendo ui-updates como base: eso solo desplaza la super-rama.

### Método de extracción

1. Actualizar master y crear rama temática desde su HEAD.
2. Extraer únicamente archivos/cambios del bloque aprobado desde ui-updates; no mergear la rama completa ni cherry-pickear indiscriminadamente sus 1.255 commits.
3. Revisar dependencias compartidas, especialmente permisos, RPC, DTOs, navegación, Room y migraciones.
4. Ejecutar pruebas del bloque y pruebas de regresión de contratos dependientes.
5. Abrir PR pequeño contra master.
6. Mergear por squash, con un commit funcional legible.
7. Crear siguiente rama desde el nuevo master; nunca desde ui-updates.
8. Tras cada merge, actualizar ramas activas con el nuevo master y resolver conflictos antes de ampliar alcance.

### Orden de PRs recomendado

| Orden | PR | Alcance | Dependencias |
|---:|---|---|---|
| 1 | DB contracts + seguridad | Migraciones necesarias, RLS/RPC, grants, Storage, tests SQL y registro de aplicación | Revisión de secuencia y staging |
| 2 | Auth y permisos backoffice | Sesión, perfiles, grants, usuarios, guards y navegación web | PR 1 |
| 3 | Web pública y backoffice operativo | Formularios, catálogo, reservas, tracking, módulos administrativos | PR 1; PR 2 donde aplique |
| 4 | Android foundation | Auth, navegación adaptativa, Room, aislamiento de caché, cola offline y lease | PR 1 |
| 5 | Android jobs y previsión | Reservas, asignaciones, levantamiento, fórmulas, consumibles y cotización | PR 1 y PR 4 |
| 6 | Cierre y finanzas dual currency | Precio real, snapshots, cierre, PDF, resumen por moneda, alineación Svelte/Android | PR 1, PR 3, PR 5 |
| 7 | Calidad visual y documentación | Responsive, accesibilidad, screenshots reales, guías y cierre de deudas | PRs funcionales |

Un PR puede dividirse en sub-PRs si supera revisión razonable. No dividir migración transaccional o contrato inseparable de forma que el repositorio quede temporalmente inconsistente.

### Límites operativos de PR

- Objetivo: 1 feature o cambio coherente por PR.
- Preferencia: menos de 20 archivos y menos de 800 líneas netas.
- Excepción justificada: migración/contrato atómico o extracción mecánica; requiere descripción de dependencias y pruebas.
- No mezclar refactor masivo, formato, screenshots y cambios funcionales.
- Cada PR debe declarar: problema, alcance, archivos/capas, migraciones, impacto Android/web, riesgos, pruebas ejecutadas y evidencia.
- No mergear PR draft, sin CI, con conflictos, con cambios de política no aprobados o con pruebas de aceptación pendientes.

### Tratamiento de PR #17

No mergearlo sobre ui-updates ni retargetearlo a master a ciegas. Extraer cambios de cierre dual currency dentro del PR 6, una vez que DB contracts y Android jobs estén integrados. Cerrar PR #17 como superseded cuando el bloque equivalente haya sido incorporado y verificado.

## 6. Criterios obligatorios de merge

Un PR puede mergearse solo si cumple todos:

- [ ] Base master actualizada; rama creada desde último master.
- [ ] Alcance único, pequeño y explicable.
- [ ] Política de negocio respetada; cualquier cambio aprobado y documentado.
- [ ] Contrato web/Android/backend compatible.
- [ ] Migraciones ordenadas, idempotentes cuando corresponda y verificadas en staging.
- [ ] RLS, grants, RPC y Storage probados con roles positivos y negativos.
- [ ] Web check, tests y build aprobados cuando afecta web.
- [ ] Android unit tests y assemble aprobados cuando afecta Android.
- [ ] Instrumented/staging tests aprobados cuando afecta Auth, RLS, offline o RPC.
- [ ] No hay secretos, credenciales ni datos personales de staging en diff/logs.
- [ ] No se rompen clientes anteriores o se documenta migración coordinada.
- [ ] Evidencia manual de UX para cambios de interfaz.
- [ ] README/políticas/docs actualizados si cambia comportamiento o despliegue.
- [ ] Review aprobada y checks obligatorios completos.
- [ ] Merge squash; borrar rama temática tras verificar integración.

## 7. Disponibilidad, operación y soporte

Antes de producción:
- Separar claramente staging y producción; nunca aplicar migraciones por improvisación.
- Mantener historial SQL sincronizado con migraciones versionadas.
- Confirmar backup automático, retención y restauración probada.
- Registrar logs de Auth, RPC, Edge Functions y Render; definir retención y alertas.
- Monitorizar disponibilidad de home, reserva, tracking y servicios críticos.
- Definir límites y alertas para consumo de Supabase, Render y Cloudinary.
- Confirmar límites de Cloudinary unsigned upload: formatos, tamaño, carpeta, rate limits y transformaciones.
- Probar fallos de Directorio Cubano, CallMeBot, Cloudinary y red móvil; degradación debe ser explícita.
- Mantener procedimiento de rollback de web y Android y procedimiento de migración forward-only.
- Documentar soporte: quién recibe errores, cómo identificar trabajo por tracking code y cómo recuperar sincronización.

## 8. Plan de cierre por fases

### Fase A — Congelar y reconciliar
- Congelar nuevas features en ui-updates.
- Actualizar inventario de migraciones aplicadas en staging.
- Corregir estados históricos de políticas, README y guías.
- Rotar secreto WhatsApp y activar leaked password protection.
- Confirmar estado de PR #17 y ramas satélite.

### Fase B — Contratos y seguridad
- Revisar migraciones 041–053 contra esquema staging y master.
- Auditar RPC SECURITY DEFINER restantes y políticas anon/authenticated.
- Validar Storage, catálogo público, tracking y notificaciones.
- Ejecutar pruebas SQL/RLS completas con fixtures dedicados.

### Fase C — Aceptación funcional
- Ejecutar escenarios cliente, Admin, Engineer, Operator, Support/Sales.
- Ejecutar flujo operativo completo web/Android.
- Ejecutar escenarios offline y conflicto.
- Comparar previsión, cotización, consumo y cierre CUP/USD entre plataformas.

### Fase D — Usabilidad y disponibilidad
- QA visual en dispositivos reales y navegadores.
- Validar PDF, accesibilidad, estados de sincronización y errores.
- Configurar observabilidad, backups, alertas y rollback.

### Fase E — Integración por PRs
- Extraer bloques temáticos desde ui-updates a ramas desde master.
- Mergear en orden de dependencia, uno a uno.
- No abrir nueva super-rama ni permitir PRs apilados permanentemente.

### Fase F — Release MVP
- Etiquetar versión, generar APK firmado y verificar instalación/actualización.
- Desplegar web/backend en ventana controlada tras backup.
- Ejecutar smoke tests post-release.
- Mantener rollback listo y monitorizar primera operación real.

## 9. Definición de terminado

SOLUX puede declararse MVP cuando:
1. Cliente puede solicitar y seguir una reserva sin cuenta.
2. Staff puede gestionar reserva y asignación con permisos correctos; Android asigna inicialmente al Ingeniero creador.
3. Ingeniero/Operador completan ciclo de campo respetando estados y grants.
4. Previsión, cotización, consumo, cierre y factura conservan semántica y monedas acordadas.
5. Android sincroniza offline sin duplicar ni perder operaciones.
6. Web y Android producen resultados equivalentes.
7. RLS/RPC/Storage y endpoints públicos pasan pruebas positivas y negativas.
8. Backups, observabilidad, soporte y rollback están operativos.
9. CI y pruebas de aceptación están verdes.
10. PRs integrados en master por bloques revisables, sin dependencia de una rama gigante.

**No declarar MVP por porcentaje de código, número de pantallas ni build exitoso aislado. La unidad de aceptación es el flujo de negocio completo, autorizado, persistido, recuperable y usable.**


## 10. Decisión de integración actual — 2026-12-27

La decisión vigente es integrar `ui-updates` en `master` mediante PR #16. Esta decisión reemplaza el plan anterior de descomponer PR #16 en múltiples PR temáticos.

- Mantener `ui-updates` como rama fuente y `master` como destino.
- Supabase local y staging se consideran compatibles para continuar integración; conciliación de nombres/versiones documentada en `docs/SUPABASE_MIGRATION_RECONCILIATION.md`.
- No reejecutar migraciones ni modificar esquema/historial Supabase durante el merge de Git.
- Antes de mergear: confirmar que PR #16 apunta a `master`, no tiene conflictos, y que checks obligatorios corresponden al último SHA de `ui-updates`.
- Verificar CI posterior a los commits de documentación; no reutilizar resultados de SHA anterior.
- Ejecutar merge de PR #16 solo tras autorización explícita del responsable.

El merge integra código y documentación en Git; no despliega automáticamente cambios de base de datos ni sustituye el procedimiento de release.
