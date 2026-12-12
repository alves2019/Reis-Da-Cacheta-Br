package br.com.reisdacacheta

import kotlin.random.Random

enum class Suit(val symbol: String) { OUROS("♦"), COPAS("♥"), ESPADAS("♠"), PAUS("♣") }
data class Card(val id: Int, val rank: Int, val suit: Suit?, val joker: Boolean = false) {
    val label: String get() = if (joker) "COR" else (when(rank){1->"A";11->"J";12->"Q";13->"K";else->rank.toString()}) + (suit?.symbol ?: "")
    val red: Boolean get() = suit == Suit.OUROS || suit == Suit.COPAS
}
data class Player(val name: String, val hand: List<Card>, val points: Int = 0, val bot: Boolean = false)
data class GameState(
    val players: List<Player>, val stock: List<Card>, val discard: List<Card>,
    val turn: Int = 0, val selected: Int? = null, val mustDiscard: Boolean = false,
    val message: String = "Sua vez: compre uma carta.", val finished: Boolean = false,
    val round: Int = 1
)

object CachetaEngine {
    fun newGame(): GameState {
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
            players = listOf(Player("Você", hands[0]), Player("Computador", hands[1], bot = true)),
            stock = stock.drop(1), discard = listOf(stock.first()), message = "Compre do monte ou pegue o descarte."
        )
    }

    fun drawStock(s: GameState): GameState {
        if (s.finished || s.mustDiscard || s.stock.isEmpty()) return s.copy(message = "Não há cartas no monte.")
        return s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = it[0].hand + s.stock.last()) },
            stock = s.stock.dropLast(1), mustDiscard = true, message = "Escolha uma carta para descartar.")
    }
    fun drawDiscard(s: GameState): GameState {
        if (s.finished || s.mustDiscard || s.discard.isEmpty()) return s
        val c = s.discard.last()
        return s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = it[0].hand + c) },
            discard = s.discard.dropLast(1), mustDiscard = true, message = "Você pegou o descarte. Descarte uma carta.")
    }
    fun batWithTen(s: GameState): GameState {
        if (s.finished || !s.mustDiscard || s.players[0].hand.size != 10 || !isCacheta(s.players[0].hand)) return s
        return s.copy(finished = true, mustDiscard = false, message = "VOCÊ BATEU COM 10 CARTAS! Vitória na rodada.")
    }

    fun discard(s: GameState, cardId: Int): GameState {
        if (!s.mustDiscard || s.finished) return s
        val hand = s.players[0].hand
        val card = hand.firstOrNull { it.id == cardId } ?: return s
        val nextHand = hand.filterNot { it.id == cardId }
        if (isCacheta(nextHand)) return s.copy(players = s.players.toMutableList().also { it[0] = it[0].copy(hand = nextHand) },
            discard = s.discard + card, finished = true, message = "VOCÊ BATEU! Vitória na rodada.")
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
        return if (isCacheta(finalHand)) s.copy(players = s.players.toMutableList().also { it[1] = bot.copy(hand = finalHand) },
            stock = newStock, discard = newDiscard + chosen, finished = true, message = "O computador bateu. Rodada encerrada.")
        else s.copy(players = s.players.toMutableList().also { it[1] = bot.copy(hand = finalHand) },
            stock = newStock, discard = newDiscard + chosen, turn = 0)
    }
    private fun chooseDiscard(hand: List<Card>): Card {
        return hand.filterNot { c -> hand.count { it.rank == c.rank && !it.joker } >= 2 ||
            hand.any { it.suit == c.suit && kotlin.math.abs(it.rank - c.rank) <= 2 && !it.joker } }
            .minByOrNull { it.rank } ?: hand.minBy { it.rank }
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
        if (sameRank && normal.size + jokers >= 3) return true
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
