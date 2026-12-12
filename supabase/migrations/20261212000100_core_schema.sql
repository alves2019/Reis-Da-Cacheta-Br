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
create or replace function public.is_cacheta_room_member(p_room_id uuid)
returns boolean language sql stable security definer set search_path=public
as $ select exists(select 1 from public.room_players where room_id=p_room_id and user_id=auth.uid()) $;
revoke all on function public.is_cacheta_room_member(uuid) from public;
grant execute on function public.is_cacheta_room_member(uuid) to authenticated;
drop policy if exists "players visible to room members" on public.room_players;
create policy "players visible to room members" on public.room_players for select to authenticated using (public.is_cacheta_room_member(room_id));
drop policy if exists "public events visible to room members" on public.game_events;
create policy "public events visible to room members" on public.game_events for select to authenticated
  using (public.is_cacheta_room_member(room_id));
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

-- Authoritative initial deal. Deck and hands are stored only in game_sessions.
create or replace function public.cacheta_start_game(p_room_id uuid, p_actor uuid)
returns jsonb language plpgsql security definer set search_path=public
as $$
declare
  v_room public.rooms%rowtype;
  v_players jsonb;
  v_player_count integer;
  v_first_seat integer;
  v_deck jsonb;
  v_hands jsonb := '{}'::jsonb;
  v_hand jsonb;
  v_player record;
  v_revision bigint;
begin
  select * into v_room from public.rooms where id=p_room_id for update;
  if not found then raise exception 'room_not_found'; end if;
  if v_room.owner_id <> p_actor then raise exception 'only_owner_can_start'; end if;
  if v_room.status <> 'waiting' then raise exception 'room_already_started'; end if;
  select jsonb_agg(jsonb_build_object('userId',user_id,'seat',seat) order by seat), count(*)
    into v_players,v_player_count from public.room_players where room_id=p_room_id;
  if v_player_count < 2 then raise exception 'minimum_two_players'; end if;
  select min(seat) into v_first_seat from public.room_players where room_id=p_room_id;
  if exists(select 1 from public.room_players where room_id=p_room_id and not ready and user_id<>p_actor) then
    raise exception 'players_not_ready';
  end if;
  select jsonb_agg(card order by random()) into v_deck
  from (
    select jsonb_build_object('id',((copy_no-1)*54+(suit_no-1)*13+rank_no-1),
      'rank',rank_no,'suit',suit_no,'joker',false) as card
    from generate_series(1,2) copy_no cross join generate_series(1,4) suit_no cross join generate_series(1,13) rank_no
    union all
    select jsonb_build_object('id',(copy_no-1)*54+52+joker_no,'rank',0,'suit',0,'joker',true)
    from generate_series(1,2) copy_no cross join generate_series(0,1) joker_no
  ) deck_cards;
  -- Deal by occupied-player order, not seat number: seats may contain gaps.
  for v_player in
    select user_id,seat,row_number() over(order by seat) as deal_no
    from public.room_players where room_id=p_room_id order by seat
  loop
    select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_hand
      from jsonb_array_elements(v_deck) with ordinality x(value,ord)
      where ord > (v_player.deal_no-1)*9 and ord <= v_player.deal_no*9;
    v_hands := jsonb_set(v_hands,array[v_player.user_id::text],v_hand,true);
  end loop;
  update public.game_sessions set state=jsonb_build_object(
    'phase','playing','players',v_players,'hands',v_hands,
    'stock',(select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord > v_player_count*9+1),
    'discard',(select jsonb_build_array(value) from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord=v_player_count*9+1),
    'turnSeat',v_first_seat,'targetPoints',v_room.target_points,'round',1,
    'scores',(select jsonb_object_agg(user_id::text,v_room.target_points) from public.room_players where room_id=p_room_id)
  ),revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
  update public.rooms set status='playing' where id=p_room_id;
  insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
    values(p_room_id,v_revision,p_actor,'game_started',jsonb_build_object('players',v_players,'targetPoints',v_room.target_points));
  return jsonb_build_object('roomId',p_room_id,'revision',v_revision,'players',v_players,'targetPoints',v_room.target_points,'phase','playing');
