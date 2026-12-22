package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.PessoaBusca
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelecaoTest {
    private val EU = 1L
    private val nomes = mapOf(EU to "Eu", 2L to "Ana", 3L to "Bruno", 4L to "Caio", 5L to "Débora", 6L to "Érico", 7L to "Fábio", 8L to "Gil", 9L to "João")
    private val ordem = Ordem(nomes)
    private val pessoas = nomes.map { (id, n) -> PessoaBusca(id, n, apelido = if (id == 3L) "Bruninho" else null) } +
        PessoaBusca(10, "Zeca Arquivado", arquivada = true)

    private fun lanc(id: Long, pag: Long, vararg parts: Long) =
        Lancamento(id, Tipo.GASTO, "x", 100, 0, null, ModoDivisao.IGUAL, mapOf(pag to 100L), parts.associateWith { 1L })

    @Test fun recenciaPegaOLancamentoMaisNovoDeCadaPessoa() {
        val r = Selecao.recencia(listOf(lanc(1, 2, 3), lanc(5, 4, 2), lanc(3, 3)))
        assertEquals(mapOf(2L to 5L, 3L to 3L, 4L to 5L), r)
    }

    @Test fun faixaTemEuPrimeiroDepoisRecentesDepoisAlfabetica() {
        val todos = nomes.keys
        val r = mapOf(6L to 10L, 3L to 20L, EU to 30L)
        // Eu, Bruno (20), Érico (10), e o resto em ordem alfabética até 6: Ana, Caio, Débora.
        assertEquals(listOf(EU, 3L, 6L, 2L, 4L, 5L), Selecao.faixa(todos, emptySet(), EU, r, ordem))
    }

    @Test fun marcadosForaDaFaixaAparecemNoFimEAOrdemNaoMuda() {
        val todos = nomes.keys
        val semMarcar = Selecao.faixa(todos, emptySet(), EU, emptyMap(), ordem)
        val comMarcados = Selecao.faixa(todos, setOf(9L, 3L), EU, emptyMap(), ordem)
        assertEquals(semMarcar + 9L, comMarcados)
    }

    @Test fun faixaDoEventoSoTemParticipantes() {
        val evento = setOf(EU, 4L, 8L)
        val r = mapOf(2L to 99L, 3L to 98L) // recentes de fora do evento não entram
        assertEquals(listOf(EU, 4L, 8L), Selecao.faixa(evento, emptySet(), EU, r, ordem))
    }

    @Test fun buscaIgnoraAcentoEMaiusculas() {
        val todos = nomes.keys
        assertEquals(listOf(5L), Selecao.buscar("DEBORA", pessoas, todos, ordem).achados)
        assertEquals(listOf(9L), Selecao.buscar("joão", pessoas, todos, ordem).achados)
        assertEquals(listOf(9L), Selecao.buscar("joao", pessoas, todos, ordem).achados)
        assertEquals(listOf(6L), Selecao.buscar(" éri ", pessoas, todos, ordem).achados)
    }

    @Test fun buscaPorApelidoEInicioAntesDeMeio() {
        val todos = nomes.keys
        assertEquals(listOf(3L), Selecao.buscar("bruninho", pessoas, todos, ordem).achados)
        // "a": começa com A (Ana) antes de quem só contém (Caio, Débora, Fábio, João).
        assertEquals(listOf(2L, 4L, 5L, 7L, 9L), Selecao.buscar("a", pessoas, todos, ordem).achados)
    }

    @Test fun buscaOfereceCriarSoQuandoONomeNaoExiste() {
        val todos = nomes.keys
        val r = Selecao.buscar("  Helena   Souza ", pessoas, todos, ordem)
        assertEquals(emptyList<Long>(), r.achados)
        assertEquals("Helena Souza", r.criar)
        assertNull(Selecao.buscar("ana", pessoas, todos, ordem).criar)
        // Nome de pessoa arquivada: não cria duplicada nem oferece trazer.
        val arq = Selecao.buscar("zeca arquivado", pessoas, todos, ordem)
        assertNull(arq.criar); assertNull(arq.trazer)
    }

    @Test fun noEventoBuscaSoParticipantesEOfereceTrazerQuemEstaFora() {
        val evento = setOf(EU, 4L, 8L)
        val r = Selecao.buscar("ana", pessoas, evento, ordem)
        assertEquals(emptyList<Long>(), r.achados)
        assertNull(r.criar)
        assertEquals(2L, r.trazer)
        assertEquals(listOf(4L), Selecao.buscar("cai", pessoas, evento, ordem).achados)
    }
}
