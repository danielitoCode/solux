# Políticas de negocio

**Estado:** política funcional acordada; implementación parcial en ui-updates. Migración 046 preparada, pendiente de aplicar en staging y validar extremo a extremo.  
**Ámbito:** aplicación Android `facturador/` y back office web.  
**Moneda de referencia:** USD.

## 1. Principio operativo y coherencia entre plataformas

Android `facturador/` es herramienta operativa principal: creación y gestión de reservas/trabajos, previsiones, cotizaciones, registro de consumos y cierre, incluso sin conexión.

Back office web cumple función administrativa secundaria: control de cuentas, soporte, consulta y resumen de datos operativos. También debe respetar estas políticas cuando gestione o corrija trabajos. No debe introducir reglas alternativas ni producir resultados incompatibles con Android.

Ambas plataformas deben compartir las mismas reglas de negocio, cálculos, límites, estados y significado financiero. La implementación puede diferir por plataforma, pero el resultado debe ser equivalente. Esta documentación es referencia funcional común.

## 2. Roles y permisos

Android utiliza exactamente tres roles operativos: **Administrador**, **Ingeniero** y **Operador**.

- **Administrador (`admin` operativo):** consulta todos los trabajos y sus datos operativos; crea reservas/trabajos, administra usuarios, asigna y reasigna al Ingeniero responsable y supervisa el equipo. Puede generar, modificar y compartir cotizaciones previstas. No obtiene permiso automático para modificar mano de obra, precios, presupuestos, consumos, estados ni cierres fuera de las acciones concedidas expresamente en esta política.
- **Ingeniero (`ingeniero`):** consulta todos los trabajos y sus datos operativos. Durante la visita, crea reservas/trabajos desde Android; cada reserva nace en `pending` y queda asignada automáticamente al Ingeniero autenticado que la crea (`assigned_to = auth.uid()`). El cliente no inicia una solicitud Android. El sistema registra esta asignación inicial; no es una reasignación administrativa. El Ingeniero es responsable único de los trabajos que tiene asignados. En esos trabajos modifica mano de obra, precios y previsión; cambia estados y ejecuta el cierre. Asigna y retira varios operadores de sus trabajos. Puede generar, modificar y compartir cotizaciones previstas sin aprobación previa de Admin.
- **Operador (`operador`):** consulta todos los trabajos y sus datos operativos. En trabajos donde está asignado por el Ingeniero responsable puede añadir, retirar y modificar consumibles y cantidades reales. No modifica precios, mano de obra, previsión inicial ni cotización, estados ni cierre.
- Cada trabajo tiene como máximo un Ingeniero responsable y puede tener varios operadores asignados.
- La asignación inicial de una reserva Android creada por un Ingeniero la realiza el sistema con la identidad autenticada del creador. Solo el Administrador puede asignar o reasignar manualmente al Ingeniero después de la creación. Solo el Ingeniero responsable puede asignar o retirar operadores. El backend conserva `created_by` inmutable y exige que los reintentos usen el mismo UUID, actor y contenido; otro actor produce conflicto. El replay no restablece estado ni asignación modificados posteriormente. Las reservas legacy sin autor verificable no se atribuyen por inferencia.
- **Visibilidad compartida:** todos los usuarios operativos autenticados del mismo equipo pueden consultar todos los trabajos, estén o no asignados, incluidos datos de cliente, adjuntos, importes, previsiones, cotizaciones, consumos e historial de trabajos activos, completados o cancelados. La asignación limita las acciones de escritura, no la lectura.
- La visibilidad compartida no incluye credenciales, tokens, sesiones ni datos privados de autenticación de otros usuarios.
- Las restricciones de escritura se aplican por acción y contexto: el Ingeniero solo opera trabajos bajo su responsabilidad; el Operador solo registra consumibles reales en trabajos donde está asignado; el Administrador mantiene funciones administrativas y permisos de cotización explícitos, sin permisos operativos implícitos.
- Las asignaciones, reasignaciones, altas y bajas deben conservar actor, destinatario, fecha e historial.
- Los permisos se validan en backend mediante RPC y RLS, además de la interfaz. Ocultar controles no constituye control de acceso suficiente.
- Los roles globales `admin`, `support` y `sales` del back office se conservan separados del rol operativo Android. El rol global `admin` permite administración y consulta global, pero no concede por sí mismo permisos de modificación operativa. `support` y `sales` mantienen lectura administrativa global y no reciben permisos operativos por defecto. La identidad global no sustituye los grants operativos.
- Las operaciones pendientes sin conexión conservan identidad, trabajo, operación y versión. El servidor revalida asignación y permisos al sincronizar. Si cambiaron, rechaza la operación sin reintentos infinitos.

### 2.1. Matriz explícita de lectura y acciones

| Acción | Administrador | Ingeniero responsable | Operador asignado |
|---|---|---|---|
| Consultar cualquier trabajo y todos sus datos operativos | Sí | Sí | Sí |
| Crear reserva/trabajo | Sí | Sí, desde Android durante la visita | No |
| Asignar o reasignar Ingeniero | Sí | No | No |
| Asignar o retirar Operadores | No | Sí, en sus trabajos | No |
| Modificar mano de obra y precios | No | Sí, en sus trabajos | No |
| Crear o modificar previsión inicial | No | Sí, en sus trabajos | No |
| Generar, modificar y compartir cotización prevista | Sí, sin aprobación | Sí, sin aprobación, en sus trabajos | No |
| Registrar, modificar o retirar consumibles reales | No | No | Sí, en trabajos asignados |
| Cambiar estado, cerrar o cancelar trabajo | No | Sí, en sus trabajos | No |
| Subir, reemplazar o retirar adjuntos | No | Sí, en sus trabajos | Sí, en trabajos asignados |
| Corrección administrativa de datos operativos | No por defecto | No fuera de su ámbito | No |

