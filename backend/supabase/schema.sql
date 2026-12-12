-- Reis da Cacheta: Supabase foundation
-- Apply in Supabase SQL Editor. Never expose service_role on Android.
create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  nickname text not null check (char_length(nickname) between 3 and 20),
  avatar_url text,
  created_at timestamptz not null default now()
);

create table if not exists public.rooms (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,
  owner_id uuid not null references auth.users(id),
  title text not null default 'Mesa dos Reis',
  target_points smallint not null default 5 check (target_points in (5,7)),
  status text not null default 'waiting' check (status in ('waiting','playing','finished')),
  created_at timestamptz not null default now()
);

create table if not exists public.room_players (
  room_id uuid not null references public.rooms(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  seat smallint not null check (seat between 0 and 4),
  ready boolean not null default false,
  joined_at timestamptz not null default now(),
  primary key (room_id,user_id),
  unique (room_id,seat)
);

-- Private authoritative state: clients cannot read or write card/deck state directly.
create table if not exists public.game_sessions (
  room_id uuid primary key references public.rooms(id) on delete cascade,
  state jsonb not null default '{}'::jsonb,
  revision bigint not null default 0,
  updated_at timestamptz not null default now()
);

create table if not exists public.game_events (
  id bigint generated always as identity primary key,
  room_id uuid not null references public.rooms(id) on delete cascade,
  revision bigint not null,
  actor_id uuid references auth.users(id),
  event_type text not null,
  public_payload jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  unique(room_id,revision)
);

create index if not exists room_players_user_idx on public.room_players(user_id);
create index if not exists rooms_waiting_idx on public.rooms(status,created_at desc);
create index if not exists game_events_room_idx on public.game_events(room_id,revision);

alter table public.profiles enable row level security;
alter table public.rooms enable row level security;
alter table public.room_players enable row level security;
alter table public.game_sessions enable row level security;
alter table public.game_events enable row level security;

drop policy if exists "profiles visible to authenticated" on public.profiles;
create policy "profiles visible to authenticated" on public.profiles for select to authenticated using (true);
drop policy if exists "profile owner manages own profile" on public.profiles;
create policy "profile owner manages own profile" on public.profiles for all to authenticated using (auth.uid()=id) with check (auth.uid()=id);

drop policy if exists "waiting rooms visible" on public.rooms;
create policy "waiting rooms visible" on public.rooms for select to authenticated using (status='waiting' or exists(select 1 from public.room_players rp where rp.room_id=id and rp.user_id=auth.uid()));
drop policy if exists "players visible to room members" on public.room_players;
create policy "players visible to room members" on public.room_players for select to authenticated using (exists(select 1 from public.room_players mine where mine.room_id=room_players.room_id and mine.user_id=auth.uid()));
drop policy if exists "public events visible to room members" on public.game_events;
create policy "public events visible to room members" on public.game_events for select to authenticated
  using (exists(select 1 from public.room_players mine where mine.room_id=game_events.room_id and mine.user_id=auth.uid()));
-- No client write policies for rooms, seats, sessions, or events. Use validated server functions only.

create or replace function public.create_cacheta_room(p_title text default 'Mesa dos Reis', p_target smallint default 5)
returns table(room_id uuid, room_code text)
language plpgsql security definer set search_path=public
as $$
declare v_room uuid; v_code text;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if p_target not in (5,7) then raise exception 'invalid_target'; end if;
  v_code := upper(substr(encode(gen_random_bytes(5),'hex'),1,6));
  insert into public.rooms(code,owner_id,title,target_points)
    values(v_code,auth.uid(),left(coalesce(nullif(trim(p_title),''),'Mesa dos Reis'),40),p_target)
    returning id into v_room;
  insert into public.room_players(room_id,user_id,seat) values(v_room,auth.uid(),0);
  insert into public.game_sessions(room_id,state) values(v_room,jsonb_build_object('phase','waiting','currentTurn',0));
  return query select v_room,v_code;
end $$;

create or replace function public.join_cacheta_room(p_code text)
returns uuid
language plpgsql security definer set search_path=public
as $$
declare v_room uuid; v_seat integer;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  select id into v_room from public.rooms where code=upper(trim(p_code)) and status='waiting' for update;
  if v_room is null then raise exception 'room_not_found_or_started'; end if;
  if exists(select 1 from public.room_players where room_id=v_room and user_id=auth.uid()) then return v_room; end if;
  select candidate into v_seat from generate_series(0,4) candidate
    where not exists(select 1 from public.room_players where room_id=v_room and seat=candidate)
    order by candidate limit 1;
  if v_seat is null then raise exception 'room_full'; end if;
  insert into public.room_players(room_id,user_id,seat) values(v_room,auth.uid(),v_seat);
  return v_room;
end $$;

revoke all on function public.create_cacheta_room(text,smallint) from public;
revoke all on function public.join_cacheta_room(text) from public;
grant execute on function public.create_cacheta_room(text,smallint) to authenticated;
grant execute on function public.join_cacheta_room(text) to authenticated;

-- Publish only safe lobby/event metadata. Do not publish game_sessions.
do $$
begin
  if not exists(select 1 from pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename='rooms') then
    alter publication supabase_realtime add table public.rooms;
  end if;
  if not exists(select 1 from pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename='room_players') then
    alter publication supabase_realtime add table public.room_players;
  end if;
  if not exists(select 1 from pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename='game_events') then
    alter publication supabase_realtime add table public.game_events;
  end if;
end $$;
