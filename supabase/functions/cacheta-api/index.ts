// Supabase Edge Function: authenticated lobby + private game state gateway.
// Deploy with: supabase functions deploy cacheta-api
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS", "Content-Type": "application/json" };
const reply = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: cors });
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply({ error: "method_not_allowed" }, 405);
  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return reply({ error: "server_not_configured" }, 500);
  const auth = req.headers.get("Authorization");
  if (!auth?.startsWith("Bearer ")) return reply({ error: "authentication_required" }, 401);
  const userClient = createClient(url, anon, { global: { headers: { Authorization: auth } }, auth: { persistSession: false } });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return reply({ error: "invalid_session" }, 401);
  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
  try {
    const body = await req.json();
    const action = String(body.action ?? "");
    if (action === "list_clubs") {
      const { data, error } = await userClient.from("clubs")
        .select("id,name,description,is_public,owner_id,created_at")
        .eq("is_public", true).order("created_at", { ascending: false }).limit(50);
      if (error) throw error;
      return reply({ clubs: data ?? [] });
    }
    if (action === "create_club") {
      const name = String(body.name ?? "").trim().slice(0,40);
      if (name.length < 3) return reply({ error: "club_name_too_short" }, 400);
      const { data, error } = await userClient.from("clubs")
        .insert({ name, description: String(body.description ?? "").slice(0,240),
          owner_id: user.id, is_public: body.isPublic !== false })
        .select("id,name,description,is_public,owner_id,created_at").single();
      if (error) throw error;
      return reply({ club: data });
    }
    if (action === "list_tournaments") {
      const { data, error } = await userClient.from("tournaments")
        .select("id,title,description,status,starts_at,max_players,club_id,created_at")
        .in("status", ["registration","in_progress"])
        .order("starts_at", { ascending: true, nullsFirst: false }).limit(50);
      if (error) throw error;
      return reply({ tournaments: data ?? [] });
    }
    if (action === "create_tournament") {
      const title = String(body.title ?? "").trim().slice(0,60);
      if (title.length < 3) return reply({ error: "tournament_title_too_short" }, 400);
      const { data, error } = await userClient.from("tournaments")
        .insert({ title, description: String(body.description ?? "").slice(0,500),
          created_by: user.id, max_players: Math.min(128, Math.max(4, Number(body.maxPlayers ?? 16))) })
        .select("id,title,description,status,starts_at,max_players,created_at").single();
      if (error) throw error;
      return reply({ tournament: data });
    }
    if (action === "join_tournament") {
      const tournamentId = String(body.tournamentId ?? "");
      const { data: tournament, error: tournamentError } = await userClient.from("tournaments")
        .select("id,status,max_players").eq("id", tournamentId).maybeSingle();
      if (tournamentError) throw tournamentError;
      if (!tournament || tournament.status !== "registration") return reply({ error: "tournament_closed" }, 409);
      const { count, error: countError } = await userClient.from("tournament_entries")
        .select("user_id", { count: "exact", head: true }).eq("tournament_id", tournamentId);
      if (countError) throw countError;
      if ((count ?? 0) >= tournament.max_players) return reply({ error: "tournament_full" }, 409);
      const { error } = await userClient.from("tournament_entries")
        .insert({ tournament_id: tournamentId, user_id: user.id });
      if (error && !String(error.message).includes("duplicate")) throw error;
      return reply({ ok: true });
    }
    if (action === "leaderboard") {
      const { data, error } = await userClient.from("player_stats")
        .select("user_id,games_played,games_won,points_scored,updated_at")
        .order("games_won", { ascending: false }).order("points_scored", { ascending: false }).limit(50);
      if (error) throw error;
      return reply({ ranking: data ?? [] });
    }
    if (action === "send_chat") {
      const roomId = body.roomId ? String(body.roomId) : null;
      const clubId = body.clubId ? String(body.clubId) : null;
      const message = String(body.message ?? "").trim().slice(0,500);
      if ((!roomId && !clubId) || (roomId && clubId) || !message) return reply({ error: "invalid_chat_message" }, 400);
      const { data, error } = await userClient.from("chat_messages")
        .insert({ room_id: roomId, club_id: clubId, sender_id: user.id, body: message })
        .select("id,room_id,club_id,sender_id,body,created_at").single();
      if (error) throw error;
      return reply({ message: data });
    }
    if (action === "list_chat") {
      const roomId = body.roomId ? String(body.roomId) : null;
      const clubId = body.clubId ? String(body.clubId) : null;
      if ((!roomId && !clubId) || (roomId && clubId)) return reply({ error: "invalid_chat_context" }, 400);
      let query = userClient.from("chat_messages").select("id,sender_id,body,created_at")
        .order("created_at", { ascending: false }).limit(50);
      query = roomId ? query.eq("room_id", roomId) : query.eq("club_id", clubId);
      const { data, error } = await query;
      if (error) throw error;
      return reply({ messages: (data ?? []).reverse() });
    }
    if (action === "create_room") {
      const { data, error } = await userClient.rpc("create_cacheta_room", { p_title: String(body.title ?? "Mesa dos Reis").slice(0,40), p_target: Number(body.targetPoints ?? 5) });
      if (error) throw error;
      return reply({ room: data?.[0] ?? null });
    }
    if (action === "list_rooms") {
      const { data: rooms, error } = await admin.from("rooms")
        .select("id,code,title,status,target_points,max_players,created_at")
        .eq("status", "waiting").order("created_at", { ascending: false }).limit(50);
      if (error) throw error;
      const ids = (rooms ?? []).map((room) => room.id);
      const { data: players, error: playersError } = ids.length
        ? await admin.from("room_players").select("room_id").in("room_id", ids)
        : { data: [], error: null };
      if (playersError) throw playersError;
      const counts = new Map<string, number>();
      for (const player of players ?? []) counts.set(player.room_id, (counts.get(player.room_id) ?? 0) + 1);
      return reply({ rooms: (rooms ?? []).map((room) => ({ ...room, playerCount: counts.get(room.id) ?? 0 })) });
    }
    if (action === "join_room") {
      const { data, error } = await userClient.rpc("join_cacheta_room", { p_code: String(body.code ?? "").toUpperCase() });
      if (error) throw error;
      return reply({ roomId: data });
    }
    if (action === "room_state") {
      const { data: room, error: roomError } = await admin.from("rooms")
        .select("id,code,title,status,target_points,max_players,owner_id")
        .eq("id", body.roomId).maybeSingle();
      if (roomError) throw roomError;
      if (!room) return reply({ error: "room_not_found" }, 404);
      const { data: players, error: playersError } = await admin.from("room_players")
        .select("user_id,seat,ready").eq("room_id", body.roomId).order("seat");
      if (playersError) throw playersError;
      if (!(players ?? []).some((player) => player.user_id === user.id))
        return reply({ error: "not_a_room_member" }, 403);
      return reply({ room, players: (players ?? []).map((player) => ({
        userId: player.user_id, seat: player.seat, ready: player.ready,
        isOwner: player.user_id === room.owner_id
      })) });
    }
    if (action === "ready") {
      const { roomId, ready } = body;
      const { data: membership, error: memberError } = await admin.from("room_players").select("room_id").eq("room_id", roomId).eq("user_id", user.id).maybeSingle();
      if (memberError || !membership) return reply({ error: "not_a_room_member" }, 403);
      const { data: room, error: roomError } = await admin.from("rooms").select("status").eq("id", roomId).maybeSingle();
      if (roomError) throw roomError;
      if (!room || room.status !== "waiting") return reply({ error: "room_not_waiting" }, 409);
      const { error } = await admin.from("room_players").update({ ready: Boolean(ready) }).eq("room_id", roomId).eq("user_id", user.id);
      if (error) throw error;
      return reply({ ok: true });
    }
    if (action === "start_game") {
      const { data, error } = await admin.rpc("cacheta_start_game", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ game: data });
    }
    if (action === "bat_ten") {
      const { data, error } = await admin.rpc("cacheta_bat_ten", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ result: data });
    }
    if (action === "next_round") {
      const { data, error } = await admin.rpc("cacheta_next_round_guarded", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ result: data });
    }
    if (action === "bat_across") {
      const { data, error } = await admin.rpc("cacheta_bat_across", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ result: data });
    }
    if (action === "game_action") {
      const { data, error } = await admin.rpc("cacheta_apply_action_guarded", {
        p_room_id: body.roomId, p_actor: user.id,
        p_action: String(body.gameAction ?? ""), p_card_id: Number(body.cardId ?? -1)
      });
      if (error) throw error;
      return reply({ result: data });
    }
    if (action === "my_state") {
      const { data: member, error: memberError } = await admin.from("room_players").select("seat").eq("room_id", body.roomId).eq("user_id", user.id).maybeSingle();
      if (memberError || !member) return reply({ error: "not_a_room_member" }, 403);
      const { data, error } = await admin.rpc("cacheta_player_state", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ state: data });
    }
    return reply({ error: "unknown_action" }, 400);
  } catch (e) {
    return reply({ error: e instanceof Error ? e.message : "request_failed" }, 400);
  }
});
