-- SOLUX: lectura financiera por ámbito y resumen seguro por moneda.
-- Requiere las políticas operativas de 033 y snapshots cambiarios de 047/048.
begin;
alter table public.financial_settings enable row level security;
alter table public.employees enable row level security;
alter table public.financial_operations enable row level security;
alter table public.inventory_movements enable row level security;
alter table public.job_labor enable row level security;
alter table public.job_closeouts enable row level security;

drop policy if exists "Staff read financial settings" on public.financial_settings;
drop policy if exists "Backoffice read financial settings" on public.financial_settings;
create policy "Backoffice read financial settings" on public.financial_settings for select to authenticated
using (public.current_user_role() = 'admin' or (public.current_operational_role() is null and public.current_user_role() in ('support','sales')));

drop policy if exists "Staff read employees" on public.employees;
drop policy if exists "Backoffice read employees" on public.employees;
create policy "Backoffice read employees" on public.employees for select to authenticated
using (public.current_user_role() = 'admin' or (public.current_operational_role() is null and public.current_user_role() in ('support','sales')));

drop policy if exists "Staff read financial operations" on public.financial_operations;
drop policy if exists "Scoped read financial operations" on public.financial_operations;
create policy "Scoped read financial operations" on public.financial_operations for select to authenticated
using (
  (reservation_id is not null and public.can_access_reservation_work(reservation_id))
  or (reservation_id is null and (
    public.current_user_role() = 'admin'
    or (public.current_operational_role() is null and public.current_user_role() in ('support','sales'))
  ))
);

drop policy if exists "Staff read inventory movements" on public.inventory_movements;
drop policy if exists "Scoped read inventory movements" on public.inventory_movements;
create policy "Scoped read inventory movements" on public.inventory_movements for select to authenticated
using (
  (reservation_id is not null and public.can_access_reservation_work(reservation_id))
  or (reservation_id is null and (
    public.current_user_role() = 'admin'
    or (public.current_operational_role() is null and public.current_user_role() in ('support','sales'))
  ))
);

drop policy if exists "Staff read job labor" on public.job_labor;
drop policy if exists "Assigned users read job labor" on public.job_labor;
create policy "Assigned users read job labor" on public.job_labor for select to authenticated
using (public.can_access_reservation_work(reservation_id));

drop policy if exists "Staff read job closeouts" on public.job_closeouts;
drop policy if exists "Assigned users read job closeouts" on public.job_closeouts;
create policy "Assigned users read job closeouts" on public.job_closeouts for select to authenticated
using (public.can_access_reservation_work(reservation_id));

revoke select on public.financial_settings, public.employees, public.financial_operations,
  public.inventory_movements, public.job_labor, public.job_closeouts from public, anon;
grant select on public.financial_settings, public.employees, public.financial_operations,
  public.inventory_movements, public.job_labor, public.job_closeouts to authenticated;

create or replace function public.get_financial_summary_by_currency(
  p_from timestamptz default date_trunc('month', now()),
  p_to timestamptz default now()
)
returns table (
  currency text, sales_gross numeric, managed_sales_commission numeric,
  customer_cash_in numeric, customer_refunds numeric, operating_expenses numeric,
  inventory_purchases numeric, labor_accrued numeric, employee_cash_out numeric,
  estimated_cash_flow numeric, unpaid_customer_charges numeric
)
language plpgsql security definer set search_path = public
as $$
declare
  v_from timestamptz := coalesce(p_from, date_trunc('month', now()));
  v_to timestamptz := coalesce(p_to, now());
begin
  if not (
    public.current_user_role() = 'admin'
    or (public.current_operational_role() is null and public.current_user_role() in ('support','sales'))
  ) then raise exception 'forbidden'; end if;
  if v_from > v_to then raise exception 'invalid_financial_report_range'; end if;

  return query
  with ops as (
    select fo.id, fo.operation_type, fo.amount, fo.currency, fo.metadata
    from public.financial_operations fo
    where fo.status = 'posted' and fo.occurred_at >= v_from and fo.occurred_at <= v_to
  ),
  totals as (
    select o.currency,
      coalesce(sum(o.amount) filter (where o.operation_type='customer_charge' and o.metadata->>'fulfillment_model' is distinct from 'managed_sale'),0)::numeric as sales_gross,
      coalesce(sum(o.amount) filter (where o.operation_type='managed_sale_commission'),0)::numeric as managed_sales_commission,
      coalesce(sum(o.amount) filter (where o.operation_type='customer_payment'),0)::numeric as customer_cash_in,
      coalesce(sum(o.amount) filter (where o.operation_type='customer_refund'),0)::numeric as customer_refunds,
      coalesce(sum(o.amount) filter (where o.operation_type='operating_expense'),0)::numeric as operating_expenses,
      coalesce(sum(o.amount) filter (where o.operation_type='purchase'),0)::numeric as inventory_purchases,
      coalesce(sum(o.amount) filter (where o.operation_type='labor_accrual'),0)::numeric as labor_accrued,
      coalesce(sum(o.amount) filter (where o.operation_type='employee_payment'),0)::numeric as employee_cash_out,
      coalesce(sum(case
        when o.operation_type in ('customer_payment','capital_contribution') then o.amount
        when o.operation_type in ('customer_refund','operating_expense','employee_payment','owner_withdrawal') then -o.amount
        else 0 end),0)::numeric as estimated_cash_flow
    from ops o group by o.currency
  ),
  unpaid as (
    select charge.currency,
      coalesce(sum(greatest(charge.amount-coalesce(paid.amount,0),0)),0)::numeric as unpaid_customer_charges
    from ops charge
    left join lateral (
      select sum(payment.amount)::numeric as amount
      from public.financial_operations payment
      where payment.related_operation_id=charge.id
        and payment.operation_type='customer_payment'
        and payment.status='posted'
        and payment.currency=charge.currency
    ) paid on true
    where charge.operation_type='customer_charge'
    group by charge.currency
  )
  select totals.currency, totals.sales_gross, totals.managed_sales_commission,
    totals.customer_cash_in, totals.customer_refunds, totals.operating_expenses,
    totals.inventory_purchases, totals.labor_accrued, totals.employee_cash_out,
    totals.estimated_cash_flow, coalesce(unpaid.unpaid_customer_charges,0)::numeric
  from totals left join unpaid on unpaid.currency=totals.currency
  order by totals.currency;
end;
$$;

revoke all on function public.get_financial_summary_by_currency(timestamptz,timestamptz) from public, anon;
grant execute on function public.get_financial_summary_by_currency(timestamptz,timestamptz) to authenticated;
comment on function public.get_financial_summary_by_currency(timestamptz,timestamptz) is
  'Informe financiero por moneda de origen. Admin y backoffice sin rol operativo; no convierte ni suma monedas.';
commit;