Los permisos de lectura son de equipo y no dependen de asignación. Los permisos de escritura requieren rol, acción y contexto válidos. No existen permisos operativos implícitos por ser Administrador. Cualquier futura excepción de corrección administrativa requiere grant explícito, actor, motivo e historial; esta política no concede ese grant a ningún rol por defecto.

Claves de permiso por acción: `jobs.read_team`, `jobs.create`, `jobs.assign_engineer`, `jobs.assign_operators`, `jobs.labor.write`, `jobs.budget.write`, `jobs.forecast.write`, `jobs.quotation.write`, `jobs.quotation.share`, `jobs.consumption.write`, `jobs.status.write`, `jobs.close`, `jobs.cancel`, `jobs.attachments.write`. `jobs.admin_correction` permanece fuera del catálogo y denegado por defecto. Los grants de cotización deben autorizar explícitamente a Admin y al Ingeniero responsable; no conceden permisos de consumo, cierre ni otras escrituras. La migración 042 incorpora catálogo, grants persistentes con expiración/revocación, historial y validación por rol, asignación y estado. La migración 046 habilita persistencia del levantamiento y corrige autorización de RPC de previsión para Ingenieros responsables. Aplicación en staging y pruebas de aceptación siguen pendientes; detalle en `.policies/backendPermissionMapping.md`.

## 3. Estados y cierre del trabajo

Estados de trabajo existentes:

- `pending`
- `confirmed`
- `in_progress`
- `completed`
- `cancelled`

La entidad `public.reservations` representa tanto la solicitud como el trabajo operativo; no existe conversión a una entidad `jobs` independiente. Todas las reservas, creadas desde web o Android, nacen en `pending` y siguen el mismo ciclo. La diferencia entre canales es únicamente quién crea la reserva y cuándo: el cliente desde web antes de la visita, o el Ingeniero desde Android durante/después de la visita. El origen no modifica permisos, formularios, persistencia, cálculos ni transiciones.

Solo el Ingeniero responsable puede cambiar estados y ejecutar el cierre. El Administrador gestiona asignaciones y cotizaciones, no estados. Deben conservarse las transiciones válidas y las protecciones de integridad existentes.

El cierre confirma trabajo realizado y registra el cargo final. **Cerrar un trabajo no significa que el cliente haya pagado.** Cargo registrado y pago recibido son datos distintos y deben mantenerse separados.

Un trabajo completado debe tener cierre confirmado. La factura final se genera a partir de ese cierre y no de una previsión inicial ni de un reporte parcial.

## 4. Tarifas de mano de obra

Todos los importes de esta sección están expresados en USD.

### 4.1. Montaje de paneles

Tarifa por panel según cantidad total instalada:

- **20 USD por panel**, sin tramo de volumen.
- La cantidad maestra `N` se introduce una sola vez en el presupuesto de mano de obra y se reutiliza en levantamiento y previsión de materiales.

### 4.2. Fabricación de bases

- **10 USD por panel** para fabricación de bases.
- Este importe se suma a la mano de obra de montaje de paneles.

### 4.3. Recargo por condiciones del techo

Se permite un recargo de hasta **30%** por condiciones de instalación relacionadas con:

- Tipo de techo.
- Altura.
- Acceso al techo.

El recargo se aplica exclusivamente sobre la suma de mano de obra de montaje de paneles y fabricación de bases. No se aplica a instalación de equipos de respaldo ni a puesta a tierra.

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

## 6. Previsión inicial y cotización prevista para cliente

La visita técnica y el levantamiento se registran sobre la misma reserva en `public.reservations`, tanto si se originó en web como en Android. El Ingeniero responsable completa y guarda el levantamiento, genera y guarda la previsión de mano de obra y consumibles, y después prepara la cotización. Guardar levantamiento, generar previsión, guardar previsión o compartir cotización son operaciones independientes: ninguna cambia automáticamente el estado de la reserva ni requiere que el cliente confirme. El Operador no crea ni modifica el levantamiento ni la previsión inicial.

La previsión sirve para planificar y comunicar al cliente un coste preliminar. Debe distinguirse de consumo real, cargo definitivo y factura final. La reserva permanece en `pending` mientras se completa el levantamiento, se prepara y comparte la cotización y se espera la decisión del cliente. Solo una decisión explícita del cliente, registrada por el flujo autorizado, justifica la transición comercial correspondiente.

La previsión incluye:

- Mano de obra estimada y su desglose.
- Consumibles estimados, cantidades y coste unitario tomado del catálogo al generar la previsión.
- Subtotal por producto/material.
- Responsable de aportar cada material: Solux o cliente, definido individualmente por material.
- Ajustes manuales justificados según condiciones reales.
- Coste total previsto y precio preliminar al cliente, calculado según reglas comerciales.

Cada material previsto debe estar vinculado a un producto concreto del catálogo. Si no existe equivalente, el Ingeniero puede seleccionar manualmente un producto. El Ingeniero puede modificar cualquier cantidad prevista.

