package br.com.reisdacacheta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private val Felt = Color(0xFF082B23)
private val Table = Color(0xFF124638)
private val Gold = Color(0xFFE4B84F)
private val Cream = Color(0xFFFFF4D6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Gold, onPrimary=Felt, background=Felt, surface=Table, onSurface=Cream)) { CachetaApp() } }
    }
}

@Composable
private fun CachetaApp() {
    var game by remember { mutableStateOf<GameState?>(null) }
    var showRules by remember { mutableStateOf(false) }
    var targetPoints by remember { mutableStateOf(5) }
    Surface(Modifier.fillMaxSize(), color=Felt) {
        if (game == null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                Text("♛", color=Gold, fontSize=72.sp)
                Text("REIS DA CACHETA", color=Gold, fontSize=29.sp, fontWeight=FontWeight.Black)
                Text("A mesa é sua.", color=Cream, fontSize=16.sp)
                Spacer(Modifier.height(24.dp))
                Text("ESCOLHA A PARTIDA", color=Cream, fontSize=12.sp, fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    listOf(5, 7).forEach { target ->
                        if (targetPoints == target) Button(onClick={targetPoints=target}, colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Felt)) { Text("$target PONTOS") }
                        else OutlinedButton(onClick={targetPoints=target}) { Text("$target PONTOS", color=Cream) }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Button(onClick={game=CachetaEngine.newGame(targetPoints)}, modifier=Modifier.fillMaxWidth().height(54.dp), colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Felt), shape=RoundedCornerShape(14.dp)) { Text("JOGAR AGORA", fontWeight=FontWeight.Black) }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick={showRules=true}, modifier=Modifier.fillMaxWidth()) { Text("COMO JOGAR", color=Cream) }
                Spacer(Modifier.height(18.dp))
                OnlinePanel()
                Spacer(Modifier.height(20.dp))
                Text("MODO TREINO • 1 jogador + computador", color=Cream.copy(alpha=.65f), fontSize=12.sp)
            }
        } else GameTable(game!!, onGame={game=it}, onExit={game=null})
        if (showRules) AlertDialog(onDismissRequest={showRules=false}, title={Text("Regras básicas")}, text={Text("Cada jogador recebe 9 cartas. Na sua vez, compre uma carta do monte ou do descarte e depois descarte uma carta. O objetivo é organizar as 9 cartas em trincas ou sequências válidas para bater. Esta versão é um modo de treino local contra o computador.")}, confirmButton={TextButton(onClick={showRules=false}){Text("ENTENDI")}})
    }
}