end $$;

create or replace function public.cacheta_player_state(p_room_id uuid, p_actor uuid)
returns jsonb language plpgsql security definer set search_path=public
as $$
declare v_state jsonb; v_hand jsonb;
begin
  if not exists(select 1 from public.room_players where room_id=p_room_id and user_id=p_actor) then
    raise exception 'not_a_room_member';
  end if;
  select state into v_state from public.game_sessions where room_id=p_room_id;
  if v_state is null then raise exception 'game_not_found'; end if;
  v_hand := coalesce(v_state->'hands'->p_actor::text,'[]'::jsonb);
  return (v_state - 'hands') || jsonb_build_object('myHand',v_hand);
end $$;

revoke all on function public.cacheta_start_game(uuid,uuid) from public, anon, authenticated;
revoke all on function public.cacheta_player_state(uuid,uuid) from public, anon, authenticated;
grant execute on function public.cacheta_start_game(uuid,uuid) to service_role;
grant execute on function public.cacheta_player_state(uuid,uuid) to service_role;

-- Find the next occupied seat; never assume seats are contiguous after a player leaves.
create or replace function public.cacheta_next_turn_seat(p_room_id uuid,p_current_seat integer)
returns integer language plpgsql stable security definer set search_path=public
as $$
declare v_next integer; v_scores jsonb;
begin
  select state->'scores' into v_scores from public.game_sessions where room_id=p_room_id;
  select min(rp.seat) into v_next
    from public.room_players rp
    where rp.room_id=p_room_id and rp.seat>p_current_seat
      and coalesce((v_scores->>rp.user_id::text)::integer,0)>0;
  if v_next is null then
    select min(rp.seat) into v_next
      from public.room_players rp
      where rp.room_id=p_room_id
        and coalesce((v_scores->>rp.user_id::text)::integer,0)>0;
  end if;
  if v_next is null then raise exception 'room_has_no_active_players'; end if;
  return v_next;
end $;
revoke all on function public.cacheta_next_turn_seat(uuid,integer) from public,anon,authenticated;
grant execute on function public.cacheta_next_turn_seat(uuid,integer) to service_role;

-- Transactional turn actions. The top discard is preserved when recycling the pile.
create or replace function public.cacheta_apply_action(p_room_id uuid,p_actor uuid,p_action text,p_card_id integer default -1)
returns jsonb language plpgsql security definer set search_path=public
as $$
declare
  v_session public.game_sessions%rowtype;
  v_seat integer;
  v_hand jsonb;
  v_stock jsonb;
  v_discard jsonb;
  v_card jsonb;
  v_new_hand jsonb;
  v_new_stock jsonb;
  v_new_discard jsonb;
  v_turn integer;
  v_count integer;
  v_revision bigint;
  v_next_seat integer;
  v_scores jsonb;
  v_player record;
  v_remaining integer := 0;
  v_phase text;