El catálogo debe permitir identificar productos que sean materiales de soporte. Para calcular la línea genérica de soporte, se utiliza el coste unitario más alto entre productos de soporte elegibles del catálogo. La previsión muestra una línea genérica, por ejemplo «Material de soporte: 8 m», sin seleccionar anticipadamente si será angular, pulling, viga u otro soporte equivalente. Si no hay productos de soporte elegibles, el Ingeniero debe resolver la selección manualmente; no se debe inventar un coste.

### 6.0. Levantamiento técnico persistente

El levantamiento técnico es independiente de la previsión calculada y de la cotización. Sus datos deben guardarse en `public.reservation_technical_surveys`, vinculados por `reservation_id`, como objeto JSON estructurado. No deben conservarse únicamente en estado temporal de la pantalla Android.

El formulario actual incluye, como mínimo:
- Número de paneles `N`, tomado del presupuesto de mano de obra.
- La cantidad de bases para las fórmulas de previsión es `N`; no se solicita como dato independiente.
- Tipo de techo.
- Requiere soldadura.
- Existencia de viga de apoyo cuando el tipo de techo lo requiera.

Los campos deben cargarse al reabrir la reserva y permitir guardar cambios sin generar previsión ni modificar el estado. La generación de previsión consume los datos guardados del levantamiento; no debe depender de valores temporales que se pierdan al cerrar la pantalla.

El levantamiento puede guardarse y actualizarse mientras la reserva esté en `pending` o `confirmed`, una vez completos los campos obligatorios del formulario. Requiere Ingeniero responsable y permisos `jobs.forecast.write` y `jobs.budget.write`. Al iniciar ejecución (`in_progress`) queda bloqueado para edición como levantamiento previo; necesidades posteriores se registran en consumo real. Reservas `completed` y `cancelled` son inmutables.

La tabla permite lectura de equipo; escritura exclusivamente mediante RPC con validación de permisos, asignación y estado. Guardar el levantamiento no confirma la reserva, no crea cargos y no registra consumo real.

### 6.1. Cotización compartible

La cotización prevista es un documento preliminar para el cliente. No constituye precio definitivo, compromiso de precio ni factura.

Contenido mínimo:

- Identificación de cliente y reserva/trabajo.
- Materiales consumibles previstos, con descripción de producto, cantidad estimada, precio unitario y subtotal por producto.
- Mano de obra estimada.
- Coste total previsto y precio preliminar al cliente.

El documento debe permitir incluir u omitir el desglose detallado de materiales y mano de obra según lo solicitado por el cliente durante la concepción inicial. El importe total previsto siempre debe aparecer. Si el cliente solicita el desglose, se incluyen las líneas, cantidades, precios unitarios y subtotales de materiales, además del detalle de mano de obra.

La cotización debe incluir una advertencia visible y explícita: importes, cantidades y alcance son estimados y pueden cambiar según demanda y consumo real de materiales, comportamiento de materiales durante el montaje, complejidad del montaje, condiciones detectadas y exigencias técnicas del proceso. El documento no debe presentar la estimación como precio definitivo.

La cotización se genera como PDF desde Android y puede compartirse desde el sistema mediante email, WhatsApp, Messenger y Telegram, usando los destinos disponibles en el dispositivo. El sistema debe permitir generar y compartir el documento; no se presupone que cada plataforma tenga una API de envío integrada ni que el envío haya ocurrido sin confirmación del proveedor.

Admin e Ingeniero responsable pueden generar, modificar y compartir cotizaciones directamente, sin aprobación previa. El Operador no tiene estos permisos.

Registrar como mínimo autor, fecha de generación/actualización y destinatario o destino de cada acción de compartir cuando esté disponible. La cotización vigente debe permanecer vinculada a `reservation_id`.

### 6.2. Sustitución de cotización

Cuando una cotización se modifica, el sistema genera una nueva versión y sustituye la anterior. Se conserva únicamente la versión vigente; las versiones anteriores y sus documentos dejan de estar disponibles en el sistema. No implementar historial de versiones anteriores ni restauración de una cotización sustituida.

La sustitución de cotización no debe borrar ni alterar la previsión y los registros operativos subyacentes, consumos reales, mano de obra registrada, cierres o facturas. La cotización vigente debe reflejar los datos estimados actuales.

### 6.3. Separación de previsión y ejecución

El Ingeniero responsable concibe y modifica la previsión inicial. El Operador puede comunicar necesidades o cambios al Ingeniero, pero no crea ni modifica previsión inicial. Una vez iniciado el trabajo, el Operador puede registrar los consumibles adicionales o cambios necesarios en el registro de consumibles del trabajo, sujeto a permisos vigentes. Esos registros pertenecen al consumo real y pueden afectar al cálculo final.

Mientras el trabajo esté en `pending` o `confirmed`, el Ingeniero responsable puede corregir levantamiento, criterios y previsión del mismo trabajo sin cancelarlo ni crear otro. Una vez que el trabajo está en `in_progress`, no se modifica el levantamiento ni la previsión inicial por cambios sustanciales de alcance; las necesidades adicionales se registran en consumibles reales del trabajo. Si se actualiza la cotización antes de iniciar ejecución, se sustituye el documento vigente según 6.2.

Los materiales previstos no se convierten automáticamente en consumo real. Solo consumos confirmados se incorporan al cierre y al cálculo final. Los materiales aportados por el cliente no se imputan como coste de Solux.

## 7. Reglas vigentes de previsión de materiales

