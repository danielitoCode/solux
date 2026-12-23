-- psql como postgres. IDs de fixtures se suministran con -v.
\set ON_ERROR_STOP on
begin;
set local role authenticated;
select set_config('request.jwt.claim.sub', :'admin_uid', true);
select set_config('request.jwt.claims', jsonb_build_object('sub', :'admin_uid', 'role', 'authenticated')::text, true);
select set_config('solux.test.linked_operation_id', :'linked_operation_id', true);
select set_config('solux.test.other_linked_operation_id', :'other_linked_operation_id', true);
select set_config('solux.test.unlinked_operation_id', :'unlinked_operation_id', true);
select set_config('solux.test.team_reservation_id', :'team_reservation_id', true);
do $$
begin
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.linked_operation_id')::uuid) then raise exception 'Admin no lee operación vinculada'; end if;
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.unlinked_operation_id')::uuid) then raise exception 'Admin no lee operación global'; end if;
  if not exists(select 1 from public.employees) then raise exception 'Admin no lee empleados o fixture vacío'; end if;
  if not exists(select 1 from public.reservation_quotations where reservation_id=current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Admin no lee cotización'; end if;
  if not public.has_job_action_permission('jobs.quotation.write',current_setting('solux.test.team_reservation_id')::uuid) or not public.has_job_action_permission('jobs.quotation.share',current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Admin sin permisos de cotización'; end if;
  perform * from public.get_financial_summary_by_currency(now()-interval '30 days',now());
end;
$$;

reset role;
set local role authenticated;
select set_config('request.jwt.claim.sub', :'sales_uid', true);
select set_config('request.jwt.claims', jsonb_build_object('sub', :'sales_uid', 'role', 'authenticated')::text, true);
do $$
begin
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.unlinked_operation_id')::uuid) then raise exception 'Sales backoffice no lee operación global'; end if;
  if not exists(select 1 from public.employees) then raise exception 'Sales backoffice no lee empleados'; end if;
  if not exists(select 1 from public.reservation_quotations where reservation_id=current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Sales backoffice no lee cotización'; end if;
  if public.has_job_action_permission('jobs.quotation.write',current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Sales backoffice obtuvo permiso de cotización'; end if;
  perform * from public.get_financial_summary_by_currency(now()-interval '30 days',now());
end;
$$;

reset role;
set local role authenticated;
select set_config('request.jwt.claim.sub', :'engineer_uid', true);
select set_config('request.jwt.claims', jsonb_build_object('sub', :'engineer_uid', 'role', 'authenticated')::text, true);
do $$
begin
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.linked_operation_id')::uuid) then raise exception 'Engineer no lee operación de su trabajo'; end if;
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.other_linked_operation_id')::uuid) then raise exception 'Engineer no tiene lectura financiera de equipo'; end if;
  if exists(select 1 from public.financial_operations where id=current_setting('solux.test.unlinked_operation_id')::uuid) then raise exception 'Engineer lee operación global'; end if;
  if exists(select 1 from public.employees) or exists(select 1 from public.financial_settings) then raise exception 'Engineer accede a datos globales de finanzas'; end if;
  if not exists(select 1 from public.reservation_quotations where reservation_id=current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Engineer no lee cotización'; end if;
  if not public.has_job_action_permission('jobs.quotation.write',current_setting('solux.test.team_reservation_id')::uuid) or not public.has_job_action_permission('jobs.quotation.share',current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Engineer sin permisos de cotización'; end if;
  begin
    perform * from public.get_financial_summary_by_currency(now()-interval '30 days',now());
    raise exception 'Engineer ejecutó informe global';
  exception when others then if sqlerrm<>'forbidden' then raise; end if;
  end;
  begin
    insert into public.financial_operations(operation_key,operation_type,amount,currency,category,description)
    values ('rls-denied-'||auth.uid()::text,'other',1,'USD','test','RLS test');
    raise exception 'Engineer insertó operación directamente';
  exception when insufficient_privilege then null;
  end;
end;
$$;

reset role;
set local role authenticated;
select set_config('request.jwt.claim.sub', :'operator_uid', true);
select set_config('request.jwt.claims', jsonb_build_object('sub', :'operator_uid', 'role', 'authenticated')::text, true);
do $$
begin
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.linked_operation_id')::uuid) then raise exception 'Operator no lee operación de su trabajo'; end if;
  if not exists(select 1 from public.financial_operations where id=current_setting('solux.test.other_linked_operation_id')::uuid) then raise exception 'Operator no tiene lectura financiera de equipo'; end if;
  if exists(select 1 from public.financial_operations where id=current_setting('solux.test.unlinked_operation_id')::uuid) then raise exception 'Operator lee operación global'; end if;
  if exists(select 1 from public.employees) or exists(select 1 from public.financial_settings) then raise exception 'Operator accede a datos globales de finanzas'; end if;
  if not exists(select 1 from public.reservation_quotations where reservation_id=current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Operator no lee cotización'; end if;
  if public.has_job_action_permission('jobs.quotation.write',current_setting('solux.test.team_reservation_id')::uuid) or public.has_job_action_permission('jobs.quotation.share',current_setting('solux.test.team_reservation_id')::uuid) then raise exception 'Operator obtuvo permisos de cotización'; end if;
  begin
    perform * from public.get_financial_summary_by_currency(now()-interval '30 days',now());
    raise exception 'Operator ejecutó informe global';
  exception when others then if sqlerrm<>'forbidden' then raise; end if;
  end;
  begin
    insert into public.financial_operations(operation_key,operation_type,amount,currency,category,description)
    values ('rls-denied-'||auth.uid()::text,'other',1,'USD','test','RLS test');
    raise exception 'Operator insertó operación directamente';
  exception when insufficient_privilege then null;
  end;
end;
$$;

reset role;
update public.profiles
set role='sales', operational_role=null
where id=:'sales_simulation_uid';
set local role authenticated;
select set_config('request.jwt.claim.sub', :'sales_simulation_uid', true);
select set_config('request.jwt.claims', jsonb_build_object('sub', :'sales_simulation_uid', 'role', 'authenticated')::text, true);
do $
begin
  if public.current_user_role() <> 'sales' or public.current_operational_role() is not null then
    raise exception 'Sales backoffice fixture no simula role/operational_role esperados';
  end if;
  if not exists(select 1 from public.employees) then raise exception 'Sales backoffice no lee empleados o fixture vacío'; end if;
  if not exists(select 1 from public.financial_settings) then raise exception 'Sales backoffice no lee configuración financiera o fixture vacío'; end if;
  perform * from public.get_financial_summary_by_currency(now()-interval '30 days',now());
end;
$;

reset role;
set local role anon;
select set_config('request.jwt.claim.sub','',true);
select set_config('request.jwt.claims',jsonb_build_object('role','anon')::text,true);
do $$
begin
  if has_table_privilege('anon','public.financial_operations','SELECT') or has_table_privilege('anon','public.employees','SELECT') then raise exception 'Anon conserva privilegios SELECT financieros'; end if;
end;
$$;
rollback;