begin
  select seat into v_seat from public.room_players where room_id=p_room_id and user_id=p_actor;
  if v_seat is null then raise exception 'not_a_room_member'; end if;
  select * into v_session from public.game_sessions where room_id=p_room_id for update;
  if not found or v_session.state->>'phase' <> 'playing' then raise exception 'game_not_active'; end if;
  v_turn := (v_session.state->>'turnSeat')::integer;
  if v_turn <> v_seat then raise exception 'not_your_turn'; end if;
  v_hand := coalesce(v_session.state->'hands'->p_actor::text,'[]'::jsonb);
  v_stock := coalesce(v_session.state->'stock','[]'::jsonb);
  v_discard := coalesce(v_session.state->'discard','[]'::jsonb);

  if p_action in ('draw_stock','draw_discard') then
    if coalesce((v_session.state->>'mustDiscard')::boolean,false) then raise exception 'must_discard_first'; end if;
    if p_action='draw_stock' then
      -- If the stock is empty, shuffle every discard except the visible top card.
      if jsonb_array_length(v_stock)=0 then
        v_count := jsonb_array_length(v_discard);
        if v_count<=1 then raise exception 'stock_empty'; end if;
        select coalesce(jsonb_agg(value order by random()),'[]'::jsonb) into v_stock
          from jsonb_array_elements(v_discard) with ordinality x(value,ord)
          where ord<v_count;
        v_new_discard := jsonb_build_array(v_discard->(v_count-1));
      else
        v_new_discard := v_discard;
      end if;
      v_count := jsonb_array_length(v_stock);
      v_card := v_stock->(v_count-1);
      select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_new_stock
        from jsonb_array_elements(v_stock) with ordinality x(value,ord) where ord<v_count;
    else
      v_count := jsonb_array_length(v_discard);
      if v_count=0 then raise exception 'discard_empty'; end if;
      v_card := v_discard->(v_count-1);
      select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_new_discard
        from jsonb_array_elements(v_discard) with ordinality x(value,ord) where ord<v_count;
      v_new_stock := v_stock;
    end if;
    v_new_hand := v_hand || jsonb_build_array(v_card);
    update public.game_sessions set state=jsonb_set(
      jsonb_set(jsonb_set(state,'{hands}',jsonb_set(state->'hands',array[p_actor::text],v_new_hand,true)),
      '{stock}',coalesce(v_new_stock,v_stock)),
      '{discard}',coalesce(v_new_discard,v_discard)) || jsonb_build_object('mustDiscard',true),
      revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
    insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
      values(p_room_id,v_revision,p_actor,p_action,jsonb_build_object('seat',v_seat,'cardCount',jsonb_array_length(v_new_hand)));
  elsif p_action='discard' then
    if not coalesce((v_session.state->>'mustDiscard')::boolean,false) then raise exception 'draw_before_discard'; end if;
    select value into v_card from jsonb_array_elements(v_hand) value where (value->>'id')::integer=p_card_id limit 1;
    if v_card is null then raise exception 'card_not_in_hand'; end if;
    select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_new_hand
      from jsonb_array_elements(v_hand) with ordinality x(value,ord) where (value->>'id')::integer<>p_card_id;
    v_new_discard := v_discard || jsonb_build_array(v_card);
    -- A nine-card bat is checked by the server immediately after discard.
    if jsonb_array_length(v_new_hand)=9 and public.cacheta_is_valid_hand(v_new_hand) then
      v_scores:=coalesce(v_session.state->'scores','{}'::jsonb);
      for v_player in select user_id from public.room_players where room_id=p_room_id loop
        if v_player.user_id<>p_actor then
          v_scores:=jsonb_set(v_scores,array[v_player.user_id::text],
            to_jsonb(greatest(0,coalesce((v_scores->>v_player.user_id::text)::integer,0)-1)),true);
        end if;
        if coalesce((v_scores->>v_player.user_id::text)::integer,0)>0 then v_remaining:=v_remaining+1; end if;
      end loop;
      v_phase:=case when v_remaining<=1 then 'finished' else 'round_finished' end;
      update public.game_sessions set state=jsonb_set(
        jsonb_set(jsonb_set(state,'{hands}',jsonb_set(state->'hands',array[p_actor::text],v_new_hand,true)),
        '{discard}',v_new_discard),'{scores}',v_scores) || jsonb_build_object(
          'phase',v_phase,'winnerId',p_actor,'winningCards',9,'mustDiscard',false),
        revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
      if v_phase='finished' then update public.rooms set status='finished' where id=p_room_id; end if;
      insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
        values(p_room_id,v_revision,p_actor,'bat_nine',jsonb_build_object('seat',v_seat,'penalty',1,'scores',v_scores,'phase',v_phase));
    else
      v_next_seat := public.cacheta_next_turn_seat(p_room_id,v_seat);
      update public.game_sessions set state=jsonb_set(
        jsonb_set(jsonb_set(state,'{hands}',jsonb_set(state->'hands',array[p_actor::text],v_new_hand,true)),
        '{discard}',v_new_discard),'{turnSeat}',to_jsonb(v_next_seat)) || jsonb_build_object('mustDiscard',false),
        revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
      insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
        values(p_room_id,v_revision,p_actor,'card_discarded',jsonb_build_object('seat',v_seat,'cardCount',jsonb_array_length(v_new_hand)));
    end if;
  else
    raise exception 'invalid_game_action';
  end if;
  return jsonb_build_object('revision',v_revision,
    'nextTurnSeat',case when p_action='discard' then v_next_seat else v_seat end);
