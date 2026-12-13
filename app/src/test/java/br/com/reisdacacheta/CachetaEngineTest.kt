package br.com.reisdacacheta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CachetaEngineTest {
    private fun card(id: Int, rank: Int, suit: Suit) = Card(id, rank, suit)
    private fun joker(id: Int) = Card(id, 0, null, joker = true)

    @Test
    fun newGameDealsNineCardsAndPreservesAllCards() {
        val state = CachetaEngine.newGame()

        assertEquals(9, state.players[0].hand.size)
        assertEquals(9, state.players[1].hand.size)
        assertEquals(108, state.players.sumOf { it.hand.size } + state.stock.size + state.discard.size)
        assertEquals(1, state.discard.size)
        assertFalse(state.mustDiscard)
    }

    @Test
    fun recognizesThreeRunsAndSetsAsACompleteCacheta() {
        val hand = listOf(
            card(1, 1, Suit.COPAS), card(2, 2, Suit.COPAS), card(3, 3, Suit.COPAS),
            card(4, 5, Suit.OUROS), card(5, 5, Suit.COPAS), card(6, 5, Suit.ESPADAS),
            card(7, 9, Suit.PAUS), card(8, 10, Suit.PAUS), card(9, 11, Suit.PAUS)
        )

        assertTrue(CachetaEngine.isCacheta(hand))
    }

    @Test
    fun rejectsNineCardsThatCannotBePartitionedIntoMelds() {
        val hand = listOf(
            card(1, 1, Suit.COPAS), card(2, 4, Suit.COPAS), card(3, 8, Suit.COPAS),
            card(4, 2, Suit.OUROS), card(5, 6, Suit.OUROS), card(6, 10, Suit.OUROS),
            card(7, 3, Suit.ESPADAS), card(8, 7, Suit.ESPADAS), card(9, 11, Suit.ESPADAS)
        )

        assertFalse(CachetaEngine.isCacheta(hand))
    }

    @Test
    fun jokerCanCompleteASequence() {
        val hand = listOf(
            card(1, 7, Suit.ESPADAS), joker(2), card(3, 9, Suit.ESPADAS),
            card(4, 2, Suit.OUROS), card(5, 2, Suit.COPAS), card(6, 2, Suit.PAUS),
            card(7, 11, Suit.COPAS), card(8, 12, Suit.COPAS), card(9, 13, Suit.COPAS)
        )

        assertTrue(CachetaEngine.isCacheta(hand))
    }

    @Test
    fun drawAndDiscardReturnTheTurnToTheHumanPlayer() {
        val initial = CachetaEngine.newGame()
        val drawn = CachetaEngine.drawStock(initial)

        assertEquals(10, drawn.players[0].hand.size)
        assertEquals(initial.stock.size - 1, drawn.stock.size)
        assertTrue(drawn.mustDiscard)

        val discarded = CachetaEngine.discard(drawn, drawn.players[0].hand.first().id)

        assertEquals(9, discarded.players[0].hand.size)
        assertEquals(0, discarded.turn)
        assertFalse(discarded.mustDiscard)
        assertNotEquals(initial, discarded)
    }

    @Test
    fun cannotDiscardBeforeDrawingOrDiscardACardNotInHand() {
        val initial = CachetaEngine.newGame()

        assertEquals(initial, CachetaEngine.discard(initial, initial.players[0].hand.first().id))

        val drawn = CachetaEngine.drawStock(initial)
        assertEquals(drawn, CachetaEngine.discard(drawn, -999))
    }
    @Test
    fun recognizesTenCardBatidaAndDeclaresItOnlyOnAValidTurn() {
        val validHand = listOf(
            card(1, 1, Suit.COPAS), card(2, 2, Suit.COPAS), card(3, 3, Suit.COPAS),
            card(4, 5, Suit.OUROS), card(5, 5, Suit.COPAS), card(6, 5, Suit.ESPADAS),
            card(7, 9, Suit.PAUS), card(8, 10, Suit.PAUS), card(9, 11, Suit.PAUS),
            card(10, 12, Suit.PAUS)
        )
        assertTrue(CachetaEngine.isCacheta(validHand))
        val initial = CachetaEngine.newGame()
        val state = initial.copy(
            players = initial.players.toMutableList().also { it[0] = it[0].copy(hand = validHand) },
            mustDiscard = true
        )
        val won = CachetaEngine.batWithTen(state)
        assertTrue(won.finished)
        assertFalse(won.mustDiscard)
        assertTrue(won.message.contains("10 CARTAS"))
    }

    @Test
    fun tenCardBatidaIsRejectedWhenHandIsInvalidOrItIsNotPlayersTurn() {
        val initial = CachetaEngine.newGame()
        val invalidHand = initial.players[0].hand + card(999, 7, Suit.OUROS)
        val invalidTurn = initial.copy(
            players = initial.players.toMutableList().also { it[0] = it[0].copy(hand = invalidHand) },
            mustDiscard = true
        )
        assertEquals(invalidTurn, CachetaEngine.batWithTen(invalidTurn))
        val validButNotTurn = initial.copy(mustDiscard = false)
        assertEquals(validButNotTurn, CachetaEngine.batWithTen(validButNotTurn))
    }

    @Test
    fun nineCardWinDeductsOnePointAndStartsNextRoundWithScores() {
        val initial = CachetaEngine.newGame(5)
        val winningHand = listOf(
            card(99, 4, Suit.OUROS),
            card(1, 1, Suit.COPAS), card(2, 2, Suit.COPAS), card(3, 3, Suit.COPAS),
            card(4, 5, Suit.OUROS), card(5, 5, Suit.COPAS), card(6, 5, Suit.ESPADAS),
            card(7, 9, Suit.PAUS), card(8, 10, Suit.PAUS), card(9, 11, Suit.PAUS)
        )
        val state = initial.copy(players = initial.players.toMutableList().also {
            it[0] = it[0].copy(hand = winningHand)
            it[1] = it[1].copy(points = 5)
        }, mustDiscard = true)
        val result = CachetaEngine.discard(state, winningHand.first().id)
        assertEquals(5, result.players[0].points)
        assertEquals(4, result.players[1].points)
        assertTrue(result.finished)
        val next = CachetaEngine.nextRound(result)
        assertEquals(2, next.round)
        assertEquals(5, next.players[0].points)
        assertEquals(4, next.players[1].points)
        assertEquals(9, next.players[0].hand.size)
    }

    @Test
    fun tenCardWinDeductsTwoPointsAndEliminatesAtZero() {
        val initial = CachetaEngine.newGame(5)
        val winningHand = listOf(
            card(1, 1, Suit.COPAS), card(2, 2, Suit.COPAS), card(3, 3, Suit.COPAS),
            card(4, 5, Suit.OUROS), card(5, 5, Suit.COPAS), card(6, 5, Suit.ESPADAS),
            card(7, 9, Suit.PAUS), card(8, 10, Suit.PAUS), card(9, 11, Suit.PAUS),
            card(10, 12, Suit.PAUS)
        )
        val state = initial.copy(players = initial.players.toMutableList().also {
            it[0] = it[0].copy(hand = winningHand, points = 5)
            it[1] = it[1].copy(points = 2)
        }, mustDiscard = true)
        val result = CachetaEngine.batWithTen(state)
        assertEquals(0, result.players[1].points)
        assertTrue(result.matchFinished)
        assertTrue(result.message.contains("PARTIDA ENCERRADA"))
    }
    @Test
    fun rejectsSetMeldsWithMoreThanFourCards() {
        val impossibleHand = listOf(
            card(1, 8, Suit.COPAS), card(2, 8, Suit.COPAS),
            card(3, 8, Suit.OUROS), card(4, 8, Suit.ESPADAS),
            card(5, 8, Suit.PAUS),
            card(6, 1, Suit.COPAS), card(7, 4, Suit.OUROS),
            card(8, 8, Suit.ESPADAS), card(9, 12, Suit.PAUS)
        )
        assertFalse(CachetaEngine.isCacheta(impossibleHand))
    }


    @Test
    fun wrongAcrossBatBurnsPlayerForThreeRounds() {
        val hand = listOf(
            card(101, 2, Suit.OUROS), card(102, 5, Suit.COPAS), card(103, 8, Suit.ESPADAS),
            card(104, 3, Suit.PAUS), card(105, 7, Suit.OUROS), card(106, 10, Suit.COPAS),
            card(107, 4, Suit.ESPADAS), card(108, 9, Suit.PAUS), card(109, 6, Suit.OUROS)
        )
        val state = GameState(
            players = listOf(Player("Você", hand), Player("Computador", emptyList(), bot = true)),
            stock = listOf(card(120, 1, Suit.OUROS)),
            discard = listOf(card(121, 13, Suit.ESPADAS)),
            mustDiscard = true
        )

        val result = CachetaEngine.tryBatAcross(state)

        assertEquals(3, result.players[0].burnedRounds)
        assertFalse(result.finished)
        assertTrue(result.message.contains("3 rodadas"))
    }

    @Test
    fun burnedPlayerCannotTakeDiscardButCanDrawStock() {
        val hand = listOf(card(201, 2, Suit.OUROS))
        val discard = card(202, 7, Suit.COPAS)
        val stock = card(203, 9, Suit.ESPADAS)
        val state = GameState(
            players = listOf(Player("Você", hand, burnedRounds = 2), Player("Computador", emptyList(), bot = true)),
            stock = listOf(stock),
            discard = listOf(discard)
        )

        val fromDiscard = CachetaEngine.drawDiscard(state)
        assertEquals(hand, fromDiscard.players[0].hand)
        assertEquals(listOf(discard), fromDiscard.discard)

        val fromStock = CachetaEngine.drawStock(state)
        assertEquals(hand + stock, fromStock.players[0].hand)
        assertTrue(fromStock.mustDiscard)
    }

}
