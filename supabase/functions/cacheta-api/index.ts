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
    if (action === "create_room") {
      const { data, error } = await userClient.rpc("create_cacheta_room", { p_title: String(body.title ?? "Mesa dos Reis").slice(0,40), p_target: Number(body.targetPoints ?? 5) });
      if (error) throw error;
      return reply({ room: data?.[0] ?? null });
    }
    if (action === "list_rooms") {
      const { data: rooms, error } = await admin.from("rooms")
        .select("id,code,title,status,target_points,created_at")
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
        .select("id,code,title,status,target_points,owner_id")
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
      const { data, error } = await admin.rpc("cacheta_next_round", { p_room_id: body.roomId, p_actor: user.id });
      if (error) throw error;
      return reply({ result: data });
    }
    if (action === "game_action") {
      const { data, error } = await admin.rpc("cacheta_apply_action", {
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
