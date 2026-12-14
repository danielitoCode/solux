# Políticas de negocio

**Estado:** política funcional acordada; implementación parcial en ui-updates, pendiente de aplicar migraciones y validar extremo a extremo.  
**Ámbito:** aplicación Android `facturador/` y back office web.  
**Moneda de referencia:** USD.

## 1. Principio operativo y coherencia entre plataformas

Android `facturador/` es herramienta operativa principal: creación y gestión de trabajos, previsiones, registro de consumos y cierre, incluso sin conexión.

Back office web cumple función administrativa secundaria: control de cuentas, soporte, consulta y resumen de datos operativos. También debe respetar estas políticas cuando gestione o corrija trabajos. No debe introducir reglas alternativas ni producir resultados incompatibles con Android.

Ambas plataformas deben compartir las mismas reglas de negocio, cálculos, límites, estados y significado financiero. La implementación puede diferir por plataforma, pero el resultado debe ser equivalente. Esta documentación es referencia funcional común.

## 2. Roles y permisos

Android utiliza exactamente tres roles operativos: **Administrador**, **Ingeniero** y **Operador**.

- **Administrador:** crea trabajos, asigna y reasigna al Ingeniero responsable, administra usuarios y supervisa todos los trabajos. No obtiene permiso operativo automático para modificar presupuestos, consumos, estados ni cierres.
- **Ingeniero:** responsable único de cada trabajo asignado. Modifica mano de obra, precios y presupuesto no consumible; cambia estados y ejecuta el cierre. Asigna y retira varios operadores de su trabajo.
- **Operador:** solo accede a trabajos donde fue asignado por el Ingeniero responsable. Puede añadir, retirar y modificar consumibles y cantidades. No modifica precios, mano de obra, estados ni cierre.
- Cada trabajo tiene como máximo un Ingeniero responsable y puede tener varios operadores asignados.
- Solo el Administrador puede asignar o reasignar al Ingeniero. Solo el Ingeniero responsable puede asignar o retirar operadores.
- Otros Ingenieros y Operadores no pueden consultar ni modificar trabajos no asignados.
- Las asignaciones, reasignaciones, altas y bajas deben conservar actor, destinatario, fecha e historial.
- Los permisos se validan en backend mediante RPC y RLS, además de la interfaz. Ocultar controles no constituye control de acceso suficiente.
- Los roles globales admin, support y sales del back office se conservan por compatibilidad. El rol operativo Android se almacena por separado. admin se deriva del rol global; support y sales no reciben permisos operativos por defecto.
- Las operaciones pendientes sin conexión conservan identidad, trabajo, operación y versión. El servidor revalida asignación y permisos al sincronizar. Si cambiaron, rechaza la operación sin reintentos infinitos.

## 3. Estados y cierre del trabajo

Estados de trabajo existentes:

- `pending`
- `confirmed`
- `in_progress`
- `completed`
- `cancelled`

Solo el Ingeniero responsable puede cambiar estados y ejecutar el cierre. El Administrador gestiona asignaciones, no estados. Deben conservarse las transiciones válidas y las protecciones de integridad existentes.

El cierre confirma trabajo realizado y registra el cargo final. **Cerrar un trabajo no significa que el cliente haya pagado.** Cargo registrado y pago recibido son datos distintos y deben mantenerse separados.

Un trabajo completado debe tener cierre confirmado. La factura final se genera a partir de ese cierre y no de una previsión inicial ni de un reporte parcial.

## 4. Tarifas de mano de obra

Todos los importes de esta sección están expresados en USD.

### 4.1. Montaje de paneles

Tarifa por panel según cantidad total instalada:

- De 1 a 10 paneles: **20 USD por panel**.
- Más de 10 paneles: **15 USD por panel para todos los paneles**, no únicamente para los paneles que excedan de 10.

La tarifa reducida se aplica al conjunto completo cuando la cantidad total supera 10.

### 4.2. Montaje de bases

- **5 USD por panel instalado.**
- Este importe se suma a la mano de obra de montaje de paneles.

### 4.3. Recargo por condiciones del techo

Se permite un recargo de hasta **30%** por condiciones de instalación relacionadas con:

- Tipo de techo.
- Altura.
- Acceso al techo.

