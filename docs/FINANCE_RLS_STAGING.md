# Validación RLS financiera en Supabase staging

## Alcance

Migración 051:
- Admin y Support/Sales sin rol operativo: lectura financiera global.
- Engineer/Operator: lectura de operaciones, mano de obra, movimientos y cierres vinculados a trabajos accesibles.
- Engineer/Operator: sin lectura de empleados, configuración ni resumen global.
- Anon: sin lectura financiera.
- Sin escritura directa de operaciones financieras.
- Nuevo resumen servidor por moneda de origen; no convierte ni mezcla CUP/USD.

No cambia RPC de escritura ni permisos de cotizaciones. La lectura de reservation_quotations sigue limitada por RLS de reserva; escritura y distribución siguen validadas por jobs.quotation.write/share.

## Aplicar migración

Verificar historial remoto: migraciones 049 y 050 deben estar aplicadas antes de 051. Migración 048 se considera aplicada según confirmación del responsable.

Desde raíz del repo, con Supabase CLI enlazado al proyecto staging:

```powershell
supabase migration list
supabase db push --linked
```

Alternativa: ejecutar archivo 051 completo desde SQL Editor de staging. No ejecutar contra producción.

## Preparar fixtures

Usar perfiles activos de staging:
- Admin, operational_role NULL.
- Engineer asignado a una reserva.
- Operator asignado a esa misma reserva.
- Otra reserva del equipo, no asignada directamente a ambos.

No crear usuario Sales artificial. El script simula Sales backoffice dentro de la transacción: convierte temporalmente el perfil Engineer indicado en `sales_simulation_uid` a `role='sales', operational_role=NULL`; el `ROLLBACK` restaura el perfil y sus grants.

Seleccionar tres operaciones:
- linked_operation_id: operación ligada a reserva compartida.
- other_linked_operation_id: operación ligada a otra reserva.
- unlinked_operation_id: operación con reservation_id NULL.

Consultar perfiles y operaciones:

```sql
select id, role, operational_role from public.profiles where is_active order by role, operational_role;
select id, reservation_id, operation_type, currency from public.financial_operations where status='posted' order by occurred_at desc;
```

## Ejecutar pruebas automatizadas

Conectar psql como usuario postgres de staging. Pasar UUID reales; no guardar URL ni credenciales en repo.

```powershell
psql $env:SUPABASE_DB_URL `
  -v admin_uid="UUID_ADMIN" `
  -v sales_simulation_uid="UUID_ENGINEER" `
  -v engineer_uid="UUID_ENGINEER" `
  -v operator_uid="UUID_OPERATOR" `
  -v linked_operation_id="UUID_OPERACION_TRABAJO_COMPARTIDO" `
  -v other_linked_operation_id="UUID_OPERACION_OTRO_TRABAJO" `
  -v unlinked_operation_id="UUID_OPERACION_GLOBAL" `
  -v team_reservation_id="UUID_RESERVA_COMPARTIDA_CON_COTIZACION" `
  -f supabase/tests/finance_rls_staging.sql
```

El script simula JWT con claims locales, prueba lectura permitida/denegada y revierte transacción. `sales_simulation_uid` debe ser un perfil Engineer activo; se simula Sales backoffice al final, después de pruebas Engineer/Operator. `linked_operation_id` y `other_linked_operation_id` deben pertenecer a reservas distintas; ambos registros deben ser visibles por lectura team-wide.

## Verificación posterior

```sql
select tablename, policyname, cmd, roles, qual, with_check
from pg_policies
where schemaname='public'
  and tablename in ('financial_settings','employees','financial_operations','inventory_movements','job_labor','job_closeouts')
order by tablename, policyname;

select * from public.get_financial_summary_by_currency(date_trunc('month',now()),now()) order by currency;
```

Resultado esperado: políticas scoped y filas CUP/USD independientes. Admin y Sales backoffice pueden ejecutar informe; Engineer/Operator reciben forbidden.

## Estado de ejecución

Migración 051 aplicada en proyecto Supabase staging `tcwmardhrdappdpygyha`. Verificación remota: función RPC disponible con `search_path` vacío; SELECT revocado a `anon` en seis tablas; políticas scoped activas; resumen global devuelve importes por moneda sin mezclarlas. Pruebas de rol Admin, Engineer y Operator ejecutadas con claims JWT locales; Engineer/Operator reciben `forbidden` al invocar resumen global. Se verificó que Engineer/Operator no leen `employees` ni `financial_settings`, y conservan lectura de cierres vinculados. Sales backoffice validado sin crear perfil persistente: se transformó temporalmente el perfil Engineer dentro de una transacción y se verificó `role=sales`, `operational_role=NULL`, lectura de 3 empleados, 1 configuración financiera y ejecución del resumen (1 moneda devuelta); `ROLLBACK` restauró perfil original. No se ejecutó el script psql completo porque faltan fixtures de operaciones globales, segunda reserva y cotización.