La variable maestra es el número de paneles `N`. Se introduce una sola vez en el presupuesto de mano de obra. El levantamiento y las previsiones reutilizan ese valor; no solicitan cantidades duplicadas. La cantidad de bases para estas fórmulas es `N`.

### 7.1. Mano de obra y fabricación de bases

- Mano de obra de montaje: **20 USD × N**.
- Fabricación de bases: **10 USD × N**.
- No aplicar tarifas por volumen ni extrapolar tramos no confirmados.

### 7.2. Materiales consumibles

- Expansores: **2 × N + 2** unidades.
- Tornillos de panel: **4 × N** unidades.
- Tornillos de bases: cantidades confirmadas:
  - N=1: 16 unidades.
  - N=2: 20 unidades.
  - N=3: 28 unidades.
  - N=4: 32 unidades.
  - N=5: 40 unidades.
- Para N mayor que 5, la cantidad de tornillos de bases queda sin definir. No extrapolar ni generar cantidad automática; requiere ajuste manual confirmado.
- Material de soporte: **4 m × N**.
- Discos de corte: redondear hacia arriba **metros de soporte / 3**.

### 7.3. Cálculo, catálogo y ajustes

Android calcula estas cantidades automáticamente desde `N` y las muestra siempre en el panel de previsión, incluso en modo de solo lectura para otros roles del equipo. La escritura y vinculación de productos quedan limitadas al Ingeniero responsable con permisos. La vista calculada no depende de guardar la previsión ni de un botón de cálculo independiente; tampoco vuelve a solicitar `N`. Para persistir una línea con coste, debe vincularse a un producto activo compatible del catálogo.

El coste unitario se toma del catálogo al generar la previsión. Si no existe producto compatible, el Ingeniero debe seleccionar una equivalencia válida; nunca asignar precio inventado.

Cada línea conserva cantidad calculada y cantidad final. Un ajuste manual no sobrescribe el cálculo original. Registrar autor, fecha y motivo del ajuste. Al cambiar `N`, recalcular cantidad calculada y conservar el ajuste manual hasta que el Ingeniero lo retire o actualice explícitamente.

### 7.4. Alcance

Estas reglas sustituyen fórmulas previas de expansores, tornillos y soporte. No aplicar reglas de tipo de techo, soldadura ni multiplicadores por paneles adicionales a estos cálculos, salvo nueva decisión de negocio documentada.

La previsión no determina consumo real ni genera cargos. Los materiales aportados por el cliente no se imputan como coste Solux. El Operador registra necesidades adicionales como consumo real durante ejecución, sin modificar previsión inicial.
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

El PDF Android debe respetar el formato de factura emitido por el back office web. Los documentos pueden tener contenido distinto según sean cotización prevista, reporte parcial o factura final, pero deben mantener identidad visual y criterios comunes.

## 10. Funcionamiento sin conexión y sincronización

Las operaciones de Android deben poder continuar sin conexión:

- Crear y guardar reservas/trabajos localmente.
- Preparar y editar previsiones y cotizaciones.
- Registrar consumos y materiales aportados por el cliente.
- Generar y conservar documentos PDF locales.
- Generar documentos disponibles para compartir sin conexión.
- Encolar operaciones pendientes y sincronizarlas al recuperar conectividad.

La sincronización debe preservar identificadores, orden lógico, autoría e idempotencia. Los reintentos no deben crear trabajos, consumos ni cargos duplicados. Los conflictos deben detectarse y resolverse sin sobrescribir silenciosamente datos confirmados. Para cotizaciones, aplicar la regla de sustitución de 6.2; no conservar versiones anteriores.

La factura final solo puede considerarse confirmada cuando exista un cierre válido. Si el cierre está pendiente de sincronización, el documento local debe identificarse como pendiente/no confirmado y no presentarse como factura final confirmada.

## 11. Responsabilidad del back office

El back office es principalmente administrativo: cuentas, soporte, supervisión y resúmenes operativos. El Administrador puede consultar todos los trabajos y gestionar asignaciones y cotizaciones previstas según permisos explícitos, pero no obtiene permisos operativos de modificación por defecto. Los usuarios legacy support y sales conservan lectura administrativa global cuando no tienen rol operativo; no pueden modificar trabajos. Las modificaciones operativas corresponden al Ingeniero responsable o, para consumibles reales y cantidades, a Operadores asignados. Toda plataforma debe respetar las mismas políticas de tarifas, descuentos, previsiones, cotizaciones, consumos, cierre y semántica financiera.

No debe recalcular o reinterpretar un trabajo con reglas distintas a las de Android. Las correcciones administrativas deben conservar autoría, motivo e historial.

## 12. Criterios de implementación

- Mantener una única definición funcional de cada regla para Android y web.
- Separar previsión, cotización prevista, consumo real, cierre, cargo y pago.
- Persistir desglose de cálculos y valores aplicados para poder explicar y reproducir presupuestos y cierres. Para cotización, conservar solo el documento vigente y sus metadatos; no conservar versiones sustituidas.
- Versionar las reglas de tarifas y materiales. Un trabajo debe conservar la versión y los valores utilizados al presupuestarlo; cambios futuros de tarifas no deben alterar silenciosamente trabajos existentes.
- Validar permisos en backend, no únicamente en UI.
- Probar límites de tarifas, descuentos, cantidades, redondeos, funcionamiento offline, reintentos y conflictos.
- No cambiar reglas empresariales por inferencia técnica. Toda regla no definida debe quedar identificada y resolverse antes de automatizarla.


