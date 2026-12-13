-- Enforce the three-round crossed-bat penalty on the authoritative server.
-- A burned player may keep playing and draw from stock, but cannot take the discard
-- or attempt another crossed bat until three subsequent rounds have elapsed.

create or replace function public.cacheta_bat_across(p_room_id uuid, p_actor uuid)
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare
  v_session public.game_sessions%rowtype;
  v_seat integer;
  v_hand jsonb;
  v_burned integer;
  v_revision bigint;
  v_burn_map jsonb;
begin
  select seat into v_seat
    from public.room_players
    where room_id=p_room_id and user_id=p_actor;
  if v_seat is null then raise exception 'not_a_room_member'; end if;

  select * into v_session
    from public.game_sessions
    where room_id=p_room_id
    for update;
  if not found or v_session.state->>'phase'<>'playing' then
    raise exception 'game_not_active';
  end if;
  if (v_session.state->>'turnSeat')::integer<>v_seat then
    raise exception 'not_your_turn';
  end if;
  if not coalesce((v_session.state->>'mustDiscard')::boolean,false) then
    raise exception 'draw_before_bat';
  end if;

  v_burn_map:=coalesce(v_session.state->'burnedRounds','{}'::jsonb);
  v_burned:=coalesce((v_burn_map->>p_actor::text)::integer,0);
  if v_burned>0 then raise exception 'player_burned'; end if;

  v_hand:=coalesce(v_session.state->'hands'->p_actor::text,'[]'::jsonb);
  if jsonb_array_length(v_hand)<>10 then
    raise exception 'crossed_bat_requires_ten_cards';
  end if;

  if public.cacheta_is_valid_hand(v_hand) then
    return public.cacheta_bat_ten(p_room_id,p_actor) || jsonb_build_object('valid',true,'burnedRounds',0);
  end if;

  -- Keep an internal value of four because the first next_round call closes the
  -- round in which the failed attempt occurred. This leaves three full future
  -- rounds restricted from the discard pile.
  v_burn_map:=jsonb_set(v_burn_map,array[p_actor::text],to_jsonb(4),true);
  update public.game_sessions
    set state=jsonb_set(state,'{burnedRounds}',v_burn_map,true),
        revision=revision+1,
        updated_at=now()
    where room_id=p_room_id
    returning revision into v_revision;

  insert into public.game_events(room_id,revision,actor_id,event_type,public_payload)
    values(p_room_id,v_revision,p_actor,'bat_across_failed',
      jsonb_build_object('seat',v_seat,'burnedRounds',3));

  return jsonb_build_object(
    'revision',v_revision,
    'valid',false,
    'burnedRounds',3,
    'message','Batida atravessada incorreta. Você ficará queimado por três rodadas.'
  );
end;
$$;

-- Keep the discard restriction inside the same transaction as the turn action.
create or replace function public.cacheta_apply_action_guarded(
  p_room_id uuid,p_actor uuid,p_action text,p_card_id integer default -1
)
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare
  v_state jsonb;
  v_burned integer;
begin
  if p_action='draw_discard' then
    select state into v_state
      from public.game_sessions
      where room_id=p_room_id
      for update;
    if v_state is null then raise exception 'game_not_active'; end if;
    v_burned:=coalesce((v_state->'burnedRounds'->>p_actor::text)::integer,0);
    if v_burned>0 then raise exception 'player_burned'; end if;
  end if;
  return public.cacheta_apply_action(p_room_id,p_actor,p_action,p_card_id);
end;
$$;

-- Decrement the penalty once per completed round, not once per individual turn.
create or replace function public.cacheta_next_round_guarded(p_room_id uuid,p_actor uuid)
returns jsonb
language plpgsql
security definer
set search_path=public
as $$
declare
  v_result jsonb;
  v_state jsonb;
  v_burned jsonb;
  v_revision bigint;
begin
  perform 1 from public.game_sessions where room_id=p_room_id for update;
  v_result:=public.cacheta_next_round(p_room_id,p_actor);

  if v_result->>'phase'='playing' then
    select state into v_state from public.game_sessions where room_id=p_room_id for update;
    select coalesce(jsonb_object_agg(key,to_jsonb(greatest(0,(value #>> '{}')::integer-1))),'{}'::jsonb)
      into v_burned
      from jsonb_each(coalesce(v_state->'burnedRounds','{}'::jsonb));
    update public.game_sessions
      set state=jsonb_set(state,'{burnedRounds}',v_burned,true),
          revision=revision+1,
          updated_at=now()
      where room_id=p_room_id
      returning revision into v_revision;
    return v_result || jsonb_build_object('revision',v_revision);
  end if;
  return v_result;
end;
$$;

revoke all on function public.cacheta_bat_across(uuid,uuid) from public,anon,authenticated;
revoke all on function public.cacheta_apply_action_guarded(uuid,uuid,text,integer) from public,anon,authenticated;
revoke all on function public.cacheta_next_round_guarded(uuid,uuid) from public,anon,authenticated;
grant execute on function public.cacheta_bat_across(uuid,uuid) to service_role;
grant execute on function public.cacheta_apply_action_guarded(uuid,uuid,text,integer) to service_role;
grant execute on function public.cacheta_next_round_guarded(uuid,uuid) to service_role;
