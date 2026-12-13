package br.com.reisdacacheta

import kotlin.random.Random

enum class Suit(val symbol: String) { OUROS("♦"), COPAS("♥"), ESPADAS("♠"), PAUS("♣") }
data class Card(val id: Int, val rank: Int, val suit: Suit?, val joker: Boolean = false) {
    val label: String get() = if (joker) "COR" else (when(rank){1->"A";11->"J";12->"Q";13->"K";else->rank.toString()}) + (suit?.symbol ?: "")
    val red: Boolean get() = suit == Suit.OUROS || suit == Suit.COPAS
}
data class Player(val name: String, val hand: List<Card>, val points: Int = 0, val bot: Boolean = false, val burnedRounds: Int = 0)
data class GameState(
    val players: List<Player>, val stock: List<Card>, val discard: List<Card>,
    val turn: Int = 0, val selected: Int? = null, val mustDiscard: Boolean = false,
    val message: String = "Sua vez: compre uma carta.", val finished: Boolean = false,
    val round: Int = 1, val targetPoints: Int = 5, val matchFinished: Boolean = false
)

object CachetaEngine {
    fun newGame(targetPoints: Int = 5): GameState {
        val cards = buildList {
            var id = 0
            repeat(2) {
                Suit.values().forEach { suit -> (1..13).forEach { rank -> add(Card(id++, rank, suit)) } }
                repeat(2) { add(Card(id++, 0, null, true)) }
            }
        }.shuffled()
        val hands = listOf(cards.take(9), cards.drop(9).take(9))
        val stock = cards.drop(18)
        return GameState(
            players = listOf(Player("Você", hands[0], points = targetPoints), Player("Computador", hands[1], points = targetPoints, bot = true)),
            stock = stock.drop(1), discard = listOf(stock.first()), message = "Compre do monte ou pegue o descarte.", targetPoints = targetPoints
        )
    }

    fun nextRound(s: GameState): GameState {
        if (!s.finished || s.matchFinished || s.players.count { it.points > 0 } < 2) return s
        val dealt = newGame(s.targetPoints)
        val players = dealt.players.mapIndexed { index, fresh ->
            val old = s.players[index]
            fresh.copy(name = old.name, points = old.points, bot = old.bot)
        }
        return dealt.copy(players = players, round = s.round + 1,
            message = "Rodada ${s.round + 1}. Sua vez: compre uma carta.")
    }

    private fun finishRound(s: GameState, winnerIndex: Int, winningCards: Int): GameState {
        val penalty = if (winningCards >= 10) 2 else 1
        val updated = s.players.mapIndexed { index, player ->
            if (index == winnerIndex || player.points <= 0) player
            else player.copy(points = (player.points - penalty).coerceAtLeast(0))
        }
        val remaining = updated.filter { it.points > 0 }
        val matchOver = remaining.size <= 1
        val winner = remaining.firstOrNull()?.name ?: updated[winnerIndex].name
        val result = if (matchOver) "PARTIDA ENCERRADA: $winner venceu!" else
            "${updated[winnerIndex].name} bateu com $winningCards CARTAS. Adversários perdem $penalty ponto(s)."
        return s.copy(players = updated, finished = true, matchFinished = matchOver,
            mustDiscard = false, message = result)
    }

