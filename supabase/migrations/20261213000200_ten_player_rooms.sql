-- Expand Cacheta rooms to support up to ten human players.
-- Existing rooms are upgraded to the new ten-player capacity.
alter table public.rooms
  add column if not exists max_players smallint not null default 10;

alter table public.rooms
  drop constraint if exists rooms_max_players_check;
alter table public.rooms
  add constraint rooms_max_players_check check (max_players between 2 and 10);

alter table public.room_players
  drop constraint if exists room_players_seat_check;
alter table public.room_players
  add constraint room_players_seat_check check (seat between 0 and 9);

-- Keep the public function signature stable for existing app versions.
create or replace function public.create_cacheta_room(
  p_title text default 'Mesa dos Reis',
  p_target smallint default 5
)
returns table(room_id uuid, room_code text)
language plpgsql security definer set search_path=public
as $$
declare
  v_room uuid;
  v_code text;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if p_target not in (5,7) then raise exception 'invalid_target_points'; end if;

  v_code := upper(substr(encode(gen_random_bytes(5),'hex'),1,6));
  insert into public.rooms(code,owner_id,title,target_points,max_players)
    values(v_code,auth.uid(),left(coalesce(nullif(trim(p_title),''),'Mesa dos Reis'),40),p_target,10)
    returning id into v_room;
  insert into public.room_players(room_id,user_id,seat) values(v_room,auth.uid(),0);
  insert into public.game_sessions(room_id,state)
    values(v_room,jsonb_build_object('phase','waiting','currentTurn',0));
  return query select v_room,v_code;
end $$;

create or replace function public.join_cacheta_room(p_code text)
returns uuid
language plpgsql security definer set search_path=public
as $$
declare
  v_room uuid;
  v_max_players integer;
  v_seat integer;
  v_player_count integer;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;

  select id,max_players into v_room,v_max_players
    from public.rooms
    where code=upper(trim(p_code)) and status='waiting'
    for update;
  if v_room is null then raise exception 'room_not_found_or_started'; end if;

  if exists(select 1 from public.room_players where room_id=v_room and user_id=auth.uid()) then
    return v_room;
  end if;

  select count(*) into v_player_count from public.room_players where room_id=v_room;
  if v_player_count >= v_max_players then raise exception 'room_full'; end if;

  select candidate into v_seat
    from generate_series(0,v_max_players-1) candidate
    where not exists(
      select 1 from public.room_players where room_id=v_room and seat=candidate
    )
    order by candidate limit 1;
  if v_seat is null then raise exception 'room_full'; end if;

  insert into public.room_players(room_id,user_id,seat) values(v_room,auth.uid(),v_seat);
  return v_room;
end $$;

revoke all on function public.create_cacheta_room(text,smallint) from public;
revoke all on function public.join_cacheta_room(text) from public;
grant execute on function public.create_cacheta_room(text,smallint) to authenticated;
grant execute on function public.join_cacheta_room(text) to authenticated;

-- Guard the authoritative deal as well as the lobby join path.
create or replace function public.cacheta_start_game(p_room_id uuid,p_actor uuid)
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

  select jsonb_agg(jsonb_build_object('userId',user_id,'seat',seat) order by seat),count(*)
    into v_players,v_player_count from public.room_players where room_id=p_room_id;
  if v_player_count < 2 then raise exception 'minimum_two_players'; end if;
  if v_player_count > v_room.max_players or v_player_count > 10 then raise exception 'room_full'; end if;
  select min(seat) into v_first_seat from public.room_players where room_id=p_room_id;
  -- Start once at least half of the room capacity has explicitly readied.
  -- This matches the Android countdown and does not require every seat to fill.
  if (select count(*) from public.room_players where room_id=p_room_id and ready)
      < ceil(v_room.max_players::numeric / 2)::integer then
    raise exception 'not_enough_ready_players';
  end if;

  select jsonb_agg(card order by random()) into v_deck
  from (
    select jsonb_build_object('id',((copy_no-1)*54+(suit_no-1)*13+rank_no-1),
      'rank',rank_no,'suit',suit_no,'joker',false) as card
    from generate_series(1,2) copy_no
      cross join generate_series(1,4) suit_no
      cross join generate_series(1,13) rank_no
    union all
    select jsonb_build_object('id',(copy_no-1)*54+52+joker_no,'rank',0,'suit',0,'joker',true)
    from generate_series(1,2) copy_no cross join generate_series(0,1) joker_no
  ) deck_cards;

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
    'stock',(select coalesce(jsonb_agg(value order by ord),'[]'::jsonb)
      from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord > v_player_count*9+1),
    'discard',(select jsonb_build_array(value)
      from jsonb_array_elements(v_deck) with ordinality x(value,ord) where ord=v_player_count*9+1),
    'turnSeat',v_first_seat,'targetPoints',v_room.target_points,'round',1,
    'scores',(select jsonb_object_agg(user_id::text,v_room.target_points)
      from public.room_players where room_id=p_room_id),
    'mustDiscard',false
  ),revision=revision+1,updated_at=now()
  where room_id=p_room_id returning revision into v_revision;

  update public.rooms set status='playing' where id=p_room_id;
  insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
    values(p_room_id,v_revision,p_actor,'game_started',
      jsonb_build_object('players',v_players,'targetPoints',v_room.target_points,'maxPlayers',v_room.max_players));
  return jsonb_build_object('roomId',p_room_id,'revision',v_revision,'players',v_players,
    'targetPoints',v_room.target_points,'maxPlayers',v_room.max_players,'phase','playing');
end $$;

revoke all on function public.cacheta_start_game(uuid,uuid) from public,anon,authenticated;
grant execute on function public.cacheta_start_game(uuid,uuid) to service_role;
