-- =====================================================================================
-- Conta APSO + conta do Minecraft (nick verificado ✓)
-- Rode DEPOIS do schema.sql. Cole no SQL Editor e clique em Run. Pode rodar de novo.
--
-- Quem prova que é dono da conta original do Minecraft (pelo "join" da Mojang, o mesmo que os
-- servidores usam) fica com o apelido APSO igual ao nick do jogo, com ✓. Só a função
-- link-minecraft (supabase/functions/link-minecraft) mexe nestas colunas.
-- =====================================================================================

alter table public.profiles add column if not exists mc_uuid uuid;
alter table public.profiles add column if not exists mc_verified boolean not null default false;
-- avisa quem perdeu o apelido para o dono verificado do nick
alter table public.profiles add column if not exists renamed_from text;

-- uma conta do Minecraft só pode estar vinculada a uma conta APSO
create unique index if not exists profiles_mc_uuid on public.profiles (mc_uuid) where mc_uuid is not null;

-- os apps continuam só podendo mudar o mc_name (o nick "do launcher", sem ✓);
-- mc_uuid, mc_verified, renamed_from e username só mudam pela função (que roda no servidor)
revoke update on public.profiles from authenticated;
grant update (mc_name) on public.profiles to authenticated;
grant select on public.profiles to authenticated;

-- Quem tem nick verificado não pode ter o mc_name trocado pelo app (o ✓ vale para o nick confirmado).
create or replace function public.keep_verified_mc_name() returns trigger
    language plpgsql set search_path = '' as $$
begin
    if old.mc_verified and new.mc_name is distinct from old.mc_name and current_user = 'authenticated' then
        new.mc_name := old.mc_name;
    end if;
    return new;
end;
$$;
drop trigger if exists keep_verified_mc_name on public.profiles;
create trigger keep_verified_mc_name before update on public.profiles
    for each row execute function public.keep_verified_mc_name();
