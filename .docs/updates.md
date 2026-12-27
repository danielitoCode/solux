# Plan de mejora Solux: 5 días

## Objetivo

Mejorar estabilidad, trazabilidad, usabilidad y velocidad operativa sin modificar reglas de negocio ni flujos funcionales definidos por la empresa.

Prioridad principal: gestión de trabajos, control de estados, consumo de materiales gastables y cierre económico.

## 1. Reglas funcionales protegidas

Estas reglas son restricciones obligatorias para toda tarea de implementación:

1. **Estados de trabajos:** conservar estados, significado, orden y condiciones de transición definidos por la empresa.
2. **Transiciones:** ningún botón, automatización o acción nueva puede adelantar, omitir o revertir fases fuera de las reglas actuales.
3. **Materiales gastables:** mantener asociación al trabajo, cantidades, unidades, costes, ajustes y notas.
4. **Costes:** distinguir coste real de material, importe cobrado al cliente, coste de mano de obra y margen.
5. **Cierre:** cerrar un trabajo no significa cobrar automáticamente al cliente.
6. **Cancelaciones:** conservar motivo, notas y tratamiento económico actual.
7. **Módulos independientes:** cada módulo mantiene sus responsabilidades y contratos. Las mejoras refuerzan sus conexiones, no trasladan sus reglas a otros módulos.

El modelo actual declara los estados `pending`, `confirmed`, `in_progress`, `completed` y `cancelled`. También separa materiales, cierre de trabajo y cobros. Estas estructuras deben conservarse. La política empresarial completa de transición es la referencia definitiva; no debe sustituirse por inferencias basadas únicamente en el código.

## 2. Plan diario de implementación

### Día 1 — Protección funcional y diagnóstico

**Impacto:** crítico.

**Objetivo:** conocer y blindar comportamiento actual antes de modificarlo.

| Tarea | Subtareas medibles |
|---|---|
| Documentar flujo de trabajos | Registrar todos los estados, transiciones permitidas, condiciones, responsables y acciones bloqueadas. |
| Documentar materiales | Registrar alta, modificación, eliminación, cantidades, unidades, coste y relación con trabajo. |
| Documentar cierre | Verificar cálculo de materiales, mano de obra, cargos adicionales, margen y cobro. |
| Auditoría técnica | Revisar contratos de dominio, repositorios, RPC, SQL y componentes implicados. |
| Pruebas de referencia | Crear pruebas de comportamiento para cada transición y operación económica. |

**Entregables:**
- Matriz de estados y transiciones.
- Matriz de reglas de materiales y costes.
- Inventario de RPC y tablas afectadas.
- Pruebas de referencia ejecutables.

**Criterio de aceptación:** 100 % de estados y transiciones documentados; ningún cambio funcional realizado.

### Día 2 — Integridad de trabajos y materiales

**Impacto:** crítico.

**Objetivo:** evitar inconsistencias y pérdidas de información durante la ejecución.

| Tarea | Subtareas medibles |
|---|---|
| Validar operaciones de materiales | Comprobar cantidades positivas, costes válidos, unidades y consumibles activos. |
| Proteger movimientos | Evitar registros duplicados por doble envío y operaciones repetidas. |
| Trazabilidad | Identificar usuario, trabajo, fecha, producto, cantidad y coste de cada movimiento. |
| Integridad de datos | Verificar que eliminación o modificación no altere cierres históricos. |
| Manejo de errores | Añadir mensajes específicos y recuperación ante fallos de guardado. |

**Entregables:**
- Operaciones de materiales validadas.
- Protección contra duplicados.
- Trazabilidad verificable.
- Pruebas de altas, cambios, eliminaciones y errores.

**Criterio de aceptación:** ningún movimiento válido se pierde ni se duplica en pruebas; costes históricos permanecen consistentes.

### Día 3 — Flujo operativo y experiencia de usuario

**Impacto:** alto.

**Objetivo:** facilitar ejecución diaria sin cambiar fases ni condiciones.

| Tarea | Subtareas medibles |
|---|---|
| Mejorar ficha del trabajo | Mostrar cliente, servicio, estado, responsable, fechas, materiales y costes relacionados. |
| Mejorar transiciones | Mostrar únicamente acciones permitidas por reglas existentes. |
| Mejorar materiales | Simplificar selección, cantidad, coste, ajuste y consulta de consumos. |
| Mejorar cierre | Presentar resumen de costes, cargos y margen antes de confirmar. |
| Mejorar formularios | Validación por campo, estados de guardado y prevención de doble envío. |

**Entregables:**
- Ficha de trabajo más clara.
- Acciones contextuales según estado.
- Panel de materiales mejorado.
- Resumen económico previo al cierre.

**Criterio de aceptación:** completar un trabajo de prueba sin saltarse pasos ni necesitar intervención técnica.

### Día 4 — Integración entre módulos y control operativo