## 7.5. Monedas y previsión cambiaria

- Los consumibles adquiridos en el mercado interno se registran y presupuestan en CUP. Los precios de catálogo y costes unitarios de previsión conservan CUP como moneda de origen.
- Mano de obra y demás factores cuyo precio se establezca en USD permanecen en USD. No convertir ni sobrescribir sus importes de origen.
- La tasa de referencia es CUP por 1 USD, obtenida de Directorio Cubano (DIRECTORIO_CUBANO). Conversión CUP a USD: dividir por tasa. Conversión USD a CUP: multiplicar por tasa.
- Cada informe de previsión/cotización captura tasa, fecha y fuente al generarse. El desglose presenta importe original y equivalente convertido; subtotales identifican moneda.
- La tasa capturada es inmutable para ese documento. No reutilizarla como tasa de factura final.
- La previsión es exclusivamente estimativa. No constituye precio final, factura, deuda, cargo ni compromiso de cobro.
- El documento debe advertir que el importe final puede variar por consumo real, alcance y condiciones técnicas, además de variaciones cambiarias.
- Recomendar facturar en USD los factores cuyo precio de origen sea USD para evitar incidencias por conversión.
- La factura final se calcula al confirmar cierre, con cantidades y costes reales. Captura una tasa nueva vigente en ese momento, independiente de la previsión. La factura conserva importes de origen y equivalentes calculados con su propio snapshot.
- Si no se obtiene una tasa válida y actual para generar un documento con equivalencias, no presentar equivalencias calculadas con una tasa antigua como actuales. No convertir usando tasa cero, nula ni implícita.

## 13. Catálogo de consumibles y reportes de precios

- Administrador, Ingeniero y Operador pueden consultar el catálogo de consumibles desde Android.
- Los tres roles pueden registrar nuevos consumibles. Cada registro conserva nombre, SKU opcional, categoría, unidad, descripción, coste inicial en CUP, estado y autor.
- Consumibles y reportes de precios del mercado interno se expresan exclusivamente en CUP. No aceptar USD en estos registros.
- Los tres roles pueden registrar avistamientos de precio asociados a un consumible concreto. Cada reporte conserva precio CUP, fecha y hora automática, lugar como texto libre (por ejemplo, «Mercado La Barriada 43»), vendedor/proveedor opcional, autor, notas y evidencia opcional. No se solicita ni almacena ubicación geográfica exacta.
- El sistema mantiene en el producto el máximo histórico de precio reportado, actualizado transaccionalmente al insertar un avistamiento. Es un valor de referencia conservadora, no un precio de compra confirmado.
- Los reportes son históricos y append-only: registrar un nuevo precio no sobrescribe reportes anteriores.
- El coste base de catálogo, los avistamientos y el coste real aplicado son datos distintos. Registrar un avistamiento no modifica el coste base del catálogo ni previsiones ya guardadas.
- Al crear o regenerar una previsión, el coste unitario de referencia será el mayor precio reportado disponible para ese consumible. Si no existen reportes, se utilizará el coste base del catálogo. La previsión guarda una copia del precio elegido; reportes posteriores no alteran previsiones existentes.
- El máximo reportado se usa únicamente como referencia de peor escenario para previsión/cotización. No debe copiarse automáticamente al consumo real ni a la factura final.
- El Operador registra cantidades de consumo real; no fija el precio final de compra ni modifica costes unitarios.
- Durante el cierre, el Ingeniero responsable selecciona/valida el precio unitario real aplicable a cada consumible utilizado. Ese precio puede diferir del máximo reportado y determina el coste y cargo final, según ajuste comercial aplicado. El cierre conserva ese precio en su snapshot financiero.
- Los reportes son append-only para usuarios autenticados: no se editan ni eliminan; un dato incorrecto se corrige mediante un nuevo avistamiento.
- Backend aplica permisos mediante RLS. La interfaz Android no sustituye autorización backend.


## 14. Auditoría de implementación Android y back office Svelte

**Base de auditoría:** rama `ui-updates`, commit `be5c74178fbcaaca1e46f5b5fe325a071d24488a`. Revisión estática del código y de las migraciones versionadas; no equivale a pruebas de ejecución ni validación visual. Los estados siguientes describen código localizado, no despliegues ni migraciones aplicadas en un entorno.

### 14.1. Monedas y tipos de cambio: estado Android

Android ya contiene una implementación funcional de consulta de tasas:

- Módulo `features/exchange` con DTO, mapper, entidad, DAO Room, repositorio, casos de uso e inyección.
- Fuente `DIRECTORIO_CUBANO`, endpoint `https://widgets.directoriocubano.info/api/tasas`.
- Lee referencias USD/CUP y EUR/CUP; valida que ambas sean positivas.
- Repositorio offline-first: consulta remota y guarda la tasa del día en Room; si falla la red, devuelve el último valor cacheado.
- `GetFreshExchangeUseCase` permite exigir consulta remota. El cierre usa esta vía y transmite tasa, fecha y fuente a la RPC.
- La cotización Android presenta materiales en CUP, mano de obra en USD, equivalentes y metadatos de tasa. La migración 047 exige snapshot de tasa en los datos de cotización.
- La migración 048 convierte consumos reales CUP a USD al cerrar, conserva importes originales y equivalentes, y exige snapshot válido de cierre independiente del snapshot de previsión.
- La UI de previsión de consumibles muestra CUP; mano de obra permanece en USD.

