package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.BuscaHistorico
import io.github.andrexagris.rachaconta.ui.inicioDoPeriodo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HistoricoTest : BaseTelas() {
    @Test fun buscaPorTituloOuPessoa() {
        val d = Exemplo.cheio.paraDados()
        fun achados(t: String) = BuscaHistorico(t, d.paraBusca).let { b -> d.lancamentos.filter { it.eventoId == null && b.combina(it.titulo, it.pagadores.keys + it.participantes.keys) }.map { it.id } }
        assertEquals(listOf(1L, 4L), achados("uber")); assertEquals(listOf(2L), achados("ACAI")); assertEquals(listOf(2L, 3L), achados("elisa"))
        assertEquals(5, achados(" ").size); assertEquals(emptyList<Long>(), achados("xyz"))
    }

    @Test fun periodos() {
        val z = ZoneId.of("America/Sao_Paulo"); val hoje = LocalDate.of(2026, 12, 25)
        fun dia(p: String) = java.time.Instant.ofEpochMilli(inicioDoPeriodo(p, hoje, z)).atZone(z).toLocalDateTime()
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay(), dia("mes")); assertEquals(LocalDate.of(2026, 9, 25).atStartOfDay(), dia("3meses"))
        assertEquals(Long.MIN_VALUE, inicioDoPeriodo("tudo", hoje, z))
    }

    @Test fun buscarEVoltarMantemABusca() {
        abrir(Exemplo.cheio); tocar("Histórico"); digitar("Buscar", "uber"); esperar { existe("2 lançamentos · R$ 59,00 em gastos · sua parte: R$ 23,66") }; foto("historico-busca")
        tocar("Uber da UDESC", true); esperar { existe("Editar gasto") }; tocar("Voltar"); esperar { existe("2 lançamentos · R$ 59,00 em gastos · sua parte: R$ 23,66") }
        digitar("uber", "zzz"); esperar { existe("Nada encontrado") }; tocar("Limpar filtros"); esperar { existe("5 lançamentos", true) }
    }

    @Test fun abreComMilharesDeLancamentos() {
        abrir(Exemplo.backup(Exemplo.pessoas, ls = (1L..2000L).map { Exemplo.gasto(it, "Gasto $it", 100, 1, listOf(1, 2), dias = it / 3) }))
        val t = System.nanoTime(); tocar("Histórico"); esperar { existe("2000 lançamentos", true) }; val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("levou $ms ms", ms < 5000); assertTrue("desenhou a lista inteira", contar("Gasto ", true) < 200)
    }
}