El recargo se aplica exclusivamente sobre la suma de mano de obra de montaje de paneles y montaje de bases. No se aplica a instalación de equipos de respaldo ni a puesta a tierra.

El porcentaje concreto debe reflejar la valoración del equipo de trabajo y las condiciones del sitio. El máximo permitido es 30%.

### 4.4. Instalación de equipos de respaldo

Tarifa según potencia nominal del equipo, sin condición adicional de voltaje:

| Potencia | Mano de obra |
|---|---:|
| Hasta 2 kW, inclusive | 20 USD |
| Más de 2 y hasta 4 kW, inclusive | 30 USD |
| Más de 4 y hasta 8 kW, inclusive | 50 USD |
| Más de 8 kW | 80 USD |

Los límites 2, 4 y 8 kW pertenecen al tramo inferior.

### 4.5. Puesta a tierra

- Mano de obra: **10 USD**.
- Materiales gastables se estiman y registran por separado.

## 5. Política de descuentos

El Ingeniero responsable puede ajustar el precio final de mano de obra.

El precio final de mano de obra no debe quedar por debajo del **80% de su coste calculado**.

- Si el precio final queda por debajo de ese límite, el sistema muestra una alerta.
- La alerta no bloquea la operación.
- El descuento afecta al precio de mano de obra; no modifica costes, cantidades ni precios de consumibles.
- Deben conservarse: precio original, descuento aplicado, precio final y usuario responsable del ajuste.

El límite se calcula sobre el coste de mano de obra calculado, no sobre el coste de materiales.

## 6. Previsión inicial de consumibles y presupuesto

Al crear un trabajo, el sistema debe permitir preparar una previsión editable que incluya:

- Mano de obra estimada y su desglose.
- Consumibles estimados.
- Cantidad y coste estimado de cada consumible.
- Responsable de aportar cada material: empresa o cliente.
- Ajustes manuales justificados según circunstancias del trabajo.

La previsión inicial sirve para informar al cliente y planificar el trabajo. **No representa consumo real, cargo definitivo ni factura final.**

Cada consumible previsto debe poder:
- Confirmarse como utilizado.
- Marcarse como aportado por el cliente.
- Ajustarse en cantidad.
- Añadirse o eliminarse.

Si el cliente no puede aportar materiales, la empresa puede suministrarlos como materiales gastables. El sistema debe identificar quién los aporta para no atribuir a la empresa costes de materiales aportados por el cliente.

Los materiales estimados no deben convertirse automáticamente en consumo real. Solo los consumos confirmados deben incorporarse al cierre y al cálculo final correspondiente.

## 7. Reglas de previsión de bases y materiales

Las cantidades siguientes son referencias iniciales de previsión. Deben poder ajustarse al trabajo real.

### 7.1. Base para un panel

- Techo de concreto: entre 4 y 6 expansores de presión y 24 tornillos de 8 mm.
- Si requiere soldadura: 3 varillas de soldar. Puede existir instalación mixta con y sin soldadura.
- Techo de zinc: 8 tornillos de 8 mm adicionales para fijación en viga de apoyo, si existe.
- Techo de fibro: 8 tornillos adicionales y 1 m de angular tipo L para elevar la base.
- Estructura: 4 m de angular, pulling, vigas o soporte equivalente.

### 7.2. Base para dos paneles

- Techo de concreto: 6 expansores.
- Tornillos: 36 unidades de 8 mm.
- Estructura: 8 m de pulling, vigas o tipo L.

### 7.3. Incrementos por panel

- Cada panel agrega 12 tornillos adicionales de 8 mm.
- Cada panel agrega aproximadamente 3 m de vigas tipo L, pulling, vigas o soporte de apoyo.
- Para más de 3 paneles, se duplica el material base previsto para instalaciones de 1 a 3 paneles. Esta duplicación se aplica **además** de los incrementos por panel.

### 7.4. Ajuste según condiciones reales

La previsión debe contemplar tipo de techo, necesidad de soldadura, existencia de vigas de apoyo y configuraciones mixtas. El Ingeniero responsable puede ajustar cantidades y previsiones antes y durante el trabajo; los cambios deben quedar registrados. Los Operadores asignados pueden actualizar cantidades de consumibles, sin alterar precios.