**Brechas técnicas Android detectadas:**

1. La entidad `CupExchange` almacena tasas como `Float`; cálculos financieros y snapshots deben usar `BigDecimal`/decimal exacto de extremo a extremo. Evitar introducir errores binarios antes de redondear.
2. La caché usa una clave fija de tasa actual. Debe distinguir claramente tasa disponible para consulta informativa y tasa válida para emitir documento. Una tasa cacheada no puede presentarse como vigente ni satisfacer una operación que exige tasa fresca.
3. El cierre exige red y tasa fresca en `JobCloseoutViewModel`. Esto entra en tensión con la política offline-first. Definir y probar comportamiento: permitir preparar cierre local pendiente con snapshot previamente obtenido dentro de la ventana aceptada, o bloquear cierre hasta recuperar conexión. Nunca confirmar factura/cierre remoto sin validación backend.
4. Verificar que el PDF de cotización y factura final muestre siempre moneda original, equivalente, tasa, fecha y fuente; verificar redondeo idéntico entre UI, PDF y backend.
5. Añadir pruebas de tasa ausente, cero, negativa, antigua, futura, error HTTP, respuesta incompleta, fallback offline y diferencias de redondeo. La falta de tasa válida debe impedir generar equivalencias como si fueran actuales.
6. Verificar persistencia y replay del snapshot cambiario en la cola offline: tasa, timestamp, fuente e identificador de operación deben conservarse sin sustituirse por la tasa del momento de sincronización.

### 14.2. Monedas: brecha de paridad en back office Svelte

La implementación Svelte localizada no está alineada con migraciones 047/048 ni con la implementación Android:

- `JobCloseoutPanel.svelte` calcula y presenta todos los importes mediante `Intl.NumberFormat` con moneda USD, incluidos costes y cargos de materiales.
- Su llamada `closeJob` no consulta tasa ni envía `p_exchange_rate`, `p_exchange_rate_at` o `p_exchange_rate_source`.
- `reservation-work-remote-datasource.ts` invoca `close_reservation_job` con los argumentos antiguos. La migración 048 exige snapshot para la firma nueva y mantiene overload antiguo que falla con `valid_fresh_exchange_snapshot_required`. Por tanto, el cierre Svelte está desactualizado y no es compatible con el contrato actual de backend.
- El flujo Svelte de cierre carga materiales y mano de obra, pero no incorpora al modelo consultado los campos cambiarios ni los equivalentes USD del cierre.
- En las rutas/componentes Svelte localizados no se encontró un módulo equivalente a `features/exchange` ni un flujo de cotización preliminar con snapshot comparable al Android. No asumir que existe sin localizar implementación adicional.

**Trabajo requerido en Svelte:**

1. Crear servicio de tasas compartido por los flujos financieros: fuente, validación, fecha, caché informativa y consulta fresca.
2. Adaptar cierre Svelte al contrato de migración 048; obtener tasa fresca, transmitir snapshot completo y manejar explícitamente errores de tasa.
3. Actualizar DTO, repositorio y modelos de cierre para leer `material_cost_usd`, `materials_charge_usd`, `exchange_rate`, `exchange_rate_at` y `exchange_rate_source`.
4. Mostrar costes/precios de consumibles en CUP y equivalentes USD; mostrar mano de obra en USD. El total final y margen deben usar la semántica definida por política y backend, no sumar monedas incompatibles.
5. Adaptar factura Svelte: conservar valor original CUP, equivalente USD, snapshot de cierre y total final USD; indicar que cargo no equivale a pago.
6. Implementar cotización preliminar Svelte solo si el back office debe crearla/editarla según permisos. Debe guardar snapshot independiente, mostrar doble moneda y respetar sustitución de cotización vigente, sin historial de versiones.
7. No duplicar fórmulas ni reglas entre plataformas. Compartir contrato y casos de prueba para conversiones, redondeo, snapshots y errores.

### 14.3. Pendientes Android por área

**Prioridad crítica — cierre y trazabilidad financiera**

- Incorporar selección/validación del precio unitario real CUP por consumible durante cierre, por Ingeniero responsable. No copiar automáticamente máximo reportado ni coste de previsión.
- Persistir ese precio real en `reservation_materials.unit_cost` o modelo de cierre equivalente, con actor, fecha y snapshot. Verificar RPC de cierre, RPC de registro de consumo, repositorio, Room y replay offline.
- Mostrar por línea cantidad real, precio unitario real CUP, subtotal CUP, equivalente USD al snapshot de cierre y ajuste comercial aplicado.
- Asegurar que factura final y cargo financiero se derivan de esos precios reales confirmados, no del coste máximo reportado ni de previsión.
- Completar auditoría de ajustes manuales de cantidades: `calculated_quantity`, `manual_quantity`, `final_quantity`, `adjusted_by`, `adjusted_at` y `adjustment_reason` en backend y Room. Al cambiar N, recalcular solo cantidades calculadas.

**Prioridad alta — levantamiento técnico y previsión**