    fun drawStock(s: GameState): GameState {
        if (s.finished || s.mustDiscard || s.stock.isEmpty()) return s.copy(message = "Não há cartas no monte.")
        return s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = it[0].hand + s.stock.last()) },
            stock = s.stock.dropLast(1), mustDiscard = true, message = "Escolha uma carta para descartar.")
    }
    fun drawDiscard(s: GameState): GameState {
        if (s.finished || s.mustDiscard || s.discard.isEmpty() || s.players[0].burnedRounds > 0) return s.copy(message = if (s.players[0].burnedRounds > 0) "Você está queimado: compre do monte." else s.message)
        val c = s.discard.last()
        return s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = it[0].hand + c) },
            discard = s.discard.dropLast(1), mustDiscard = true, message = "Você pegou o descarte. Descarte uma carta.")
    }
    fun batWithTen(s: GameState): GameState {
        if (s.finished || !s.mustDiscard || s.players[0].hand.size != 10 || !isCacheta(s.players[0].hand)) return s
        return finishRound(s, winnerIndex = 0, winningCards = 10)
    }

    fun tryBatAcross(s: GameState): GameState {
        if (s.finished || !s.mustDiscard || s.players[0].burnedRounds > 0) return s
        if (isCacheta(s.players[0].hand)) return finishRound(s, winnerIndex = 0, winningCards = s.players[0].hand.size)
        val updated = s.players.toMutableList()
        updated[0] = updated[0].copy(burnedRounds = 3)
        return s.copy(players = updated, message = "Batida atravessada errada! Você ficará queimado por 3 rodadas.")
    }

    fun discard(s: GameState, cardId: Int): GameState {
        if (!s.mustDiscard || s.finished) return s
        val hand = s.players[0].hand
        val card = hand.firstOrNull { it.id == cardId } ?: return s
        val nextHand = hand.filterNot { it.id == cardId }
        if (isCacheta(nextHand)) return finishRound(s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = nextHand) }, discard = s.discard + card), winnerIndex = 0, winningCards = 9)
        var n = s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = nextHand) },
            discard = s.discard + card, mustDiscard = false, selected = null, turn = 1, message = "Vez do computador…")
        n = botTurn(n)
        return n.copy(message = if (n.finished) n.message else "Sua vez: compre uma carta.")
    }
    private fun botTurn(s: GameState): GameState {
        if (s.finished) return s
        if (s.stock.isEmpty()) return s.copy(message = "Monte encerrado. Inicie outra rodada.", finished = true)
        val bot = s.players[1]
        val takeDiscard = s.discard.isNotEmpty() && Random.nextBoolean()
        val drawn = if (takeDiscard) s.discard.last() else s.stock.last()
        val hand = bot.hand + drawn
        val newDiscard = if (takeDiscard) s.discard.dropLast(1) else s.discard
        val newStock = if (takeDiscard) s.stock else s.stock.dropLast(1)
        val chosen = chooseDiscard(hand)
        val finalHand = hand.filterNot { it.id == chosen.id }
        return if (isCacheta(finalHand)) finishRound(s.copy(players = s.players.toMutableList().also { it[1] = bot.copy(hand = finalHand) }, stock = newStock, discard = newDiscard + chosen), winnerIndex = 1, winningCards = 9)
        else s.copy(players = s.players.toMutableList().also { players ->
            players[1] = bot.copy(hand = finalHand)
            players[0] = players[0].copy(burnedRounds = (players[0].burnedRounds - 1).coerceAtLeast(0))
        }, stock = newStock, discard = newDiscard + chosen, turn = 0)
    }
    private fun chooseDiscard(hand: List<Card>): Card {
        return hand.filterNot { c -> hand.count { it.rank == c.rank && !it.joker } >= 2 ||
            hand.any { it.suit == c.suit && kotlin.math.abs(it.rank - c.rank) <= 2 && !it.joker } }
            .minByOrNull { it.rank } ?: hand.minBy { it.rank }
    }
    // Sugere automaticamente até três grupos, priorizando combinações válidas.
    fun organizeHand(hand: List<Card>): List<List<Card>> {
        val remaining = hand.toMutableList()
        val groups = mutableListOf<List<Card>>()
        while (remaining.size >= 3 && groups.size < 3) {
            var best: List<Card>? = null
            for (size in minOf(remaining.size, 10) downTo 3) {
                val candidate = remaining.combinations(size).firstOrNull { isMeld(it) }
                if (candidate != null) { best = candidate; break }
            }
            if (best == null) break
            groups.add(best)
            remaining.removeAll(best.toSet())
        }
        while (groups.size < 3) groups.add(emptyList())
        if (remaining.isNotEmpty()) {
            val sorted = remaining.sortedWith(compareBy<Card>({ it.suit?.ordinal ?: 4 }, { it.rank }))
            val target = groups.indexOfFirst { it.isEmpty() }.let { if (it < 0) 2 else it }
            groups[target] = groups[target] + sorted
        }
        return groups.take(3)
    }

    fun isCacheta(hand: List<Card>): Boolean = (hand.size == 9 || hand.size == 10) && canPartition(hand)
    private fun canPartition(cards: List<Card>): Boolean {
        if (cards.isEmpty()) return true
        val first = cards.first()
        val rest = cards.drop(1)
        for (size in 2..(cards.size - 1)) {
            val candidates = rest.combinations(size).map { listOf(first) + it }
            for (group in candidates) if (isMeld(group) && canPartition(cards.filterNot { it in group })) return true
        }
        return false
    }
    private fun isMeld(g: List<Card>): Boolean {
        if (g.size < 3) return false
        val jokers = g.count { it.joker }
        val normal = g.filterNot { it.joker }
        val sameRank = normal.map { it.rank }.distinct().size == 1 && normal.map { it.suit }.distinct().size == normal.size
        if (sameRank && g.size in 3..4 && normal.size + jokers == g.size) return true
        if (normal.isEmpty() || normal.map { it.suit }.distinct().size != 1) return false
        val ranks = normal.map { it.rank }.sorted()
        if (ranks.distinct().size != ranks.size) return false
        val gaps = ranks.zipWithNext().sumOf { (a,b) -> b-a-1 }
        return gaps <= jokers && (ranks.last() - ranks.first() + 1) <= g.size
    }
    private fun <T> List<T>.combinations(size: Int): List<List<T>> {
        if (size == 0) return listOf(emptyList())
        if (size > this.size) return emptyList()
        val out = mutableListOf<List<T>>()
        fun walk(start: Int, acc: MutableList<T>) {
            if (acc.size == size) { out.add(acc.toList()); return }
            for (i in start..this.size - (size - acc.size)) {
                acc.add(this[i]); walk(i + 1, acc); acc.removeAt(acc.lastIndex)
            }
        }
        walk(0, mutableListOf())
        return out
    }
}
