-- Restrict preliminary quotation mutations and sharing to pending/confirmed reservations.
begin;

create or replace function public.save_reservation_quotation(
 p_reservation_id uuid,
 p_quotation_data jsonb,
 p_includes_breakdown boolean,
 p_recipient text default null
)
returns timestamptz
language plpgsql
security definer
set search_path=''
as $$
declare
 v_status public.reservation_status;
 v_updated_at timestamptz;
begin
 if p_reservation_id is null or p_quotation_data is null
    or jsonb_typeof(p_quotation_data)<>'object' then
   raise exception 'invalid_reservation_quotation_payload';
 end if;

 select r.status into v_status
 from public.reservations r
 where r.id=p_reservation_id
 for update;
 if not found then raise exception 'reservation_not_found'; end if;
 if v_status not in ('pending','confirmed') then
   raise exception 'reservation_quotation_state_forbidden';
 end if;
 if not public.has_job_action_permission('jobs.quotation.write',p_reservation_id) then
   raise exception 'job_action_forbidden: jobs.quotation.write';
 end if;

 insert into public.reservation_quotations(
   reservation_id,quotation_data,includes_breakdown,generated_by,updated_by,recipient
 )
 values (
   p_reservation_id,p_quotation_data,coalesce(p_includes_breakdown,false),
   auth.uid(),auth.uid(),nullif(btrim(p_recipient),'')
 )
 on conflict(reservation_id) do update set
   quotation_data=excluded.quotation_data,
   includes_breakdown=excluded.includes_breakdown,
   updated_by=auth.uid(),
   recipient=excluded.recipient,
   last_shared_via=null,
   shared_at=null,
   updated_at=now()
 returning updated_at into v_updated_at;

 return v_updated_at;
end;
$$;

create or replace function public.record_reservation_quotation_share(
 p_reservation_id uuid,
 p_channel text,
 p_recipient text default null
)
returns timestamptz
language plpgsql
security definer
set search_path=''
as $$
declare
 v_status public.reservation_status;
 v_shared_at timestamptz;
begin
 if p_reservation_id is null then raise exception 'reservation_not_found'; end if;
 select r.status into v_status
 from public.reservations r
 where r.id=p_reservation_id
 for update;
 if not found then raise exception 'reservation_not_found'; end if;
 if v_status not in ('pending','confirmed') then
   raise exception 'reservation_quotation_state_forbidden';
 end if;
 if not public.has_job_action_permission('jobs.quotation.share',p_reservation_id) then
   raise exception 'job_action_forbidden: jobs.quotation.share';
 end if;
 if p_channel is null or p_channel not in ('email','whatsapp','messenger','telegram','other') then
   raise exception 'invalid_quotation_share_channel';
 end if;

 update public.reservation_quotations
 set last_shared_via=p_channel,
     recipient=coalesce(nullif(btrim(p_recipient),''),recipient),
     shared_at=now(),
     updated_by=auth.uid(),
     updated_at=now()
 where reservation_id=p_reservation_id
 returning shared_at into v_shared_at;

 if not found then raise exception 'reservation_quotation_not_found'; end if;
 return v_shared_at;
end;
$$;

revoke all on function public.save_reservation_quotation(uuid,jsonb,boolean,text) from public,anon;
revoke all on function public.record_reservation_quotation_share(uuid,text,text) from public,anon;
grant execute on function public.save_reservation_quotation(uuid,jsonb,boolean,text) to authenticated;
grant execute on function public.record_reservation_quotation_share(uuid,text,text) to authenticated;

commit;
