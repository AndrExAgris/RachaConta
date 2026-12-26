package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Rodizio
import io.github.andrexagris.rachaconta.logica.Tipo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RodizioTest : BaseTelas() {
    private val ordem = Ordem(mapOf(1L to "Eu", 2L to "Ana", 3L to "Bruno", 4L to "Carla"))
    private fun novo(ls: List<Lancamento>, total: Long, entre: List<Long>, modo: ModoDivisao = ModoDivisao.IGUAL, pesos: Map<Long, Long> = entre.associateWith { 1L }) =
        Lancamento((ls.maxOfOrNull { it.id } ?: 0) + 1, Tipo.GASTO, "x", total, 0, null, modo, mapOf(1L to total), pesos, Divisao.distribuirSobra(total, modo, pesos, Rodizio.fila(ls, entre, ordem)))

    @Test fun cadaUmFicaComOCentavoUmaVez() {
        val ls = mutableListOf<Lancamento>(); repeat(6) { ls += novo(ls, 100, listOf(1, 2, 3)) }
        assertEquals(listOf(2L, 3L, 1L, 2L, 3L, 1L), ls.map { it.sobras.keys.single() }) // Ana, Bruno, Eu, e de novo
        for (l in ls) assertEquals(100L, Divisao.partes(l, ordem).values.sum())
        // Quem chega depois ainda não recebeu nenhum: é a vez dele.
        assertEquals(setOf(4L), novo(ls, 100, listOf(1, 2, 4)).sobras.keys)
    }

    @Test fun variosCentavosVaoUmParaCada() {
        val a = novo(emptyList(), 102, listOf(1, 2, 3, 4)); assertEquals(mapOf(2L to 1L, 3L to 1L), a.sobras)
        assertEquals(mapOf(4L to 1L, 1L to 1L), novo(listOf(a), 102, listOf(1, 2, 3, 4)).sobras)
        assertEquals(mapOf(1L to 25L, 2L to 26L, 3L to 26L, 4L to 25L), Divisao.partes(a, ordem))
    }

    @Test fun quemTemPesoZeroNaoRecebe() {
        val l = novo(emptyList(), 1000, listOf(1, 2, 3), ModoDivisao.PARTES, mapOf(1L to 2L, 2L to 0L, 3L to 1L))
        assertEquals(setOf(3L), l.sobras.keys); assertEquals(1000L, Divisao.partes(l, ordem).values.sum())
    }

    /** Ao longo de muitos gastos do mesmo grupo, ninguém recebe mais de um centavo além dos outros. */
    @Test fun naoAcumulaEmNinguem() {
        val r = Random(5); val ls = mutableListOf<Lancamento>()
        repeat(400) { ls += novo(ls, r.nextLong(1, 100_000), listOf(1, 2, 3, 4)) }
        val total = (1L..4L).map { p -> ls.sumOf { it.sobras[p] ?: 0L } }
        assertTrue("$total", total.max() - total.min() <= 1); assertTrue(ls.all { Divisao.partes(it, ordem).values.sum() == it.total })
    }

    @Test fun gravacaoQueNaoServeCaiNaRegraAntiga() {
        val p = mapOf(1L to 1L, 2L to 1L, 3L to 1L)
        for (ruim in listOf(emptyMap(), mapOf(1L to 2L), mapOf(9L to 1L), mapOf(1L to 2L, 3L to -1L))) assertEquals(mapOf(2L to 1L), Divisao.sobras(100, ModoDivisao.IGUAL, p, ordem, ruim))
        assertEquals(mapOf(3L to 1L), Divisao.sobras(100, ModoDivisao.IGUAL, p, ordem, mapOf(3L to 1L)))
    }

    private fun d() = runBlocking { dao.tudo().paraDados() }
    private fun lancar(titulo: String) {
        tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", titulo); digitarValor("1000"); tocar("Eu"); tocar("Eu", indice = 1); tocar("Ana", indice = 1); tocar("Bruno", indice = 1)
        esperar { existe("com o centavo que sobra") }; tocar("Salvar"); esperar(titulo) { d().lancamentos.any { it.titulo == titulo } }; esperar { existe("Racha Conta") }
    }

    /** Pela tela: a vez anda a cada gasto, e editar o título não mexe na escolha gravada. */
    @Test fun aVezAndaEEditarOTituloNaoMuda() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(3)))
        lancar("Um"); lancar("Dois"); lancar("Três")
        assertEquals(listOf(2L, 3L, 1L), d().lancamentos.sortedBy { it.id }.map { it.sobras.keys.single() })
        val antes = d().liqGeral
        tocar("Histórico"); tocar("Um"); esperar { existe("Editar gasto") }; digitar("Título", " A"); tocar("Salvar"); esperar { d().lancamentos.any { it.titulo != "Um" && it.id == 1L } }
        assertEquals(setOf(2L), d().lancamentos.first { it.id == 1L }.sobras.keys); assertEquals(antes, d().liqGeral)
    }
}