end $$;

revoke all on function public.cacheta_apply_action(uuid,uuid,text,integer) from public,anon,authenticated;
grant execute on function public.cacheta_apply_action(uuid,uuid,text,integer) to service_role;


-- Server-side meld validation. Cards remain private in game_sessions.
create or replace function public.cacheta_is_meld(p_group jsonb)
returns boolean language plpgsql immutable set search_path=public
as $$
declare
  v_count integer := jsonb_array_length(p_group);
  v_jokers integer;
  v_normal integer;
  v_rank_count integer;
  v_suit_count integer;
  v_min integer;
  v_max integer;
  v_distinct_ranks integer;
  v_gap integer;
begin
  if v_count < 3 then return false; end if;
  select count(*) into v_jokers from jsonb_array_elements(p_group) c where coalesce((c->>'joker')::boolean,false);
  v_normal := v_count-v_jokers;
  if v_normal=0 then return false; end if;
  select count(distinct (c->>'rank')::integer), count(distinct (c->>'suit')::integer)
    into v_rank_count,v_suit_count
    from jsonb_array_elements(p_group) c where not coalesce((c->>'joker')::boolean,false);
  if v_rank_count=1 and v_normal+v_jokers=v_count and v_count<=4 and v_suit_count=v_normal then
    return true;
  end if;
  if v_suit_count<>1 then return false; end if;
  select min((c->>'rank')::integer),max((c->>'rank')::integer),
         count(distinct (c->>'rank')::integer)
    into v_min,v_max,v_distinct_ranks
    from jsonb_array_elements(p_group) c where not coalesce((c->>'joker')::boolean,false);
  if v_distinct_ranks<>v_normal then return false; end if;
  -- Aces are low in this first-release ruleset; no wrap-around sequence.
  v_gap := (v_max-v_min+1)-v_normal;
  return v_gap<=v_jokers and (v_max-v_min+1)<=v_count;
end $$;

create or replace function public.cacheta_is_valid_hand(p_hand jsonb)
returns boolean language plpgsql immutable set search_path=public
as $$
declare
  v_n integer := jsonb_array_length(p_hand);
  v_mask integer;
  v_i integer;
  v_group jsonb;
  v_rest jsonb;
begin
  if v_n=0 then return true; end if;
  if v_n<3 then return false; end if;
  if (select count(distinct (c->>'id')::integer) from jsonb_array_elements(p_hand) c)<>v_n then return false; end if;
  -- Every partition must use the first remaining card, avoiding duplicate search paths.
  for v_mask in 1..((1 << v_n)-1) loop
    if (v_mask & 1)=1 and (select count(*) from generate_series(1,v_n) i where (v_mask & (1 << (i-1)))<>0)>=3 then
      select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_group
        from jsonb_array_elements(p_hand) with ordinality x(value,ord)
        where (v_mask & (1 << (ord-1)))<>0;
      if public.cacheta_is_meld(v_group) then
        select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_rest
          from jsonb_array_elements(p_hand) with ordinality x(value,ord)
          where (v_mask & (1 << (ord-1)))=0;
        if jsonb_array_length(v_rest)=0 or public.cacheta_is_valid_hand(v_rest) then return true; end if;
      end if;
    end if;
  end loop;
  return false;