- Integrar UI persistente de levantamiento técnico en `JobDetailScreen`. El árbol Android contiene entidad, datasource y repositorio `ReservationTechnicalSurvey`, pero no pantalla/panel Compose identificable que permita capturar, consultar y editar el levantamiento.
- Vincular N al presupuesto de mano de obra; no solicitar número de bases independiente.
- Cargar datos guardados al abrir trabajo; guardar levantamiento de forma independiente de previsión, cotización y estado.
- Aplicar bloqueo de edición al entrar en `in_progress`; permitirlo en `pending` y `confirmed`, sujeto a Ingeniero responsable y grants.
- Hacer que el cálculo consuma datos persistidos, no estado temporal de pantalla.
- Verificar fórmulas, ajustes manuales, vinculación obligatoria de productos activos y snapshot de coste de catálogo. Mantener pruebas para N mayor que cinco sin extrapolar tornillos de bases.

**Prioridad alta — reportes y documentos**

- Implementar reporte parcial durante `in_progress`: materiales previstos, consumidos y aportados por cliente; sin cierre, cambio de estado ni cargo final. PDF local, compartir y copiar resumen.
- Verificar factura final descargable/compartible solo tras cierre confirmado. Documento local de cierre pendiente de sincronización debe identificarse como no confirmado.
- Validar identidad visual y semántica de cotización, reporte parcial y factura final frente a documentos Svelte.
- Confirmar que compartir cotización registra intento/canal/destinatario, sin declarar entrega confirmada por Android Sharesheet.

**Prioridad alta — operación y datos offline**

- Completar persistencia Room y sincronización idempotente de levantamiento, cantidades auditadas, precio real de consumibles, cotización vigente y snapshots cambiarios.
- Resolver conflictos sin sobrescribir datos confirmados. Revalidar rol, asignación, estado y grants en backend durante replay.
- Probar creación de reserva, previsión, cotización, consumo, cierre y documentos sin conexión; separar guardado local, sincronización y confirmación remota.
- Comprobar que trabajos `completed` y `cancelled` no admitan cambios operativos y financieros.

**Prioridad media — pantallas y paridad funcional**

- Completar pruebas de navegación y estados en listas/detalles, formularios de catálogo, proyectos, consumibles, finanzas y cuenta.
- Verificar que permisos backend y UI coincidan por rol y asignación. Admin puede crear reservas y gestionar cotizaciones, pero no recibe permisos operativos implícitos.
- Completar pruebas de accesibilidad, teclado, diálogos, scroll y ventanas compact/medium/expanded. Validar en dispositivo real; CI no sustituye validación visual.
- Alinear back office con visibilidad compartida y restricciones de escritura definidas en secciones 2 y 11.

### 14.4. Orden recomendado de ejecución

1. Cerrar brecha de precio real CUP y snapshot financiero de cierre en Android/backend.
2. Completar levantamiento técnico persistente y auditoría de cantidades.
3. Terminar reportes parciales y verificación de factura final.
4. Completar pruebas offline/replay para todas las operaciones financieras.
5. Implementar paridad cambiaria Svelte y corregir incompatibilidad de cierre con migración 048.
6. Completar validación visual, accesibilidad y pruebas de aceptación por rol/plataforma.

**Criterio de finalización:** Android y Svelte deben producir los mismos importes, snapshots, estados y restricciones para una misma reserva. Las diferencias de interfaz no pueden cambiar moneda de origen, tasa aplicada, reglas de redondeo, permisos ni semántica de previsión, cargo y pago.

### 14.5. Alineación cambiaria Svelte con Android — implementada parcialmente

**Implementado en `ui-updates`:**

- El cierre Svelte consulta `https://widgets.directoriocubano.info/api/tasas`, igual que Android.
- Valida respuesta correcta y tasas USD/CUP y EUR/CUP positivas; rechaza tasa ausente, futura o con antigüedad superior a 24 horas.
- Conserva fecha/hora original del proveedor y fuente `DIRECTORIO_CUBANO`; no sustituye timestamp por hora local de consulta.
- Envía a `close_reservation_job` los argumentos `p_confirm_materials`, `p_exchange_rate`, `p_exchange_rate_at` y `p_exchange_rate_source`, compatibles con migración 048.
- Consulta y muestra snapshots de cierre: `material_cost_usd`, `materials_charge_usd`, `exchange_rate`, `exchange_rate_at`, `exchange_rate_source`.
- Cálculo del cierre: materiales CUP convertidos a USD con snapshot; mano de obra y cargos adicionales en USD; total y margen en USD.
- UI de cierre e impresión de factura muestran materiales en CUP, equivalentes USD, tasa, fecha y fuente. Total final permanece USD.
- Botón de cierre queda bloqueado si no se pudo obtener tasa fresca.
- DTO de dominio y repositorio Svelte actualizados para transmitir snapshot y leer columnas cambiarias.

**Pendiente de completar y validar:**

1. Extraer consulta/validación cambiaria a servicio reutilizable Svelte, con caché informativa separada de tasa fresca para operaciones.
2. Alinear interpretación de zona horaria del timestamp del proveedor entre Android, navegador y PostgreSQL. La fecha/hora se transmite sin normalizar, como Android; validar comportamiento real del cast `timestamptz` en staging.
3. Añadir pruebas unitarias de parser, vigencia, conversiones, redondeo y escenarios HTTP; pruebas de integración de RPC.
4. Revisar el PDF/impresión de factura en navegador y confirmar que cada línea CUP tenga subtotal equivalente USD cuando corresponda.
5. Alinear vistas de Finanzas para que cada operación se presente según su campo `currency`; importes USD de nómina, gastos, pagos y cargos no deben confundirse con costes CUP de consumibles.
6. Implementar cotización preliminar Svelte con snapshot independiente si Admin/Engineer deben gestionarla desde back office.
7. Verificar en staging que el cierre web funcione con migración 048 aplicada y que overload antiguo continúe rechazando llamadas sin snapshot.

