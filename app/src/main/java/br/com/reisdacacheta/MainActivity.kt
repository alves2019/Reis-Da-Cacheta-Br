package br.com.reisdacacheta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private val Felt = Color(0xFF080808)
private val Table = Color(0xFF1B1B1B)
private val Gold = Color(0xFFE3263D)
private val Cream = Color(0xFFFFFFFF)
private val Panel = Color(0xFF1B1B1B)
private val Accent = Color(0xFFE3263D)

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
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080808), Color(0xFF30070D), Color(0xFF080808))))) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp, vertical=24.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFFB51224), Color(0xFF191919))), RoundedCornerShape(26.dp)).border(1.dp, Gold.copy(alpha=.55f), RoundedCornerShape(26.dp)).padding(vertical=25.dp, horizontal=18.dp), contentAlignment=Alignment.Center) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("♠  ♥  ♣  ♦", color=Gold, fontSize=24.sp, fontWeight=FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text("REIS DA CACHETA", color=Cream, fontSize=27.sp, fontWeight=FontWeight.Black)
                            Text("SEU LUGAR É NA MESA.", color=Color(0xFFFFDDE1), fontSize=10.sp, fontWeight=FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("LOBBY DAS MESAS",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Black)
                    Text("Encontre uma mesa, convide amigos ou crie a sua.",color=Color(0xFFFFDDE1),fontSize=11.sp)
                    Spacer(Modifier.height(10.dp))
                    OnlinePanel()
                    Spacer(Modifier.height(18.dp))
                    Divider(color=Color(0xFFB51224),thickness=1.dp)
                    Spacer(Modifier.height(14.dp))
                    Text("TREINO OFFLINE",color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Black)
                    Text("Pratique contra o computador enquanto não entra em uma mesa online.",color=Color.LightGray,fontSize=11.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        listOf(5, 7).forEach { target ->
                            val selected = targetPoints == target
                            Box(Modifier.weight(1f).background(if(selected) Color(0xFFE3263D) else Panel,RoundedCornerShape(12.dp)).border(1.dp,if(selected) Color(0xFFE3263D) else Color.DarkGray,RoundedCornerShape(12.dp)).clickable { targetPoints=target }.padding(vertical=12.dp),contentAlignment=Alignment.Center) {
                                Text("$target PONTOS",color=Color.White,fontWeight=FontWeight.Black,fontSize=12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick={game=CachetaEngine.newGame(targetPoints)},modifier=Modifier.fillMaxWidth().height(52.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFE3263D),contentColor=Color.White),shape=RoundedCornerShape(12.dp)) { Text("JOGAR TREINO",fontWeight=FontWeight.Black,fontSize=15.sp) }
                    OutlinedButton(onClick={showRules=true},modifier=Modifier.fillMaxWidth().height(44.dp),shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFFE3263D))) { Text("REGRAS DA CACHETA",color=Color.White,fontWeight=FontWeight.Bold) }
                    Spacer(Modifier.height(14.dp))
                    Text("REIS DA CACHETA  •  FEITO PARA QUEM GOSTA DE JOGAR", color=Cream.copy(alpha=.45f), fontSize=9.sp, fontWeight=FontWeight.Bold)
                }
            }
        } else GameTable(game!!, onGame={game=it}, onExit={game=null})
        if (showRules) AlertDialog(onDismissRequest={showRules=false}, title={Text("Regras básicas")}, text={Text("Cada jogador recebe 9 cartas. Na sua vez, compre uma carta do monte ou do descarte e depois descarte uma carta. O objetivo é organizar as 9 cartas em trincas ou sequências válidas para bater. Esta versão oferece treino local contra o computador.")}, confirmButton={TextButton(onClick={showRules=false}){Text("ENTENDI")}})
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
    var roomFilter by remember { mutableIntStateOf(0) }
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
    var roomsList by remember { mutableStateOf(org.json.JSONArray()) }
    var clubName by remember { mutableStateOf("") }
    var clubsList by remember { mutableStateOf(org.json.JSONArray()) }
    var tournamentTitle by remember { mutableStateOf("") }
    var tournamentsList by remember { mutableStateOf(org.json.JSONArray()) }
    var rankingList by remember { mutableStateOf(org.json.JSONArray()) }
    var chatMessages by remember { mutableStateOf(org.json.JSONArray()) }
    var chatDraft by remember { mutableStateOf("") }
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

    // Atualiza lobby e clubes automaticamente e sincroniza partidas em andamento.
    LaunchedEffect(session, roomId) {
        while (session != null) {
            if (!busy) {
                try {
                    val currentSession = session ?: break
                    val currentRoom = roomId
                    if (currentRoom == null) {
                        roomsList = CachetaOnline.listRooms(currentSession).optJSONArray("rooms") ?: org.json.JSONArray()
                        clubsList = CachetaOnline.listClubs(currentSession).optJSONArray("clubs") ?: org.json.JSONArray()
                    } else {
                        val latestLobby = CachetaOnline.roomState(currentSession, currentRoom)
                        lobbyState = latestLobby
                        roomCode = latestLobby.optJSONObject("room")?.optString("code")?.takeIf { it.isNotBlank() }
                        chatMessages = CachetaOnline.listChat(currentSession, roomId = currentRoom)
                            .optJSONArray("messages") ?: org.json.JSONArray()
                        val roomStatus = latestLobby.optJSONObject("room")?.optString("status")
                        if (roomStatus == "playing" || roomStatus == "finished") {
                            val latestGame = CachetaOnline.myState(currentSession, currentRoom).optJSONObject("state")
                            if (latestGame != null) onlineState = latestGame
                        }
                    }
                } catch (_: Exception) {
                    // Erros transitórios não encerram a tela; a próxima tentativa tenta novamente.
                }
            }
            delay(if (roomId == null) 5000 else 2500)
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
            Text("Conta conectada • mesas para até 10 jogadores",color=Cream,fontSize=12.sp)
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
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("MESAS DISPONÍVEIS",color=Color.White,fontWeight=FontWeight.Black,fontSize=14.sp)
                TextButton(enabled=!busy,onClick={ launchTask("Buscando mesas...") { roomsList=CachetaOnline.listRooms(session!!).optJSONArray("rooms") ?: org.json.JSONArray() } }) { Text("ATUALIZAR",color=Color(0xFFFFDDE1)) }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=roomFilter==0,onClick={roomFilter=0},label={Text("TODAS")})
                FilterChip(selected=roomFilter==5,onClick={roomFilter=5},label={Text("5 PONTOS")})
                FilterChip(selected=roomFilter==7,onClick={roomFilter=7},label={Text("7 PONTOS")})
            }
            if (roomsList.length()==0) {
                Text("Nenhuma mesa pública aguardando jogadores. Crie uma mesa ou atualize a lista.",color=Cream,fontSize=11.sp)
            } else {
                for (i in 0 until roomsList.length()) {
                    val room=roomsList.optJSONObject(i) ?: continue
                    if (roomFilter==0 || room.optInt("target_points")==roomFilter) {
                    Row(Modifier.fillMaxWidth().background(Color(0xFF242424),RoundedCornerShape(12.dp)).border(1.dp,Color(0xFFB51224),RoundedCornerShape(12.dp)).padding(10.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(room.optString("title","Mesa dos Reis"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
                            Text(room.optString("code")+" • "+room.optInt("playerCount")+"/"+room.optInt("max_players",10)+" jogadores • "+room.optInt("target_points")+" pontos",color=Color(0xFFFFDDE1),fontSize=10.sp)
                        }
                        Button(enabled=!busy && room.optInt("playerCount")<room.optInt("max_players",10),onClick={ launchTask("Entrando na mesa...") { val result=CachetaOnline.joinRoom(session!!,room.optString("code")); roomId=result.optString("roomId").takeIf{it.isNotBlank()}; if(roomId!=null) { lobbyState=CachetaOnline.roomState(session!!,roomId!!); status="Você entrou na mesa." } } },colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB51224),contentColor=Color.White)) { Text("ENTRAR",fontSize=10.sp) }
                    }
                    Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Divider(color=Color(0xFFB51224), thickness=1.dp)
            Text("COMUNIDADE DOS REIS",color=Color.White,fontWeight=FontWeight.Black,fontSize=15.sp)
            Text("Clubes, torneios e classificação dos jogadores",color=Cream,fontSize=11.sp)
            OutlinedTextField(value=clubName,onValueChange={clubName=it},label={Text("Nome do clube")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(enabled=!busy && clubName.trim().length>=3,onClick={
                    launchTask("Criando clube...") {
                        CachetaOnline.createClub(session!!,clubName.trim())
                        clubName=""
                        clubsList=CachetaOnline.listClubs(session!!).optJSONArray("clubs") ?: org.json.JSONArray()
                        status="Clube criado."
                    }
                },colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB51224))) { Text("CRIAR CLUBE") }
                OutlinedButton(enabled=!busy,onClick={
                    launchTask("Carregando clubes...") {
                        clubsList=CachetaOnline.listClubs(session!!).optJSONArray("clubs") ?: org.json.JSONArray()
                        status="Clubes atualizados."
                    }
                }) { Text("VER CLUBES") }
            }
            if(clubsList.length()>0) {
                Text("CLUBES PÚBLICOS",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                for(i in 0 until clubsList.length()) {
                    val club=clubsList.optJSONObject(i) ?: continue
                    Text("♟ "+club.optString("name")+" • "+club.optString("description"),color=Cream,fontSize=11.sp)
                }
            }
            Divider(color=Color(0xFF555555), thickness=1.dp)
            OutlinedTextField(value=tournamentTitle,onValueChange={tournamentTitle=it},label={Text("Nome do torneio")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(enabled=!busy && tournamentTitle.trim().length>=3,onClick={
                    launchTask("Criando torneio...") {
                        CachetaOnline.createTournament(session!!,tournamentTitle.trim())
                        tournamentTitle=""
                        tournamentsList=CachetaOnline.listTournaments(session!!).optJSONArray("tournaments") ?: org.json.JSONArray()
                        status="Torneio criado."
                    }
                },colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB51224))) { Text("CRIAR TORNEIO") }
                OutlinedButton(enabled=!busy,onClick={
                    launchTask("Carregando torneios...") {
                        tournamentsList=CachetaOnline.listTournaments(session!!).optJSONArray("tournaments") ?: org.json.JSONArray()
                        status="Torneios atualizados."
                    }
                }) { Text("VER TORNEIOS") }
            }
            if(tournamentsList.length()>0) {
                Text("TORNEIOS ABERTOS",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                for(i in 0 until tournamentsList.length()) {
                    val tournament=tournamentsList.optJSONObject(i) ?: continue
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tournament.optString("title"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
                            Text(tournament.optString("status")+" • até "+tournament.optInt("max_players")+" jogadores",color=Cream,fontSize=10.sp)
                        }
                        TextButton(enabled=!busy,onClick={
                            launchTask("Inscrevendo no torneio...") {
                                CachetaOnline.joinTournament(session!!,tournament.optString("id"))
                                status="Inscrição realizada."
                                tournamentsList=CachetaOnline.listTournaments(session!!).optJSONArray("tournaments") ?: org.json.JSONArray()
                            }
                        }) { Text("PARTICIPAR",color=Color(0xFFFFDDE1),fontSize=10.sp) }
                    }
                }
            }
            Divider(color=Color(0xFF555555), thickness=1.dp)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("RANKING DOS REIS",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
                TextButton(enabled=!busy,onClick={
                    launchTask("Carregando ranking...") {
                        rankingList=CachetaOnline.leaderboard(session!!).optJSONArray("ranking") ?: org.json.JSONArray()
                        status="Ranking atualizado."
                    }
                }) { Text("ATUALIZAR",color=Color(0xFFFFDDE1)) }
            }
            for(i in 0 until rankingList.length()) {
                val player=rankingList.optJSONObject(i) ?: continue
                Text((i+1).toString()+"º  "+player.optString("user_id").take(8)+" • "+player.optInt("games_won")+" vitórias / "+player.optInt("games_played")+" partidas",color=Cream,fontSize=11.sp)
            }
            TextButton(onClick={CachetaSessionStore.clear(context);session=null;status="Sessão encerrada."}) { Text("SAIR DA CONTA",color=Cream) }
        } else {
            Text("MESA ONLINE",color=Gold,fontWeight=FontWeight.Bold)
            Text("CHAT DA MESA",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
            Column(Modifier.fillMaxWidth().heightIn(max=190.dp).background(Color(0xFF101010),RoundedCornerShape(10.dp)).padding(9.dp)) {
                if (chatMessages.length() == 0) {
                    Text("Nenhuma mensagem ainda. Dê as boas-vindas aos jogadores!",color=Color.LightGray,fontSize=11.sp)
                } else {
                    for (index in 0 until chatMessages.length()) {
                        val message = chatMessages.optJSONObject(index) ?: continue
                        val sender = message.optString("sender_id")
                        Text((if (sender == session?.userId) "Você" else sender.take(8))+": "+message.optString("body"),
                            color=if (sender == session?.userId) Color(0xFFFFDDE1) else Cream,fontSize=11.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                OutlinedTextField(value=chatDraft,onValueChange={chatDraft=it.take(500)},label={Text("Mensagem")},singleLine=true,modifier=Modifier.weight(1f))
                Button(enabled=!busy && chatDraft.isNotBlank(),onClick={
                    val message=chatDraft.trim()
                    launchTask("Enviando mensagem...") {
                        CachetaOnline.sendChat(session!!,message,roomId=roomId!!)
                        chatDraft=""
                        chatMessages=CachetaOnline.listChat(session!!,roomId=roomId!!).optJSONArray("messages") ?: org.json.JSONArray()
                        status="Mensagem enviada."
                    }
                },colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB51224))) { Text("ENVIAR",fontSize=10.sp) }
            }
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
            val waitingPlayers = lobbyState?.optJSONArray("players")
            val waitingRoom = lobbyState?.optJSONObject("room")
            val readyCount = waitingPlayers?.let { players ->
                (0 until players.length()).count { index -> players.optJSONObject(index)?.optBoolean("ready") == true }
            } ?: 0
            val roomCapacity = waitingRoom?.optInt("max_players", 10) ?: 10
            val minimumReady = (roomCapacity + 1) / 2
            var startCountdown by remember(roomId) { mutableIntStateOf(0) }
            LaunchedEffect(roomId, roomIsWaiting, canStartGame, readyCount, minimumReady) {
                if (roomId != null && roomIsWaiting && canStartGame && readyCount >= minimumReady) {
                    startCountdown = 10
                    repeat(10) {
                        delay(1000)
                        startCountdown = 9 - it
                    }
                    val latest = CachetaOnline.roomState(session!!, roomId!!)
                    val latestPlayers = latest.optJSONArray("players")
                    val latestReady = latestPlayers?.let { players ->
                        (0 until players.length()).count { index -> players.optJSONObject(index)?.optBoolean("ready") == true }
                    } ?: 0
                    val latestRoom = latest.optJSONObject("room")
                    val stillWaiting = latestRoom?.optString("status") == "waiting"
                    val latestCapacity = latestRoom?.optInt("max_players", 10) ?: 10
                    if (stillWaiting && latestReady >= (latestCapacity + 1) / 2) {
                        try {
                            CachetaOnline.startGame(session!!, roomId!!)
                            onlineState = CachetaOnline.myState(session!!, roomId!!).optJSONObject("state")
                            status = "Contagem concluída. Partida iniciada!"
                            lobbyState = CachetaOnline.roomState(session!!, roomId!!)
                        } catch (error: Exception) {
                            status = error.message ?: "Não foi possível iniciar a partida."
                            lobbyState = CachetaOnline.roomState(session!!, roomId!!)
                        }
                    }
                    startCountdown = 0
                } else {
                    startCountdown = 0
                }
            }
            if (roomIsWaiting) {
                Text("PRONTOS: $readyCount / $minimumReady necessários para iniciar", color=Gold, fontSize=12.sp, fontWeight=FontWeight.Bold)
                if (startCountdown > 0) {
                    Text("A PARTIDA COMEÇA EM $startCountdown", color=Color(0xFFFFD54F), fontSize=20.sp, fontWeight=FontWeight.Black)
                } else if (readyCount < minimumReady) {
                    Text("Aguardando metade dos lugares ficar pronta.", color=Cream, fontSize=11.sp)
                }
            }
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
                val hand=state.optJSONArray("myHand")
                val discard=state.optJSONArray("discard")
                OnlineTableView(
                    players=lobbyPlayers,
                    myUserId=session?.userId,
                    mySeat=mySeat,
                    turnSeat=state.optInt("turnSeat", -1),
                    myHandCount=hand?.length() ?: 0,
                    stockCount=state.optJSONArray("stock")?.length() ?: 0,
                    discardLabel=discard?.optJSONObject((discard.length()-1).coerceAtLeast(0))?.let { onlineCardLabel(it) } ?: "—"
                )
                Text(if (!isPlaying) "PARTIDA PAUSADA OU ENCERRADA" else if (myTurn) "É SUA VEZ" else "AGUARDANDO SUA VEZ", color=if (myTurn) Gold else Cream, fontWeight=FontWeight.Bold)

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
                val burnedRounds=(state.optJSONObject("burnedRounds")?.optInt(session?.userId ?: "",0) ?: 0).coerceAtMost(3)
                if (burnedRounds > 0) {
                    Text("QUEIMADO: $burnedRounds RODADA(S) RESTANTE(S) • COMPRE SOMENTE DO MONTE",
                        color=Color(0xFFFF8A80),fontSize=11.sp,fontWeight=FontWeight.Black)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(enabled=!busy && myTurn && !mustDiscard,onClick={
                        launchTask("Comprando do monte...") {
                            CachetaOnline.gameAction(session!!,roomId!!,"draw_stock")
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            status="Carta comprada."
                        }
                    }) { Text("COMPRAR MONTE") }
                    OutlinedButton(enabled=!busy && myTurn && !mustDiscard && burnedRounds==0 && discard!=null && discard.length()>0,onClick={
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
                            val label=onlineCardLabel(card)
                            val red=label.contains("♥") || label.contains("♦")
                            Box(
                                Modifier.width(48.dp).height(68.dp)
                                    .background(if(myTurn && !busy) Color.White else Color(0xFFE1E1E1),RoundedCornerShape(7.dp))
                                    .border(1.dp,if(myTurn && !busy) Gold else Color.LightGray,RoundedCornerShape(7.dp))
                                    .clickable(enabled=!busy && myTurn) {
                                        launchTask("Descartando carta...") {
                                            CachetaOnline.gameAction(session!!,roomId!!,"discard",card.optInt("id",-1))
                                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                                            status="Descarte realizado."
                                        }
                                    }.padding(4.dp),
                                contentAlignment=Alignment.Center
                            ) {
                                Text(label,color=if(red) Color(0xFFC62845) else Color(0xFF171717),fontSize=16.sp,fontWeight=FontWeight.Black)
                            }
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
                    OutlinedButton(enabled=!busy && myTurn && burnedRounds==0,onClick={
                        launchTask("Validando batida atravessada...") {
                            val result=CachetaOnline.batAcross(session!!,roomId!!)
                            onlineState=CachetaOnline.myState(session!!,roomId!!).optJSONObject("state")
                            status=if(result.optJSONObject("result")?.optBoolean("valid")==true)
                                "Batida atravessada válida! Rodada encerrada."
                            else "Batida errada. Você ficou queimado por 3 rodadas."
                        }
                    },modifier=Modifier.fillMaxWidth()) { Text("BATER ATRAVESSADO") }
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
private fun OnlineTableView(
    players: org.json.JSONArray?,
    myUserId: String?,
    mySeat: Int,
    turnSeat: Int,
    myHandCount: Int,
    stockCount: Int,
    discardLabel: String
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(310.dp)
            .background(Color(0xFF080B12), RoundedCornerShape(18.dp))
            .padding(5.dp),
        contentAlignment=Alignment.Center
    ) {
        Box(
            Modifier.fillMaxWidth(.94f).height(222.dp)
                .background(Color(0xFF075B35), RoundedCornerShape(50))
                .border(7.dp, Color(0xFF18251E), RoundedCornerShape(50))
                .border(1.dp, Color(0xFF2EB875), RoundedCornerShape(50)),
            contentAlignment=Alignment.Center
        ) {
            Row(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.size(42.dp,58.dp).background(Color(0xFF9D1827),RoundedCornerShape(6.dp)).border(2.dp,Color.White,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
                        Text("♠",color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Black)
                    }
                    Text("MONTE $stockCount",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold)
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.size(42.dp,58.dp).background(Color.White,RoundedCornerShape(6.dp)).border(2.dp,Color(0xFFE3263D),RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
                        Text(discardLabel,color=if(discardLabel.contains("♥") || discardLabel.contains("♦")) Color(0xFFC62845) else Color(0xFF171717),fontSize=13.sp,fontWeight=FontWeight.Black)
                    }
                    Text("DESCARTE",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold)
                }
            }
            Text("REIS DA CACHETA",Modifier.align(Alignment.BottomCenter).padding(bottom=18.dp),color=Color.White.copy(alpha=.28f),fontSize=10.sp,fontWeight=FontWeight.Black)
        }
        val playerCount=players?.length() ?: 0
        for(index in 0 until playerCount) {
            val player=players?.optJSONObject(index) ?: continue
            val seat=player.optInt("seat",-1)
            if(seat !in 0..9) continue
            val relative=if(mySeat>=0) (seat-mySeat+10)%10 else seat
            val angle=Math.PI/2.0 + relative*(2.0*Math.PI/10.0)
            val x=maxWidth*.5f + maxWidth*.36f*kotlin.math.cos(angle).toFloat() - 34.dp
            val y=132.dp + 92.dp*kotlin.math.sin(angle).toFloat() - 25.dp
            val userId=player.optString("userId","Jogador")
            val isMe=userId==myUserId
            val active=seat==turnSeat
            Column(
                Modifier.offset(x=x,y=y).width(68.dp)
                    .background(if(active) Color(0xFF263D2E) else Color(0xFF151922),RoundedCornerShape(10.dp))
                    .border(if(active) 2.dp else 1.dp,if(active) Color(0xFFFFD54F) else Color(0xFF667080),RoundedCornerShape(10.dp))
                    .padding(vertical=4.dp,horizontal=3.dp),
                horizontalAlignment=Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(27.dp).background(if(isMe) Color(0xFFE3263D) else Color(0xFF263B69),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                    Text(if(isMe) "♛" else "●",color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Black)
                }
                Text(if(isMe) "VOCÊ" else "LUGAR " + (seat+1),color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Black,maxLines=1)
                Text(if(active) "SUA VEZ" else if(player.optBoolean("ready")) "PRONTO" else "AGUARDA",color=if(active) Color(0xFFFFD54F) else Color(0xFFD0D5DD),fontSize=7.sp,fontWeight=FontWeight.Bold,maxLines=1)
            }
        }
        Text("$myHandCount CARTAS",Modifier.align(Alignment.BottomCenter).padding(bottom=2.dp),color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Black)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameTable(state: GameState, onGame:(GameState)->Unit, onExit:()->Unit) {
    val me=state.players[0]
    val opponent=state.players[1]
    val spaces = remember(me.hand) { CachetaEngine.organizeHand(me.hand) }
    var discardBounds by remember { mutableStateOf<Rect?>(null) }
    var draggingCardId by remember { mutableIntStateOf(-1) }
    var dragPosition by remember { mutableStateOf(Offset.Zero) }
    var secondsLeft by remember { mutableIntStateOf(15) }
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(state.turn, state.finished) {
        secondsLeft = 15
        if (!state.finished && state.turn == 0) {
            repeat(15) { tick ->
                delay(1000)
                secondsLeft = 14 - tick
            }
            val current = latestState
            if (!current.finished && current.turn == 0) {
                val afterDraw = if (current.mustDiscard) current else CachetaEngine.drawStock(current)
                val card = afterDraw.players.firstOrNull()?.hand?.minByOrNull { it.rank }
                if (card != null && afterDraw.mustDiscard) onGame(CachetaEngine.discard(afterDraw, card.id))
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF080808)).padding(horizontal=6.dp,vertical=4.dp)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Column { Text("REIS DA CACHETA",color=Color.White,fontWeight=FontWeight.Black,fontSize=18.sp); Text("MESA DE JOGO",color=Color.LightGray,fontSize=9.sp,fontWeight=FontWeight.Bold) }
                TextButton(onClick=onExit) { Text("SAIR",color=Color.White,fontWeight=FontWeight.Bold) }
            }
            Row(Modifier.fillMaxWidth().background(Color(0xFF1A1A1A),RoundedCornerShape(12.dp)).border(1.dp,Color(0xFFE3263D),RoundedCornerShape(12.dp)).padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Column { Text("VOCÊ",color=Color(0xFFFFDDE1),fontSize=9.sp); Text(me.points.toString()+" pts",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Black) }
                Text("×",color=Color(0xFFE3263D),fontSize=20.sp,fontWeight=FontWeight.Black)
                Column(horizontalAlignment=Alignment.End) { Text("ADVERSÁRIO",color=Color(0xFFFFDDE1),fontSize=9.sp); Text(opponent.points.toString()+" pts",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Black) }
                Text("META "+state.targetPoints,color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Black)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(.91f).background(Brush.verticalGradient(listOf(Color(0xFF851322),Color(0xFF3A080F),Color(0xFF620B17))),RoundedCornerShape(50)).border(5.dp,Color(0xFF252525),RoundedCornerShape(50)).padding(12.dp),contentAlignment=Alignment.Center) {
                    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween) {
                        PlayerBadge("ADVERSÁRIO",opponent.hand.size,true,opponent.points)
                        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            Text("TEMPO: ${secondsLeft}s",color=if(secondsLeft<=5) Color(0xFFFF5252) else Color(0xFFFFD54F),fontSize=13.sp,fontWeight=FontWeight.Black)
                            Text(state.message,color=Color.White,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                            Row(horizontalArrangement=Arrangement.spacedBy(22.dp),verticalAlignment=Alignment.CenterVertically) {
                                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text("MONTE",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Black)
                                    Box(Modifier.size(width=60.dp,height=86.dp).background(Brush.linearGradient(listOf(Color(0xFFE3263D),Color(0xFF700D1A))),RoundedCornerShape(8.dp)).border(2.dp,Color.White,RoundedCornerShape(8.dp)).clickable { onGame(CachetaEngine.drawStock(state)) },contentAlignment=Alignment.Center) { Text("♠",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Black) }
                                    Text(state.stock.size.toString(),color=Color.White,fontSize=9.sp)
                                }
                                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text("DESCARTE",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Black)
                                    val top=state.discard.lastOrNull()
                                    Box(Modifier.size(width=60.dp,height=86.dp).onGloballyPositioned { discardBounds = it.boundsInRoot() }.background(Color.White,RoundedCornerShape(8.dp)).border(2.dp,Color(0xFFE3263D),RoundedCornerShape(8.dp)).clickable { if (me.burnedRounds <= 0) onGame(CachetaEngine.drawDiscard(state)) },contentAlignment=Alignment.Center) { Text(top?.label ?: "—",color=if(top?.red==true) Color(0xFFC62845) else Color(0xFF171717),fontSize=22.sp,fontWeight=FontWeight.Black) }
                                    Text(state.discard.size.toString(),color=Color.White,fontSize=9.sp)
                                }
                            }
                            if (!state.finished && state.mustDiscard && me.hand.size==10 && CachetaEngine.isCacheta(me.hand)) Button(onClick={onGame(CachetaEngine.batWithTen(state))},colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFE3263D),contentColor=Color.White)) { Text("BATER COM 10 CARTAS",fontWeight=FontWeight.Black) }
                            if (!state.finished && state.mustDiscard && me.burnedRounds == 0) OutlinedButton(onClick={onGame(CachetaEngine.tryBatAcross(state))},border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFFFFD54F))) { Text("BATER ATRAVESSADO",color=Color(0xFFFFD54F),fontWeight=FontWeight.Black) }
                            if (me.burnedRounds > 0) Text("QUEIMADO: ${me.burnedRounds} RODADAS • NÃO PEGA DESCARTE",color=Color(0xFFFF8A80),fontSize=10.sp,fontWeight=FontWeight.Black)
                            if(state.finished) {
                                Text(if(state.message.contains("VOCÊ")) "🏆 VOCÊ VENCEU!" else "RODADA ENCERRADA",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Black)
                                if(!state.matchFinished) Button(onClick={onGame(CachetaEngine.nextRound(state))},colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFE3263D),contentColor=Color.White)) { Text("PRÓXIMA RODADA") }
                            } else Text(if(state.mustDiscard) "ESCOLHA UMA CARTA" else "COMPRE UMA CARTA",color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Black)
                        }
                        PlayerBadge("VOCÊ",me.hand.size,false,me.points)
                    }
                }
            }
            Text("ORGANIZE SUAS CARTAS • 3 ESPAÇOS",color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Black)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                spaces.forEachIndexed { index, group ->
                    Column(Modifier.weight(1f).height(66.dp).background(Color(0xFF202020),RoundedCornerShape(8.dp)).border(1.dp,Color(0xFFE3263D),RoundedCornerShape(8.dp)).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Text("ESPAÇO ${index+1}",color=Color(0xFFFFDDE1),fontSize=9.sp,fontWeight=FontWeight.Black)
                        Text(if(group.isEmpty()) "Aguardando cartas" else group.joinToString("  ") { it.label },color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Bold,maxLines=2)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(if(state.mustDiscard) "ARRASTE A CARTA ATÉ O DESCARTE" else "CARTAS ORGANIZADAS AUTOMATICAMENTE",color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Black)
                Text(me.hand.size.toString()+" CARTAS",color=Color(0xFFFFDDE1),fontSize=10.sp,fontWeight=FontWeight.Bold)
            }
            FlowRow(Modifier.fillMaxWidth().padding(top=3.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp),maxItemsInEachRow=6) {
                me.hand.sortedWith(compareBy<Card>({it.suit?.ordinal ?: 4},{it.rank})).forEach { card ->
                    val enabled=state.mustDiscard && !state.finished
                    var cardOrigin by remember(card.id) { mutableStateOf(Offset.Zero) }
                    Box(Modifier.width(54.dp).height(70.dp)
                        .onGloballyPositioned { cardOrigin = it.positionInRoot() }
                        .pointerInput(card.id, enabled) {
                            detectDragGestures(
                                onDragStart = { dragPosition = cardOrigin + it; draggingCardId = card.id },
                                onDrag = { change, amount -> change.consume(); dragPosition += amount },
                                onDragEnd = {
                                    if (enabled && draggingCardId == card.id && discardBounds?.contains(dragPosition) == true)
                                        onGame(CachetaEngine.discard(state, card.id))
                                    draggingCardId = -1
                                },
                                onDragCancel = { draggingCardId = -1 }
                            )
                        }
                        .background(Color.White,RoundedCornerShape(7.dp))
                        .border(1.dp,if(draggingCardId==card.id) Color(0xFFE3263D) else Color.LightGray,RoundedCornerShape(7.dp))
                        .padding(3.dp),contentAlignment=Alignment.Center) {
                        Text(card.label,color=if(card.red) Color(0xFFC62845) else Color(0xFF171717),fontSize=17.sp,fontWeight=FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBadge(name:String,cards:Int,bot:Boolean,points:Int) {
    Row(Modifier.background(Panel,RoundedCornerShape(14.dp)).border(1.dp,Gold.copy(alpha=.38f),RoundedCornerShape(14.dp)).padding(horizontal=10.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(Color(0xFF30285B),RoundedCornerShape(50)).border(1.dp,Gold.copy(alpha=.75f),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
            Text(if(bot) "🤖" else "👑",fontSize=20.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(name,color=Gold,fontWeight=FontWeight.Black,fontSize=10.sp)
            Text(cards.toString() + " cartas  •  " + points + " pts",color=Cream,fontSize=10.sp)
        }
    }
}