**Impacto:** alto.

**Objetivo:** mejorar coordinación entre reservas, trabajos, consumibles, inventario, personal y finanzas.

| Tarea | Subtareas medibles |
|---|---|
| Reservas y trabajos | Verificar consistencia de asignación, estado y datos del cliente. |
| Consumibles e inventario | Comprobar relación entre catálogo, disponibilidad y consumo registrado. No cambiar reglas de propiedad o venta. |
| Personal y mano de obra | Verificar asociación de costes y registros al trabajo correspondiente. |
| Finanzas | Comprobar que el cierre genera cargos correctos y que los cobros siguen siendo operaciones separadas. |
| Dashboard operativo | Mostrar trabajos por estado, pendientes, materiales utilizados, alertas y cobros pendientes. |

**Entregables:**
- Integraciones verificadas.
- Dashboard operativo inicial.
- Indicadores con datos reales.
- Pruebas cruzadas entre módulos.

**Criterio de aceptación:** datos coherentes entre módulos; ningún movimiento financiero o de inventario duplicado.

### Día 5 — Pruebas integrales, rendimiento y estabilización

**Impacto:** crítico.

**Objetivo:** entregar versión estable y preparada para evolución.

| Tarea | Subtareas medibles |
|---|---|
| Pruebas funcionales | Ejecutar escenarios completos de reserva, trabajo, materiales, cierre y cobro. |
| Pruebas de regresión | Verificar que módulos independientes conservan comportamiento. |
| Calidad técnica | Ejecutar `npm run check`, `npm run test` y `npm run build`. |
| Rendimiento | Revisar carga de backoffice, consultas repetidas, imágenes y módulos pesados. |
| Validación final | Revisar permisos, errores, registros y consistencia de datos. |

**Entregables:**
- Informe de pruebas.
- Lista de errores corregidos y pendientes.
- Build validado.
- Versión candidata para despliegue.

**Criterio de aceptación:** cero errores críticos conocidos; pruebas principales aprobadas; reglas de negocio intactas.

## 3. Priorización por impacto

| Prioridad | Área | Resultado esperado |
|---|---|---|
| P0 | Estados y transiciones | Protección del flujo empresarial |
| P0 | Materiales gastables | Control fiable de consumo y costes |
| P0 | Cierre de trabajos | Cálculo económico consistente |
| P0 | Integridad de datos | Sin duplicados ni pérdidas |
| P1 | Ficha operativa | Menos tiempo de gestión |
| P1 | Integración entre módulos | Información coherente |
| P1 | Dashboard | Visibilidad operativa |
| P2 | Rendimiento | Menor tiempo de carga |
| P2 | Exportaciones e informes | Mejor control administrativo |

## 4. Indicadores de cumplimiento

| Indicador | Meta |
|---|---:|
| Estados documentados | 100 % |
| Transiciones documentadas | 100 % |
| Reglas de materiales documentadas | 100 % |
| Pruebas de transiciones | 100 % |
| Pruebas de consumo de materiales | 100 % |
| Pruebas de cierre económico | 100 % |
| Errores críticos pendientes | 0 |
| Duplicados en operaciones de prueba | 0 |
| Módulos afectados con regresiones | 0 |
| Comandos de calidad aprobados | 3/3 |

## 5. Límites técnicos

Durante estos cinco días:

- No rediseñar el flujo de trabajo.
- No renombrar estados ni cambiar sus condiciones.
- No introducir estados nuevos.
- No modificar cuándo se permite consumir o registrar materiales.
- No cambiar criterios de cálculo de costes, cargos o márgenes.
- No convertir el cierre en un cobro.
- No mezclar inventario propio con venta gestionada.
- No sustituir lógica de dominio por lógica visual.
- No hacer migraciones destructivas.
- No modificar `master` directamente.

**Método:** primero caracterizar reglas; después protegerlas con pruebas; luego mejorar implementación e interfaz.

## 6. Resultado esperado al quinto día

- Gestión de trabajos más fiable y visible.
- Estados protegidos por pruebas.
- Consumo de materiales trazable.
- Costes y márgenes verificables.
- Integración consistente entre módulos.
- Backoffice más rápido de operar.
- Base técnica estable para nuevas funcionalidades.

## 7. Orden de ejecución recomendado

No repartir trabajo simultáneamente entre módulos sin dependencias claras.

1. **Trabajos:** núcleo del proceso empresarial.
2. **Materiales gastables:** consumo asociado a ejecución.
3. **Cierre económico:** costes, cargos y margen.
4. **Inventario y consumibles:** disponibilidad y catálogo.
5. **Personal y finanzas:** mano de obra y cobros.
6. **Backoffice:** visualización y acciones operativas.
7. **Rendimiento y calidad:** estabilización global.

La prioridad no es añadir más módulos. Es conseguir que cada módulo cumpla su responsabilidad y que el flujo completo funcione sin contradicciones.