Las referencias anteriores no definen todavía una fórmula exacta para seleccionar 4, 5 o 6 expansores, escalar expansores y varillas de soldar, combinar tipos de techo ni resolver todos los casos de transición entre una y dos bases. No se deben inventar cantidades automáticas para esos casos: requieren criterio operativo documentado.

## 8. Consumo real y trazabilidad

La previsión y el consumo real son registros distintos.

- Confirmar un material como utilizado registra consumo real.
- Marcarlo como aportado por el cliente evita imputarlo como material suministrado por la empresa.
- Cambios de cantidades, materiales añadidos o eliminados deben quedar trazables.
- Los trabajos completados o cancelados deben conservar historial y proteger sus datos financieros y de consumo según las reglas de integridad existentes.
- La sincronización no debe duplicar consumos ni cargos. Las operaciones deben ser idempotentes.

## 9. Reportes, PDF y documentos compartibles

### 9.1. Reporte parcial durante `in_progress`

Mientras el trabajo esté en `in_progress`, el Ingeniero responsable debe poder generar un reporte de consumibles para informar al cliente.

El reporte:
- No cierra el trabajo.
- No cambia su estado.
- No registra el cargo final.
- Debe distinguir materiales previstos, consumidos y aportados por el cliente.
- Debe poder generarse localmente y compartirse mediante Sharesheet Android, WhatsApp, Facebook u otros destinos disponibles. También debe permitir copiar un resumen.

### 9.2. Factura final

Al pasar a `completed` mediante cierre confirmado, debe estar disponible la factura final descargable y compartible.

La factura final:
- Se deriva de los datos del cierre confirmado.
- No se genera a partir de la previsión inicial.
- Debe reflejar consumos y cargos finales registrados.
- Debe mantener separado el cargo registrado del pago recibido.

### 9.3. Consistencia visual

El PDF Android debe respetar el formato de factura emitido por el back office web. Los documentos pueden tener contenido distinto según sean reporte parcial o factura final, pero deben mantener identidad visual y criterios comunes.

## 10. Funcionamiento sin conexión y sincronización

Las operaciones de Android deben poder continuar sin conexión:

- Crear y guardar trabajos localmente.
- Preparar y editar previsiones.
- Registrar consumos y materiales aportados por el cliente.
- Generar y conservar reportes PDF locales.
- Generar documentos disponibles para compartir sin conexión.
- Encolar operaciones pendientes y sincronizarlas al recuperar conectividad.

La sincronización debe preservar identificadores, orden lógico, autoría e idempotencia. Los reintentos no deben crear trabajos, consumos ni cargos duplicados. Los conflictos deben detectarse y resolverse sin sobrescribir silenciosamente datos confirmados.

La factura final solo puede considerarse confirmada cuando exista un cierre válido. Si el cierre está pendiente de sincronización, el documento local debe identificarse como pendiente/no confirmado y no presentarse como factura final confirmada.

## 11. Responsabilidad del back office

El back office es principalmente administrativo: cuentas, soporte, supervisión y resúmenes operativos. El Administrador puede consultar todos los trabajos y gestionar asignaciones, pero no obtiene permisos operativos de modificación. Los usuarios legacy support y sales conservan lectura administrativa global cuando no tienen rol operativo; no pueden modificar trabajos. Las modificaciones operativas corresponden al Ingeniero responsable o, para consumibles y cantidades, a Operadores asignados. Toda plataforma debe respetar las mismas políticas de tarifas, descuentos, previsiones, consumos, cierre y semántica financiera.

No debe recalcular o reinterpretar un trabajo con reglas distintas a las de Android. Las correcciones administrativas deben conservar autoría, motivo e historial.

## 12. Criterios de implementación

- Mantener una única definición funcional de cada regla para Android y web.
- Separar previsión, consumo real, cierre, cargo y pago.
- Persistir desglose de cálculos y valores aplicados para poder explicar y reproducir presupuestos y cierres.
- Versionar las reglas de tarifas y materiales. Un trabajo debe conservar la versión y los valores utilizados al presupuestarlo; cambios futuros de tarifas no deben alterar silenciosamente trabajos existentes.
- Validar permisos en backend, no únicamente en UI.
- Probar límites de tarifas, descuentos, cantidades, redondeos, funcionamiento offline, reintentos y conflictos.
- No cambiar reglas empresariales por inferencia técnica. Toda regla no definida debe quedar identificada y resolverse antes de automatizarla.
