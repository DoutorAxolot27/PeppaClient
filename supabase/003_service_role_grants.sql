-- =====================================================================================
-- Permissão para as funções do servidor (Edge Functions, como a link-minecraft).
-- O projeto foi criado sem "dar acesso automático às tabelas novas", então nem o papel do
-- servidor (service_role) podia mexer nas tabelas. Os apps continuam só com o que já tinham:
-- isto vale só para o código que roda dentro do Supabase, nunca para o launcher ou o site.
-- Cole no SQL Editor e clique em Run. Pode rodar de novo.
-- =====================================================================================

grant usage on schema public to service_role;
grant select, insert, update, delete on public.profiles to service_role;
grant select, insert, update, delete on public.friend_requests to service_role;
grant select, insert, update, delete on public.presence to service_role;
