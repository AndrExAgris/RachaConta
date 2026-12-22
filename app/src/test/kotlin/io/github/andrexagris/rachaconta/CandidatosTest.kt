package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.Candidatos
import io.github.andrexagris.rachaconta.logica.Ordem
import org.junit.Assert.assertEquals
import org.junit.Test

class CandidatosTest {
    private val eu = 1L
    private val nomes = mapOf(1L to "Eu", 2L to "Ana", 3L to "Bruno", 4L to "Caio", 5L to "Duda")
    private val ordem = Ordem(nomes)
    private val ativas = listOf(1L, 2L, 3L, 4L, 5L)

    @Test fun foraDeEventoMostraTodasAsAtivas() {
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), Candidatos.paraLancamento(ativas, null, emptySet(), eu, ordem))
    }

    @Test fun dentroDoEventoSoOsParticipantes() {
        // Evento com Eu, Bruno e Duda: Ana e Caio não aparecem.
        assertEquals(listOf(1L, 3L, 5L), Candidatos.paraLancamento(ativas, setOf(5L, 3L, 1L), emptySet(), eu, ordem))
    }

    @Test fun eventoSemParticipantesNaoMostraNinguem() {
        assertEquals(emptyList<Long>(), Candidatos.paraLancamento(ativas, emptySet(), emptySet(), eu, ordem))
    }

    @Test fun quemJaEstaMarcadoContinuaAparecendo() {
        // Editando um lançamento antigo em que Caio estava marcado.
        assertEquals(listOf(1L, 3L, 4L), Candidatos.paraLancamento(ativas, setOf(1L, 3L), setOf(4L), eu, ordem))
    }

    @Test fun participanteArquivadoContinuaNoEvento() {
        // Bruno (3) foi arquivado, mas segue participante do evento.
        assertEquals(listOf(1L, 3L), Candidatos.paraLancamento(listOf(1L, 2L), setOf(1L, 3L), emptySet(), eu, ordem))
    }
}
