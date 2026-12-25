package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Selecao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class GastoRapidoTest : BaseTelas() {
    private val ordem = Ordem(mapOf(1L to "Eu", 2L to "Ana", 3L to "Bruno"))
    private fun ls(vararg t: String) = Exemplo.backup(Exemplo.pessoas, ls = t.mapIndexed { i, s -> Exemplo.gasto(i + 1L, s, 100, 1, listOf(1, 2)) }).paraDados().lancamentos

    @Test fun titulosMaisUsadosPrimeiro() {
        val l = ls("Uber", "Pizza", "uber", "Açaí", "Uber de volta")
        assertEquals(listOf("uber", "Uber de volta", "Açaí", "Pizza"), Selecao.titulos(l, ""))
        assertEquals(listOf("Açaí"), Selecao.titulos(l, "aca"))
        assertEquals(listOf("Uber de volta"), Selecao.titulos(l, "Uber")) // o já digitado não se repete
    }

    @Test fun completarDivideOQueFaltaSemPerderCentavo() {
        assertEquals(mapOf(1L to 1000L, 2L to 3500L, 3L to 3500L), Divisao.completar(8000, mapOf(1L to 1000L, 2L to 0L, 3L to 0L), ordem))
        val c = Divisao.completar(1000, mapOf(1L to 0L, 2L to 0L, 3L to 1L), ordem)
        assertEquals(1000L, c.values.sum()); assertEquals(500L, c[2L]); assertEquals(1L, c[3L])
        assertEquals(mapOf(1L to 900L, 2L to 0L), Divisao.completar(800, mapOf(1L to 900L, 2L to 0L), ordem))
    }

    @Test fun ultimoGrupoSoDoMesmoContexto() {
        val d = Exemplo.cheio.paraDados()
        assertEquals("Presente da Helena", Selecao.ultimoGrupo(d.lancamentos, null, d.pessoas.map { it.id })?.titulo)
        assertEquals("Restaurante", Selecao.ultimoGrupo(d.lancamentos, 2, (1L..6L).toList())?.titulo)
        assertEquals(null, Selecao.ultimoGrupo(d.lancamentos, null, listOf(1L, 9L)))
    }

    /** O gasto do meio do rolê, só com toques e o valor: título sugerido, quem pagou, mesmo grupo e Salvar. */
    @Test fun gastoRepetidoSemDigitarTexto() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); tocar("Pizza"); digitarValor("3000")
        tocar("Eu"); tocar("Mesmos de", true); foto("gasto-rapido"); tocar("Salvar"); esperar { existe("Racha Conta") }
        val b = runBlocking { dao.tudo() }; val l = b.lancamentos.maxBy { it.id }
        assertEquals("Pizza", l.titulo); assertEquals(3000L, l.total)
        assertEquals(setOf(1L, 2L, 3L, 4L), b.participacoes.filter { it.lancamentoId == l.id }.map { it.pessoaId }.toSet())
    }

    @Test fun criarPessoaPelaBuscaJaMarca() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Uber"); digitarValor("3000")
        tocar("Buscar (+3)"); digitar("Buscar pessoa", "Igor"); tocar("Criar pessoa \"Igor\"")
        esperar("Igor marcado como pagador") { existe("Igor pagou, sem divisão", true) }
    }

    @Test fun valoresCompletadosFechamOTotal() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Bar"); digitarValor("10000")
        tocar("Eu"); tocar("Mesmos de", true); tocar("Valores"); digitarValor("4000", 1); foto("gasto-completar")
        tocar("Dividir os", true); esperar { existe("Fecha com o total.") }
    }
}
