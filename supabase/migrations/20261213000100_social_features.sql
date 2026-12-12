-- Reis da Cacheta: social, clubs, tournaments, rankings and chat foundation.
-- Apply with: supabase db push
create extension if not exists pgcrypto;

create table if not exists public.player_profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  nickname text not null check (char_length(nickname) between 3 and 24),
  avatar_url text,
  bio text not null default '' check (char_length(bio) <= 160),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create unique index if not exists player_profiles_nickname_lower_idx
  on public.player_profiles (lower(nickname));

create table if not exists public.clubs (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(name) between 3 and 40),
  description text not null default '' check (char_length(description) <= 240),
  owner_id uuid not null references auth.users(id) on delete cascade,
  is_public boolean not null default true,
  created_at timestamptz not null default now()
);
create unique index if not exists clubs_name_lower_idx on public.clubs(lower(name));

create table if not exists public.club_members (
  club_id uuid not null references public.clubs(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role text not null default 'member' check (role in ('owner','moderator','member')),
  joined_at timestamptz not null default now(),
  primary key (club_id, user_id)
);
create index if not exists club_members_user_idx on public.club_members(user_id, joined_at desc);

create table if not exists public.club_invites (
  id uuid primary key default gen_random_uuid(),
  club_id uuid not null references public.clubs(id) on delete cascade,
  invited_by uuid not null references auth.users(id) on delete cascade,
  invite_code text not null unique default upper(substr(encode(gen_random_bytes(6),'hex'),1,10)),
  expires_at timestamptz not null default (now() + interval '7 days'),
  max_uses integer not null default 20 check (max_uses between 1 and 100),
  uses integer not null default 0 check (uses >= 0),
  created_at timestamptz not null default now()
);

create table if not exists public.tournaments (
  id uuid primary key default gen_random_uuid(),
  club_id uuid references public.clubs(id) on delete set null,
  title text not null check (char_length(title) between 3 and 60),
  description text not null default '' check (char_length(description) <= 500),
  created_by uuid not null references auth.users(id) on delete cascade,
  status text not null default 'registration' check (status in ('registration','in_progress','finished','cancelled')),
  starts_at timestamptz,
  max_players integer not null default 16 check (max_players between 4 and 128),
  created_at timestamptz not null default now()
);
create index if not exists tournaments_status_start_idx on public.tournaments(status, starts_at);

create table if not exists public.tournament_entries (
  tournament_id uuid not null references public.tournaments(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  seed integer,
  points integer not null default 0,
  wins integer not null default 0,
  joined_at timestamptz not null default now(),
  primary key (tournament_id, user_id)
);

create table if not exists public.player_stats (
  user_id uuid primary key references auth.users(id) on delete cascade,
  games_played integer not null default 0 check (games_played >= 0),
  games_won integer not null default 0 check (games_won >= 0 and games_won <= games_played),
  points_scored integer not null default 0,
  updated_at timestamptz not null default now()
);
create index if not exists player_stats_ranking_idx on public.player_stats(games_won desc, games_played desc, points_scored desc);

create table if not exists public.chat_messages (
  id bigint generated always as identity primary key,
  room_id uuid references public.rooms(id) on delete cascade,
  club_id uuid references public.clubs(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now(),
  constraint chat_messages_one_context check (
    (room_id is not null and club_id is null) or
    (room_id is null and club_id is not null)
  )
);
create index if not exists chat_room_recent_idx on public.chat_messages(room_id, created_at desc);
create index if not exists chat_club_recent_idx on public.chat_messages(club_id, created_at desc);

create table if not exists public.user_notifications (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  title text not null check (char_length(title) between 1 and 80),
  body text not null check (char_length(body) between 1 and 240),
  kind text not null default 'general',
  read_at timestamptz,
  created_at timestamptz not null default now()
);
create index if not exists user_notifications_inbox_idx on public.user_notifications(user_id, created_at desc);

-- Keep profile timestamps current.
create or replace function public.touch_player_profile()
returns trigger language plpgsql as $$
begin new.updated_at = now(); return new; end;
$$;
drop trigger if exists player_profiles_touch_updated_at on public.player_profiles;
create trigger player_profiles_touch_updated_at before update on public.player_profiles
for each row execute function public.touch_player_profile();

-- Security-definer membership check avoids recursive RLS policies.
create or replace function public.is_club_member(p_club_id uuid, p_user_id uuid default auth.uid())
returns boolean language sql stable security definer set search_path = public
as $ select exists (select 1 from public.club_members where club_id = p_club_id and user_id = p_user_id); $;

create or replace function public.add_club_owner_membership()
returns trigger language plpgsql security definer set search_path = public
as $ begin
  insert into public.club_members(club_id, user_id, role) values (new.id, new.owner_id, 'owner')
  on conflict (club_id, user_id) do nothing;
  return new;
end; $;
drop trigger if exists clubs_add_owner_membership on public.clubs;
create trigger clubs_add_owner_membership after insert on public.clubs
for each row execute function public.add_club_owner_membership();

-- Public discovery data; private membership and message data stay protected.
alter table public.player_profiles enable row level security;
alter table public.clubs enable row level security;
alter table public.club_members enable row level security;
alter table public.club_invites enable row level security;
alter table public.tournaments enable row level security;
alter table public.tournament_entries enable row level security;
alter table public.player_stats enable row level security;
alter table public.chat_messages enable row level security;
alter table public.user_notifications enable row level security;

drop policy if exists "Profiles are visible to signed-in users" on public.player_profiles;
create policy "Profiles are visible to signed-in users" on public.player_profiles for select to authenticated using (true);
drop policy if exists "Users manage own profile" on public.player_profiles;
create policy "Users manage own profile" on public.player_profiles for all to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Public clubs visible to all signed-in users" on public.clubs;
create policy "Public clubs visible to all signed-in users" on public.clubs for select to authenticated using (is_public or owner_id = auth.uid() or public.is_club_member(id));
drop policy if exists "Club owner manages club" on public.clubs;
create policy "Club owner manages club" on public.clubs for all to authenticated using (owner_id = auth.uid()) with check (owner_id = auth.uid());

drop policy if exists "Members see club roster" on public.club_members;
create policy "Members see club roster" on public.club_members for select to authenticated using (public.is_club_member(club_id));
drop policy if exists "Users can leave clubs" on public.club_members;
create policy "Users can leave clubs" on public.club_members for delete to authenticated using (user_id = auth.uid());

drop policy if exists "Invite creators manage invites" on public.club_invites;
create policy "Invite creators manage invites" on public.club_invites for all to authenticated using (invited_by = auth.uid()) with check (invited_by = auth.uid());

drop policy if exists "Tournaments visible to signed-in users" on public.tournaments;
create policy "Tournaments visible to signed-in users" on public.tournaments for select to authenticated using (club_id is null or public.is_club_member(club_id) or exists (select 1 from public.clubs c where c.id = club_id and c.is_public));
drop policy if exists "Creators manage tournaments" on public.tournaments;
create policy "Creators manage tournaments" on public.tournaments for all to authenticated using (created_by = auth.uid()) with check (created_by = auth.uid());

drop policy if exists "Tournament entries visible to signed-in users" on public.tournament_entries;
create policy "Tournament entries visible to signed-in users" on public.tournament_entries for select to authenticated using (true);
drop policy if exists "Players manage own entries" on public.tournament_entries;
create policy "Players manage own entries" on public.tournament_entries for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "Leaderboard visible to signed-in users" on public.player_stats;
create policy "Leaderboard visible to signed-in users" on public.player_stats for select to authenticated using (true);

drop policy if exists "Room members read room chat" on public.chat_messages;
create policy "Room members read room chat" on public.chat_messages for select to authenticated using (
  (room_id is not null and exists (select 1 from public.room_players rp where rp.room_id = chat_messages.room_id and rp.user_id = auth.uid()))
  or (club_id is not null and exists (select 1 from public.club_members cm where cm.club_id = chat_messages.club_id and cm.user_id = auth.uid()))
);
drop policy if exists "Members send chat messages" on public.chat_messages;
create policy "Members send chat messages" on public.chat_messages for insert to authenticated with check (
  sender_id = auth.uid() and (
    (room_id is not null and exists (select 1 from public.room_players rp where rp.room_id = chat_messages.room_id and rp.user_id = auth.uid()))
    or (club_id is not null and exists (select 1 from public.club_members cm where cm.club_id = chat_messages.club_id and cm.user_id = auth.uid()))
  )
);

drop policy if exists "Users read own notifications" on public.user_notifications;
create policy "Users read own notifications" on public.user_notifications for select to authenticated using (user_id = auth.uid());
drop policy if exists "Users update own notifications" on public.user_notifications;
create policy "Users update own notifications" on public.user_notifications for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

-- Enable realtime delivery for chat and notifications when publication exists.
do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    begin alter publication supabase_realtime add table public.chat_messages; exception when duplicate_object then null; end;
    begin alter publication supabase_realtime add table public.user_notifications; exception when duplicate_object then null; end;
  end if;
end $$;