@Composable
private fun OnlinePanel() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("Mesa dos Reis") }
    var target by remember { mutableStateOf(5) }
    var session by remember {
        mutableStateOf(CachetaSessionStore.load(context)?.also { restored ->
            restored.onTokensRefreshed = { updated -> CachetaSessionStore.save(context, updated) }
        })
    }
    fun saveSession(value: CachetaAuthSession) {
        value.onTokensRefreshed = { updated -> CachetaSessionStore.save(context, updated) }
        CachetaSessionStore.save(context, value)
        session = value
    }
    var roomId by remember { mutableStateOf<String?>(null) }
    var roomCode by remember { mutableStateOf<String?>(null) }
    var onlineState by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var lobbyState by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun launchTask(message: String, task: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = message
        scope.launch {
            try { task() } catch (e: Exception) { status = e.message ?: "Falha na conexão." }
            busy = false
        }
    }

    // Mantém lobby e partida sincronizados sem exigir que o jogador aperte atualizar.
    LaunchedEffect(session, roomId) {
        while (session != null && roomId != null) {
            delay(2500)
            if (!busy) {
                try {
                    val currentSession = session ?: continue
                    val currentRoom = roomId ?: continue
                    val latestLobby = CachetaOnline.roomState(currentSession, currentRoom)
                    lobbyState = latestLobby
                    roomCode = latestLobby.optJSONObject("room")?.optString("code")?.takeIf { it.isNotBlank() }
                    val roomStatus = latestLobby.optJSONObject("room")?.optString("status")
                    if (roomStatus == "playing" || roomStatus == "finished") {
                        val latestGame = CachetaOnline.myState(currentSession, currentRoom).optJSONObject("state")
                        if (latestGame != null) onlineState = latestGame
                    }
                } catch (_: Exception) {
                    // Falhas transitórias não encerram a sala; a próxima tentativa reconecta.
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().background(Table, RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text("MODO ONLINE", color=Gold, fontWeight=FontWeight.Black, fontSize=17.sp)
        if (!CachetaOnline.isConfigured) {
            Text("Partidas online aguardam a configuração do servidor. O modo treino já pode ser usado.", color=Cream, fontSize=12.sp)
        } else if (session == null) {
            OutlinedTextField(value=email,onValueChange={email=it},label={Text("E-mail")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(value=password,onValueChange={password=it},label={Text("Senha")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(enabled=!busy && email.isNotBlank() && password.length>=6,onClick={
                    launchTask("Entrando...") {
                        saveSession(CachetaOnline.signIn(email,password)); status="Login realizado."
                    }
                }) { Text("ENTRAR") }
                OutlinedButton(enabled=!busy && email.isNotBlank() && password.length>=6,onClick={
                    launchTask("Criando conta...") {
                        val created=CachetaOnline.signUp(email,password)
                        if (created != null) { saveSession(created); status="Conta criada e conectada." }
                        else status="Conta criada. Confirme o e-mail e depois entre."
                    }
                }) { Text("CADASTRAR") }
            }
        } else if (roomId == null) {
            Text("Conta conectada",color=Cream,fontSize=12.sp)
            OutlinedTextField(value=title,onValueChange={title=it},label={Text("Nome da mesa")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=target==5,onClick={target=5},label={Text("5 pontos")})
                FilterChip(selected=target==7,onClick={target=7},label={Text("7 pontos")})
            }
            Button(enabled=!busy,onClick={
                launchTask("Criando mesa...") {
                    val result=CachetaOnline.createRoom(session!!,title,target)
                    val room=result.optJSONObject("room")
                    roomId=room?.optString("room_id")?.takeIf{it.isNotBlank()}
                    roomCode=room?.optString("room_code")?.takeIf{it.isNotBlank()}
                    status=if(roomId!=null) "Mesa criada. Compartilhe o código." else "Resposta inválida ao criar mesa."
                }
            },modifier=Modifier.fillMaxWidth()) { Text("CRIAR MESA") }
            OutlinedTextField(value=code,onValueChange={code=it.uppercase().take(6)},label={Text("Código da mesa")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedButton(enabled=!busy && code.length==6,onClick={
                launchTask("Entrando na mesa...") {
                    val result=CachetaOnline.joinRoom(session!!,code)
                    roomId=result.optString("roomId").takeIf{it.isNotBlank()}
                    status=if(roomId!=null) "Você entrou na mesa." else "Código não reconhecido."
                }
            },modifier=Modifier.fillMaxWidth()) { Text("ENTRAR COM CÓDIGO") }
            TextButton(onClick={CachetaSessionStore.clear(context);session=null;status="Sessão encerrada."}) { Text("SAIR DA CONTA",color=Cream) }
        } else {
            Text("MESA ONLINE",color=Gold,fontWeight=FontWeight.Bold)
            roomCode?.let { Text("CÓDIGO: "+it,color=Cream,fontSize=24.sp,fontWeight=FontWeight.Black) }
            OutlinedButton(enabled=!busy,onClick={
                launchTask("Atualizando sala...") {
                    lobbyState=CachetaOnline.roomState(session!!,roomId!!)
                    roomCode=lobbyState?.optJSONObject("room")?.optString("code")?.takeIf{it.isNotBlank()}
                    val players=lobbyState?.optJSONArray("players")
                    status="Sala atualizada: "+(players?.length() ?: 0)+" jogador(es)."
                }
            },modifier=Modifier.fillMaxWidth()) { Text("ATUALIZAR SALA / JOGADORES") }
            lobbyState?.let { lobby ->
                val room=lobby.optJSONObject("room")
                Text((room?.optString("title") ?: "Mesa")+" • "+(room?.optString("status") ?: ""),color=Gold,fontSize=12.sp)
                val players=lobby.optJSONArray("players")
                if(players!=null) for(i in 0 until players.length()) {
                    val player=players.optJSONObject(i) ?: continue
                    Text("Lugar "+(player.optInt("seat")+1)+" • "+player.optString("userId").take(8)+" • "+(if(player.optBoolean("ready")) "PRONTO" else "AGUARDANDO")+(if(player.optBoolean("isOwner")) " • DONO" else ""),color=Cream,fontSize=11.sp)
                }
            }
            val roomIsWaiting = lobbyState?.optJSONObject("room")?.optString("status") == "waiting"
            Button(enabled=!busy && roomIsWaiting,onClick={
                launchTask("Marcando como pronto...") {
                    CachetaOnline.setReady(session!!,roomId!!,true); status="Você está pronto. Aguarde os demais."
                    lobbyState=CachetaOnline.roomState(session!!,roomId!!)
                }
            },modifier=Modifier.fillMaxWidth()) { Text("ESTOU PRONTO") }
            val canStartGame = lobbyState?.optJSONArray("players")?.let { players ->
                (0 until players.length()).any { index ->
                    val player = players.optJSONObject(index)
                    player?.optString("userId") == session?.userId && player?.optBoolean("isOwner") == true
                }
            } == true
            OutlinedButton(enabled=!busy && canStartGame && roomIsWaiting,onClick={
                launchTask("Iniciando partida...") {
                    CachetaOnline.startGame(session!!,roomId!!); status="Partida iniciada."
                    onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                }
            },modifier=Modifier.fillMaxWidth()) { Text("INICIAR PARTIDA (DONO)") }
            OutlinedButton(enabled=!busy,onClick={
                launchTask("Atualizando mesa...") {
                    val response=CachetaOnline.myState(session!!,roomId!!)
                    onlineState=response.optJSONObject("state")
                    status=if(onlineState!=null) "Estado atualizado." else "Ainda não há partida iniciada."
                }
            },modifier=Modifier.fillMaxWidth()) { Text("ATUALIZAR PARTIDA") }
            onlineState?.let { state ->
                val lobbyPlayers = lobbyState?.optJSONArray("players")
                var mySeat = -1
                if (lobbyPlayers != null) for (index in 0 until lobbyPlayers.length()) {
                    val player = lobbyPlayers.optJSONObject(index) ?: continue
                    if (player.optString("userId") == session?.userId) mySeat = player.optInt("seat", -1)
                }
                val isPlaying = state.optString("phase") == "playing"
                val myTurn = isPlaying && state.optInt("turnSeat", -1) == mySeat
                Text(if (!isPlaying) "PARTIDA PAUSADA OU ENCERRADA" else if (myTurn) "É SUA VEZ" else "AGUARDANDO SUA VEZ", color=if (myTurn) Gold else Cream, fontWeight=FontWeight.Bold)
                val hand=state.optJSONArray("myHand")
                val discard=state.optJSONArray("discard")
                Text("Sua mão: "+(hand?.length() ?: 0)+" cartas • Monte: "+(state.optJSONArray("stock")?.length() ?: 0),color=Cream,fontSize=12.sp)
                val scores = state.optJSONObject("scores")
                if (lobbyPlayers != null && scores != null) {
                    Text("PLACAR DA MESA",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                    for (index in 0 until lobbyPlayers.length()) {
                        val player = lobbyPlayers.optJSONObject(index) ?: continue
                        val playerId = player.optString("userId")
                        Text("Lugar ${player.optInt("seat")+1}: ${playerId.take(8)} • ${scores.optInt(playerId)} ponto(s)",color=Cream,fontSize=11.sp)
                    }
                }
                val phaseLabel = when(state.optString("phase")) {
                    "round_finished" -> "RODADA ENCERRADA • AGUARDANDO PRÓXIMA"
                    "finished" -> "PARTIDA ENCERRADA"
                    "playing" -> "PARTIDA EM ANDAMENTO"
                    else -> state.optString("phase").uppercase()
                }
                Text(phaseLabel,color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                val canAdvanceRound = scores?.optInt(session?.userId ?: "",0)?.let { it > 0 } == true
                if (state.optString("phase") == "round_finished" && canAdvanceRound) {
                    Button(enabled=!busy,onClick={
                        launchTask("Preparando próxima rodada...") {
                            CachetaOnline.nextRound(session!!,roomId!!)
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            lobbyState=CachetaOnline.roomState(session!!,roomId!!)
                            status="Próxima rodada iniciada."
                        }
                    },modifier=Modifier.fillMaxWidth()) { Text("INICIAR PRÓXIMA RODADA") }
                }
                val top=discard?.optJSONObject((discard.length()-1).coerceAtLeast(0))
                Text("Descarte: "+(top?.let{onlineCardLabel(it)} ?: "vazio"),color=Gold)
                val mustDiscard=state.optBoolean("mustDiscard",false)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(enabled=!busy && myTurn && !mustDiscard,onClick={
                        launchTask("Comprando do monte...") {
                            CachetaOnline.gameAction(session!!,roomId!!,"draw_stock")
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            status="Carta comprada."
                        }
                    }) { Text("COMPRAR MONTE") }
                    OutlinedButton(enabled=!busy && myTurn && !mustDiscard && discard!=null && discard.length()>0,onClick={
                        launchTask("Comprando descarte...") {
                            CachetaOnline.gameAction(session!!,roomId!!,"draw_discard")
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            status="Descarte comprado."
                        }
                    }) { Text("PEGAR DESCARTE") }
                }
                if (isPlaying && hand!=null && mustDiscard) {
                    Text("Toque na carta que deseja descartar:",color=Gold,fontSize=12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        for(i in 0 until hand.length()) {
                            val card=hand.optJSONObject(i) ?: continue
                            OutlinedButton(enabled=!busy && myTurn,onClick={
                                launchTask("Descartando carta...") {
                                    CachetaOnline.gameAction(session!!,roomId!!,"discard",card.optInt("id",-1))
                                    onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                                    status="Descarte realizado."
                                }
                            }) { Text(onlineCardLabel(card)) }
                        }
                    }
                }
                if (isPlaying && hand?.length() == 10 && mustDiscard) {
                    Button(enabled=!busy && myTurn,onClick={
                        launchTask("Validando batida com 10 cartas...") {
                            CachetaOnline.batTen(session!!,roomId!!)
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            status="Batida registrada."
                        }
                    },modifier=Modifier.fillMaxWidth()) { Text("BATER COM 10 CARTAS") }
                }
            }
            TextButton(onClick={roomId=null;roomCode=null;onlineState=null;status="Você saiu da mesa."}) { Text("VOLTAR",color=Cream) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) Text(status,color=Cream,fontSize=12.sp)
    }
}

private fun onlineCardLabel(card: org.json.JSONObject): String {
    if (card.optBoolean("joker")) return "CORINGA"
    val ranks=listOf("","A","2","3","4","5","6","7","8","9","10","J","Q","K")
    val suits=listOf("","♠","♥","♦","♣")
    return (ranks.getOrNull(card.optInt("rank")) ?: "?") + (suits.getOrNull(card.optInt("suit")) ?: "")
}

@Composable
private fun GameTable(state: GameState, onGame:(GameState)->Unit, onExit:()->Unit) {
    val me=state.players[0]
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp, vertical=10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            Text("♛ REIS DA CACHETA", color=Gold, fontWeight=FontWeight.Black, fontSize=18.sp)
            TextButton(onClick=onExit) { Text("SAIR", color=Cream) }
        }
        Spacer(Modifier.height(8.dp))
        Text("PARTIDA • ${state.round}ª RODADA • META ${state.targetPoints} PONTOS", color=Cream.copy(alpha=.8f), fontSize=11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            PlayerBadge("COMPUTADOR • ${state.players[1].points} pts",state.players[1].hand.size,true)
            PlayerBadge("VOCÊ • ${me.points} pts",me.hand.size,false)
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().weight(1f).background(Table,RoundedCornerShape(24.dp)).padding(14.dp), contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.spacedBy(20.dp)) {
                Text(state.message,color=Cream,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                Row(horizontalArrangement=Arrangement.spacedBy(28.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text("MONTE",color=Cream.copy(alpha=.7f),fontSize=11.sp)
                        Box(Modifier.size(width=68.dp,height=96.dp).background(Color(0xFF173B70),RoundedCornerShape(8.dp)).clickable { onGame(CachetaEngine.drawStock(state)) },contentAlignment=Alignment.Center) { Text("♛",color=Gold,fontSize=32.sp) }
                        Text("${state.stock.size} cartas",color=Cream,fontSize=11.sp)
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text("DESCARTE",color=Cream.copy(alpha=.7f),fontSize=11.sp)
                        val top=state.discard.lastOrNull()
                        Box(Modifier.size(width=68.dp,height=96.dp).background(Color.White,RoundedCornerShape(8.dp)).clickable { onGame(CachetaEngine.drawDiscard(state)) },contentAlignment=Alignment.Center) { Text(top?.label ?: "—",color=if(top?.red==true) Color.Red else Color.Black,fontSize=21.sp,fontWeight=FontWeight.Bold) }
                        Text("${state.discard.size} cartas",color=Cream,fontSize=11.sp)
                    }
                }
                if (!state.finished && state.mustDiscard && me.hand.size == 10 && CachetaEngine.isCacheta(me.hand)) {
                    Button(onClick={onGame(CachetaEngine.batWithTen(state))},colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Felt)) {
                        Text("BATER COM 10 CARTAS", fontWeight=FontWeight.Black)
                    }
                }
                if(state.finished) {
                    Text(if(state.message.contains("VOCÊ")) "🏆 VITÓRIA!" else "RODADA ENCERRADA",color=Gold,fontSize=23.sp,fontWeight=FontWeight.Black)
                    if (!state.matchFinished) Button(onClick={onGame(CachetaEngine.nextRound(state))},colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Felt)) { Text("PRÓXIMA RODADA") }
                } else Text(if(state.mustDiscard) "TOQUE EM UMA CARTA PARA DESCARTAR" else "COMPRE UMA CARTA PARA JOGAR",color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("SUAS CARTAS • ${me.hand.size}",color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            me.hand.sortedWith(compareBy<Card>({it.suit?.ordinal ?: 4},{it.rank})).forEach { card ->
                val enabled=state.mustDiscard && !state.finished
                Box(Modifier.width(47.dp).height(72.dp).background(Color.White,RoundedCornerShape(7.dp)).clickable(enabled=enabled) { onGame(CachetaEngine.discard(state,card.id)) }.padding(4.dp),contentAlignment=Alignment.Center) {
                    Text(card.label,color=if(card.red) Color(0xFFB51E2B) else Color(0xFF17221F),fontSize=15.sp,fontWeight=FontWeight.Black)
                }
            }
        }
        Text("Toque no monte ou no descarte. Depois toque na carta que deseja descartar.",color=Cream.copy(alpha=.65f),fontSize=11.sp)
    }
}

@Composable
private fun PlayerBadge(name:String,cards:Int,bot:Boolean) {
    Row(Modifier.background(Table,RoundedCornerShape(12.dp)).padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(if(bot) "🤖" else "👑",fontSize=22.sp)
        Spacer(Modifier.width(8.dp))
        Column { Text(name,color=Gold,fontWeight=FontWeight.Bold,fontSize=11.sp); Text("$cards cartas",color=Cream,fontSize=11.sp) }
    }
}
