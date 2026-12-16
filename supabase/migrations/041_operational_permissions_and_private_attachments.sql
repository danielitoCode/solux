-- SOLUX: lectura compartida de trabajos, consumos exclusivos de Operadores
-- asignados y almacenamiento privado de adjuntos.
-- No modifica datos existentes ni aplica grants administrativos de jobs.*.
begin;

-- ---------------------------------------------------------------------------
-- Team-wide read: cualquier miembro activo del equipo autenticado puede leer
-- trabajos y sus tablas hijas. La identidad/sesión sigue siendo individual.
-- ---------------------------------------------------------------------------
create or replace function public.can_access_reservation_work(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.profiles p
    where p.id = auth.uid()
      and p.is_active = true
      and p.role in ('admin', 'support', 'sales')
      and (
        p.operational_role is null
        or p.operational_role in ('engineer', 'operator')
      )
  )
  and exists (
    select 1 from public.reservations r
    where r.id = p_reservation_id
  );
$$;

-- Los consumos reales son escritura exclusiva del Operador asignado.
-- Engineer conserva lectura global y gestión de previsión/mano de obra.
create or replace function public.can_edit_reservation_consumables(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select public.is_reservation_operator(p_reservation_id)
    and exists (
      select 1
      from public.reservations r
      where r.id = p_reservation_id
        and r.status = 'in_progress'
    );
$$;

-- Evita que una policy heredada permita escritura directa de consumos por
-- Engineer/Admin. Las mutaciones siguen pasando por add_reservation_material.
drop policy if exists "Assigned users insert reservation materials" on public.reservation_materials;
create policy "Assigned operators insert reservation materials"
  on public.reservation_materials for insert to authenticated
  with check (public.can_edit_reservation_consumables(reservation_id));

drop policy if exists "Assigned users update reservation materials" on public.reservation_materials;
create policy "Assigned operators update reservation materials"
  on public.reservation_materials for update to authenticated
  using (public.can_edit_reservation_consumables(reservation_id))
  with check (public.can_edit_reservation_consumables(reservation_id));

drop policy if exists "Assigned users delete reservation materials" on public.reservation_materials;
create policy "Assigned operators delete reservation materials"
  on public.reservation_materials for delete to authenticated
  using (public.can_edit_reservation_consumables(reservation_id));

-- ---------------------------------------------------------------------------
-- company-assets: lectura pública conservada para logo/activos públicos.
-- Solo Admin activo puede insertar, reemplazar o borrar.
-- ---------------------------------------------------------------------------
drop policy if exists "Authenticated staff can upload company assets" on storage.objects;
drop policy if exists "Authenticated staff can update company assets" on storage.objects;
drop policy if exists "Authenticated staff can delete company assets" on storage.objects;
drop policy if exists "Admin active can upload company assets" on storage.objects;
drop policy if exists "Admin active can update company assets" on storage.objects;
drop policy if exists "Admin active can delete company assets" on storage.objects;

create policy "Admin active can upload company assets"
on storage.objects for insert to authenticated
with check (
  bucket_id = 'company-assets'
  and exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true and p.role = 'admin'
  )
);

create policy "Admin active can update company assets"
on storage.objects for update to authenticated
using (
  bucket_id = 'company-assets'
  and exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true and p.role = 'admin'
  )
)
with check (
  bucket_id = 'company-assets'
  and exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true and p.role = 'admin'
  )
);

create policy "Admin active can delete company assets"
on storage.objects for delete to authenticated
using (
  bucket_id = 'company-assets'
  and exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true and p.role = 'admin'
  )
);

-- ---------------------------------------------------------------------------
-- Adjuntos privados de trabajos.
-- Path: jobs/<reservation-uuid>/<file-uuid>.<ext>
-- Sin URL pública: acceso mediante Storage autenticado o signed URL breve.
-- ---------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'job-attachments',
  'job-attachments',
  false,
  20971520,
  array['image/jpeg', 'image/png', 'image/webp', 'application/pdf']
)
on conflict (id) do update
set public = false,
    file_size_limit = 20971520,
    allowed_mime_types = excluded.allowed_mime_types;

create or replace function public.can_access_job_attachment(
  p_object_name text,
  p_write boolean default false
)
returns boolean
language plpgsql
stable
security definer
set search_path = public, storage
as $$
declare
  v_reservation_id uuid;
begin
  if p_object_name is null
     or p_object_name !~ '^jobs/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/[^/]+$' then
    return false;
  end if;

  v_reservation_id := split_part(p_object_name, '/', 2)::uuid;

  if p_write then
    return public.is_reservation_engineer(v_reservation_id)
      or public.is_reservation_operator(v_reservation_id);
  end if;

  return public.can_access_reservation_work(v_reservation_id);
end;
$$;

revoke all on function public.can_access_job_attachment(text, boolean) from public, anon;
grant execute on function public.can_access_job_attachment(text, boolean) to authenticated;

drop policy if exists "Team read job attachments" on storage.objects;
create policy "Team read job attachments"
on storage.objects for select to authenticated
using (
  bucket_id = 'job-attachments'
  and public.can_access_job_attachment(name, false)
);

drop policy if exists "Assigned users upload job attachments" on storage.objects;
create policy "Assigned users upload job attachments"
on storage.objects for insert to authenticated
with check (
  bucket_id = 'job-attachments'
  and public.can_access_job_attachment(name, true)
);

drop policy if exists "Assigned users update job attachments" on storage.objects;
create policy "Assigned users update job attachments"
on storage.objects for update to authenticated
using (
  bucket_id = 'job-attachments'
  and public.can_access_job_attachment(name, true)
)
with check (
  bucket_id = 'job-attachments'
  and public.can_access_job_attachment(name, true)
);

drop policy if exists "Assigned users delete job attachments" on storage.objects;
create policy "Assigned users delete job attachments"
on storage.objects for delete to authenticated
using (
  bucket_id = 'job-attachments'
  and public.can_access_job_attachment(name, true)
);

commit;