end $$;
revoke all on function public.cacheta_is_meld(jsonb) from public,anon,authenticated;
revoke all on function public.cacheta_is_valid_hand(jsonb) from public,anon,authenticated;
grant execute on function public.cacheta_is_meld(jsonb), public.cacheta_is_valid_hand(jsonb) to service_role;


-- A 10-card batida is accepted only after drawing and only for a valid partition.
create or replace function public.cacheta_bat_ten(p_room_id uuid,p_actor uuid)
returns jsonb language plpgsql security definer set search_path=public
as $$
declare
  v_session public.game_sessions%rowtype;
  v_seat integer;
  v_hand jsonb;
  v_scores jsonb;
  v_player record;
  v_remaining integer := 0;
  v_revision bigint;
  v_phase text;
begin
  select seat into v_seat from public.room_players where room_id=p_room_id and user_id=p_actor;
  if v_seat is null then raise exception 'not_a_room_member'; end if;
  select * into v_session from public.game_sessions where room_id=p_room_id for update;
  if not found or v_session.state->>'phase'<>'playing' then raise exception 'game_not_active'; end if;
  if (v_session.state->>'turnSeat')::integer<>v_seat then raise exception 'not_your_turn'; end if;
  if not coalesce((v_session.state->>'mustDiscard')::boolean,false) then raise exception 'draw_before_bat'; end if;
  v_hand:=coalesce(v_session.state->'hands'->p_actor::text,'[]'::jsonb);
  if jsonb_array_length(v_hand)<>10 or not public.cacheta_is_valid_hand(v_hand) then
    raise exception 'invalid_ten_card_bat';
  end if;
  v_scores:=coalesce(v_session.state->'scores','{}'::jsonb);
  for v_player in select user_id from public.room_players where room_id=p_room_id loop
    if v_player.user_id<>p_actor then
      v_scores:=jsonb_set(v_scores,array[v_player.user_id::text],
        to_jsonb(greatest(0,coalesce((v_scores->>v_player.user_id::text)::integer,0)-2)),true);
    end if;
    if coalesce((v_scores->>v_player.user_id::text)::integer,0)>0 then v_remaining:=v_remaining+1; end if;
  end loop;
  v_phase:=case when v_remaining<=1 then 'finished' else 'round_finished' end;
  update public.game_sessions set state=state || jsonb_build_object(
    'scores',v_scores,'phase',v_phase,'winnerId',p_actor,'winningCards',10,'mustDiscard',false
  ),revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
  if v_phase='finished' then update public.rooms set status='finished' where id=p_room_id; end if;
  insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
    values(p_room_id,v_revision,p_actor,'bat_ten',jsonb_build_object('seat',v_seat,'penalty',2,'scores',v_scores,'phase',v_phase));
  return jsonb_build_object('revision',v_revision,'phase',v_phase,'scores',v_scores,'winningCards',10);
end $$;
revoke all on function public.cacheta_bat_ten(uuid,uuid) from public,anon,authenticated;
grant execute on function public.cacheta_bat_ten(uuid,uuid) to service_role;


-- Start the next round without restoring eliminated players or resetting scores.
create or replace function public.cacheta_next_round(p_room_id uuid,p_actor uuid)
returns jsonb language plpgsql security definer set search_path=public
as $$
declare
  v_room public.rooms%rowtype;
  v_session public.game_sessions%rowtype;
  v_player record;
  v_active_count integer;
  v_deck jsonb;
  v_hands jsonb := '{}'::jsonb;
  v_hand jsonb;
  v_scores jsonb;
  v_first_seat integer;
  v_player_count integer;
  v_revision bigint;
  v_round integer;
