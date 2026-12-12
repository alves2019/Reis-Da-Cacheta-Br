package br.com.reisdacacheta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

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
            Column(Modifier.fillMaxSize().padding(26.dp), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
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
                Spacer(Modifier.height(20.dp))
                Text("MODO TREINO • 1 jogador + computador", color=Cream.copy(alpha=.65f), fontSize=12.sp)
            }
        } else GameTable(game!!, onGame={game=it}, onExit={game=null})
        if (showRules) AlertDialog(onDismissRequest={showRules=false}, title={Text("Regras básicas")}, text={Text("Cada jogador recebe 9 cartas. Na sua vez, compre uma carta do monte ou do descarte e depois descarte uma carta. O objetivo é organizar as 9 cartas em trincas ou sequências válidas para bater. Esta versão é um modo de treino local contra o computador.")}, confirmButton={TextButton(onClick={showRules=false}){Text("ENTENDI")}})
    }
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
