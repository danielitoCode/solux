-- Helpers de lectura segura requeridos por políticas RLS de contenido público.
-- Devuelven NULL/FALSE para anon; no exponen datos de perfiles.
begin;
grant execute on function public.current_user_role() to anon;
grant execute on function public.is_staff() to anon;
commit;
