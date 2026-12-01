-- =====================================================================================
-- Conta APSO: uma conta só para os apps da APSO Studio (Peppa Client, APSO Connect,
-- Concord…), com a mesma lista de amigos e status online por app.
-- Cole tudo no SQL Editor do projeto e clique em Run. Pode rodar de novo sem problema.
--
-- Segurança: as tabelas têm RLS (regras por linha). Os apps usam só a chave pública
-- (publishable); cada pessoa só mexe nos próprios dados, e o status online só aparece
-- para amigos. E-mail e senha ficam no Supabase Auth, nunca nestas tabelas.
-- =====================================================================================

-- ---------------------------------------------------------------- perfis
create table if not exists public.profiles (
    id         uuid primary key references auth.users (id) on delete cascade,
    username   text not null check (username ~ '^[A-Za-z0-9_]{3,16}$'),
    mc_name    text check (mc_name is null or mc_name ~ '^[A-Za-z0-9_]{1,16}$'),
    created_at timestamptz not null default now()
);
-- apelido único sem diferenciar maiúsculas (Peppa = peppa)
create unique index if not exists profiles_username_lower on public.profiles (lower(username));

alter table public.profiles enable row level security;

drop policy if exists "perfis: quem entrou pode ver" on public.profiles;
create policy "perfis: quem entrou pode ver" on public.profiles
    for select to authenticated using (true);

drop policy if exists "perfis: cada um edita o seu" on public.profiles;
create policy "perfis: cada um edita o seu" on public.profiles
    for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

-- os apps só leem perfis e mudam o nick do Minecraft
revoke all on public.profiles from anon, authenticated;
grant select on public.profiles to authenticated;
grant update (mc_name) on public.profiles to authenticated;

-- ---------------------------------------------------------------- pedidos de amizade
-- status 'pending' = esperando; 'accepted' = amigos
create table if not exists public.friend_requests (
    id         bigint generated always as identity primary key,
    from_id    uuid not null references public.profiles (id) on delete cascade,
    to_id      uuid not null references public.profiles (id) on delete cascade,
    status     text not null default 'pending' check (status in ('pending', 'accepted')),
    created_at timestamptz not null default now(),
    check (from_id <> to_id),
    unique (from_id, to_id)
);

alter table public.friend_requests enable row level security;

drop policy if exists "pedidos: ver os meus" on public.friend_requests;
create policy "pedidos: ver os meus" on public.friend_requests
    for select to authenticated using (auth.uid() in (from_id, to_id));

drop policy if exists "pedidos: enviar em meu nome" on public.friend_requests;
create policy "pedidos: enviar em meu nome" on public.friend_requests
    for insert to authenticated with check (from_id = auth.uid() and status = 'pending');

drop policy if exists "pedidos: aceitar os que recebi" on public.friend_requests;
create policy "pedidos: aceitar os que recebi" on public.friend_requests
    for update to authenticated using (to_id = auth.uid()) with check (to_id = auth.uid() and status = 'accepted');

drop policy if exists "pedidos: recusar ou desfazer" on public.friend_requests;
create policy "pedidos: recusar ou desfazer" on public.friend_requests
    for delete to authenticated using (auth.uid() in (from_id, to_id));

revoke all on public.friend_requests from anon, authenticated;
grant select, insert, delete on public.friend_requests to authenticated;
grant update (status) on public.friend_requests to authenticated;

-- ---------------------------------------------------------------- funções
-- Cria o perfil quando a conta é criada (o apelido vem do cadastro no launcher).
create or replace function public.handle_new_user() returns trigger
    language plpgsql security definer set search_path = '' as $$
begin
    insert into public.profiles (id, username) values (new.id, new.raw_user_meta_data ->> 'username');
    return new;
end;
$$;
revoke execute on function public.handle_new_user() from public, anon, authenticated;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
    for each row execute function public.handle_new_user();

-- O apelido está livre? (dá para perguntar antes de criar a conta)
create or replace function public.username_available(name text) returns boolean
    language sql stable security definer set search_path = '' as $$
    select name ~ '^[A-Za-z0-9_]{3,16}$'
       and not exists (select 1 from public.profiles where lower(username) = lower(name));
$$;
revoke execute on function public.username_available(text) from public;
grant execute on function public.username_available(text) to anon, authenticated;

-- ---------------------------------------------------------------- status online (por app)
-- Uma linha por pessoa e por app ("peppa-client", "apso-connect", "concord"…).
create table if not exists public.presence (
    user_id   uuid not null references public.profiles (id) on delete cascade,
    app       text not null check (app ~ '^[a-z0-9_-]{2,24}$'),
    status    text,
    last_seen timestamptz not null default now(),
    primary key (user_id, app)
);

alter table public.presence enable row level security;

-- só você e seus amigos (pedido aceito) veem o seu status
drop policy if exists "status: eu e meus amigos" on public.presence;
create policy "status: eu e meus amigos" on public.presence
    for select to authenticated using (
        user_id = auth.uid() or exists (
            select 1 from public.friend_requests f
            where f.status = 'accepted'
              and ((f.from_id = auth.uid() and f.to_id = presence.user_id)
                or (f.to_id = auth.uid() and f.from_id = presence.user_id))));

revoke all on public.presence from anon, authenticated;
grant select on public.presence to authenticated;

-- O app chama a cada minuto; a hora vem do servidor (não do relógio do PC).
-- Ao fechar, o app manda status 'offline'.
create or replace function public.heartbeat(app_name text, new_status text) returns void
    language sql security definer set search_path = '' as $$
    insert into public.presence (user_id, app, status, last_seen)
    values (auth.uid(), app_name, left(new_status, 80), now())
    on conflict (user_id, app) do update set status = excluded.status, last_seen = now();
$$;
revoke execute on function public.heartbeat(text, text) from public, anon;
grant execute on function public.heartbeat(text, text) to authenticated;
