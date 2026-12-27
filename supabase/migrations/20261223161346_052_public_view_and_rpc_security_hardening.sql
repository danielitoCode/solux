-- SOLUX: endurece vistas públicas y superficie RPC SECURITY DEFINER.
-- Mantiene endpoints anónimos intencionales para formularios y tracking público.
begin;

-- La vista conserva catálogo público, pero respeta permisos y RLS del invocador.
alter view public.public_catalog set (security_invoker = true);

-- Helpers internos: nunca deben exponerse a visitantes anónimos.
revoke all on function public.current_user_role() from public, anon;
revoke all on function public.is_staff() from public, anon;
revoke all on function public.has_feature(text,text) from public, anon;
grant execute on function public.current_user_role() to authenticated;
grant execute on function public.is_staff() to authenticated;
grant execute on function public.has_feature(text,text) to authenticated;

-- Funciones de trigger: PostgreSQL las ejecuta desde el trigger; no son RPC.
revoke all on function public.capture_job_closeout_invoice_snapshot() from public, anon, authenticated;
revoke all on function public.guard_engineer_labor_estimate() from public, anon, authenticated;
revoke all on function public.guard_prestart_consumable_estimate() from public, anon, authenticated;
revoke all on function public.guard_reservation_workflow() from public, anon, authenticated;
revoke all on function public.guard_terminal_reservation_work_records() from public, anon, authenticated;
revoke all on function public.handle_new_user() from public, anon, authenticated;
revoke all on function public.notify_whatsapp_webhook() from public, anon, authenticated;

-- Endurece search_path de funciones auxiliares sin cambiar su lógica.
alter function public.permission_is_active(public.user_permissions) set search_path = '';
alter function public.set_reservation_tracking_code() set search_path = '';
alter function public.set_ticket_tracking_code() set search_path = '';
alter function public.set_updated_at() set search_path = '';

commit;