**Estado:** código actualizado; no se ejecutó build, suite de pruebas ni cierre real contra staging. No afirmar paridad completa hasta superar esas verificaciones.

### 14.6. Alineación cambiaria, Finanzas y cotizaciones Svelte

**Implementado en código:**

- Servicio compartido `src/infrastructure/currency/exchange-rate.service.ts`: endpoint y fuente `DIRECTORIO_CUBANO`, parser de USD/CUP y EUR/CUP, validación positiva, snapshot tipado, conversión CUP/USD, redondeo a dos decimales y caché informativa en memoria.
- Operaciones documentales consultan tasa remota fresca. La caché no satisface generación de cotización ni cierre.
- Timestamp con zona explícita conserva instante. Timestamp local sin offset se interpreta en `America/Havana`, se normaliza a ISO UTC antes de persistir y se rechazan fechas inválidas, futuras, antiguas (>24 h) y horas locales inexistentes por cambio horario.
- Cierre Svelte reutiliza servicio compartido. Guarda snapshot propio al cerrar y presenta costes de materiales CUP, equivalentes USD, mano de obra USD, total USD y metadatos de tasa.
- Finanzas agrupa operaciones, cargos, pagos, compras, nómina, gastos e informes por moneda de origen. Resumen consulta operaciones paginadas y calcula saldos pendientes por cargo; no suma CUP y USD ni aplica conversión implícita.
- DTO y dominio de pagos conservan moneda. Cobros parciales se comparan con cargo de misma moneda.
- Cotización preliminar Svelte integrada en detalle de reserva para Admin/Engineer. Carga previsión desde `admin_get_business_estimate`, permite ajustar precios de materiales CUP y mano de obra USD, guarda mediante `save_reservation_quotation` con snapshot independiente y actualiza la cotización vigente sin versionado.
- Cotización presenta importes originales, equivalentes, tasa, fecha, fuente y advertencia de carácter preliminar. Impresión del documento y distribución por Email/WhatsApp registran intento mediante `record_reservation_quotation_share`; no se afirma entrega confirmada.
- Pruebas Vitest añadidas para parser, zona horaria Cuba, offset explícito, horario de verano, milisegundos, fechas inválidas/futuras/antiguas, tasas incompletas, HTTP, conversiones y mapeo de moneda en Finanzas.

**Límites de verificación:**

- No se modificaron ni aplicaron migraciones, permisos o políticas RLS.
- CI GitHub Actions aprobó `npm run check`, `npm run test` y `npm run build` en commit `ba0353e3c106e65adc9facc50a678a25d4325943` (svelte-check: 0 errores; 25 warnings preexistentes).
- La consulta directa paginada de `financial_operations` requiere confirmar en staging que RLS permite a Admin consultar todas las operaciones del periodo y pagos asociados.
- La interpretación de timestamps locales usa zona IANA `America/Havana`; debe compararse con timestamp real entregado por Directorio Cubano y cast `timestamptz` de PostgreSQL.
- La cotización web imprime desde navegador; distribución registra intento y abre cliente Email/WhatsApp, pero no adjunta PDF automáticamente ni confirma entrega.

**Criterio de aceptación pendiente:** ejecutar suite, chequeo Svelte/TypeScript y build; validar en staging lectura financiera paginada, generación/sustitución de cotización, snapshot 047 y cierre compatible con migración 048; comparar importes y timestamp con Android.


## 15. Restricciones de cotización por estado

- La cotización preliminar solo puede crearse, modificarse o sustituirse cuando la reserva esté en `pending` o `confirmed`.
- Compartir o registrar un intento de distribución también requiere estado `pending` o `confirmed`. Las reservas `in_progress`, `completed` y `cancelled` no admiten cambios ni distribución de cotización.
- En estados no permitidos, la cotización existente permanece disponible en modo de solo lectura para consulta e impresión; no se habilitan controles de edición ni acciones de compartir.
- La interfaz Android y Svelte aplica la restricción, pero la garantía corresponde al backend: las RPC de guardado y distribución bloquean la fila de reserva y validan el estado dentro de la misma transacción para evitar carreras con cambios de estado.
- Una cotización guardada antes de iniciar ejecución no se modifica ni comparte después de pasar a `in_progress`. Los cambios de alcance durante ejecución se registran mediante los flujos de consumo real y cierre, no alterando la cotización preliminar.


### Cierre financiero y moneda de factura

- Al cerrar, Android debe consultar tasa de red DIRECTORIO_CUBANO y enviar valor CUP/USD, fecha y fuente a RPC transaccional. No se admite tasa local antigua ni cierre sin snapshot válido.
- RPC conserva `material_cost` y `materials_charge` en CUP; persiste `material_cost_usd`, `materials_charge_usd` y snapshot cambiario. `total_charge`, margen, mano de obra, cargos adicionales y `financial_operations.amount` quedan en USD.
- Conversión de consumos reales: `importe_CUP / exchange_rate`. Redondeo monetario a 2 decimales en servidor.
- Snapshot de cierre es inmutable y se usa para reconstruir factura PDF en cualquier dispositivo. No consultar tasa nueva al regenerar factura.
- Facturas de cierres históricos sin snapshot cambiario no deben inventar equivalencias ni reutilizar tasa de previsión; conservar PDF ya emitido si existe y bloquear reconstrucción si no existe.