begin
  select * into v_room from public.rooms where id=p_room_id for update;
  if not found then raise exception 'room_not_found'; end if;
  select * into v_session from public.game_sessions where room_id=p_room_id for update;
  if not found or v_session.state->>'phase'<>'round_finished' then
    raise exception 'round_not_ready';
  end if;
  v_scores:=coalesce(v_session.state->'scores','{}'::jsonb);
  if not exists(select 1 from public.room_players rp
    where rp.room_id=p_room_id and rp.user_id=p_actor
      and coalesce((v_scores->>p_actor::text)::integer,0)>0) then
    raise exception 'active_player_required';
  end if;
  select count(*) into v_active_count from public.room_players rp
    where rp.room_id=p_room_id and coalesce((v_scores->>rp.user_id::text)::integer,0)>0;
  if v_active_count<=1 then
    update public.game_sessions set state=state || jsonb_build_object('phase','finished'),
      revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
    update public.rooms set status='finished' where id=p_room_id;
    return jsonb_build_object('phase','finished','revision',v_revision);
  end if;
  select min(rp.seat) into v_first_seat from public.room_players rp
    where rp.room_id=p_room_id and coalesce((v_scores->>rp.user_id::text)::integer,0)>0;
  select jsonb_agg(card order by random()) into v_deck
  from (
    select jsonb_build_object('id',((copy_no-1)*54+(suit_no-1)*13+rank_no-1),
      'rank',rank_no,'suit',suit_no,'joker',false) as card
    from generate_series(1,2) copy_no cross join generate_series(1,4) suit_no cross join generate_series(1,13) rank_no
    union all
    select jsonb_build_object('id',(copy_no-1)*54+52+joker_no,'rank',0,'suit',0,'joker',true)
    from generate_series(1,2) copy_no cross join generate_series(0,1) joker_no
  ) deck_cards;
  select count(*) into v_player_count from public.room_players rp
    where rp.room_id=p_room_id and coalesce((v_scores->>rp.user_id::text)::integer,0)>0;
  -- Deal in seat order; eliminated seats receive no cards.
  v_hands:='{}'::jsonb;
  for v_player in
    select user_id,seat,row_number() over(order by seat) as deal_no
    from public.room_players rp
    where rp.room_id=p_room_id and coalesce((v_scores->>rp.user_id::text)::integer,0)>0
    order by seat
  loop
    select coalesce(jsonb_agg(value order by ord),'[]'::jsonb) into v_hand
      from jsonb_array_elements(v_deck) with ordinality x(value,ord)
      where ord > (v_player.deal_no-1)*9 and ord <= v_player.deal_no*9;
    v_hands:=jsonb_set(v_hands,array[v_player.user_id::text],v_hand,true);
  end loop;
  v_round:=coalesce((v_session.state->>'round')::integer,1)+1;
  update public.game_sessions set state=jsonb_build_object(
    'phase','playing',
    'players',(select jsonb_agg(jsonb_build_object('userId',rp.user_id,'seat',rp.seat) order by rp.seat)
      from public.room_players rp where rp.room_id=p_room_id
        and coalesce((v_scores->>rp.user_id::text)::integer,0)>0),
    'hands',v_hands,
    'stock',(select coalesce(jsonb_agg(value order by ord),'[]'::jsonb)
      from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord>v_player_count*9+1),
    'discard',(select jsonb_build_array(value) from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord=v_player_count*9+1),
    'turnSeat',v_first_seat,'targetPoints',v_room.target_points,'round',v_round,
    'scores',v_scores,'mustDiscard',false
  ),revision=revision+1,updated_at=now() where room_id=p_room_id returning revision into v_revision;
  insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
    values(p_room_id,v_revision,p_actor,'next_round_started',
      jsonb_build_object('round',v_round,'activePlayers',v_active_count,'turnSeat',v_first_seat));
  return jsonb_build_object('phase','playing','revision',v_revision,'round',v_round,'turnSeat',v_first_seat);
end $$;
revoke all on function public.cacheta_next_round(uuid,uuid) from public,anon,authenticated;
grant execute on function public.cacheta_next_round(uuid,uuid) to service_role;
