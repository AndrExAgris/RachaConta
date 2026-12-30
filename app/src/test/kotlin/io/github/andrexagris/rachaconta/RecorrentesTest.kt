package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.RecorrenciaCompleta
import io.github.andrexagris.rachaconta.dados.RecorrenciaEnt
import io.github.andrexagris.rachaconta.dados.RecorrenciaPessoaEnt
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.hoje
import io.github.andrexagris.rachaconta.dados.lerBackup
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.dados.repeticao
import io.github.andrexagris.rachaconta.dados.Backup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecorrentesTest : BaseTelas() {
    private fun dia(t: String) = LocalDate.parse(t).toEpochDay()
    private fun d() = runBlocking { dao.tudo().paraDados() }
    private fun aluguel(inicio: String, fim: String? = null) = RecorrenciaCompleta(
        RecorrenciaEnt(titulo = "Aluguel", total = 100_000, intervalo = "MES", inicio = dia(inicio), fim = fim?.let(::dia)),
        listOf(RecorrenciaPessoaEnt(0, 1, pago = 100_000, valor = 1), RecorrenciaPessoaEnt(0, 2, valor = 1), RecorrenciaPessoaEnt(0, 3, valor = 1)),
    )
    private fun periodos() = d().completos.values.mapNotNull { it.l.periodo }.sorted().map { LocalDate.ofEpochDay(it).toString() }

    @Test fun nuncaLancaOMesmoPeriodoDuasVezes() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas.take(3))); val id = dao.salvarRecorrencia(aluguel("2026-10-31"))
        assertEquals(2, dao.lancarRecorrentes(dia("2026-12-15"))); assertEquals(0, dao.lancarRecorrentes(dia("2026-12-15")))
        assertEquals(listOf("2026-10-31", "2026-11-30"), periodos())
        // Aberto em dois lugares ao mesmo tempo.
        val juntos = List(4) { async(kotlinx.coroutines.Dispatchers.IO) { dao.lancarRecorrentes(dia("2027-01-31")) } }.awaitAll()
        assertEquals(2, juntos.sum()); assertEquals(listOf("2026-10-31", "2026-11-30", "2026-12-31", "2027-01-31"), periodos())
        // O centavo faz rodízio entre os lançamentos.
        assertEquals(listOf(setOf(2L), setOf(3L), setOf(1L), setOf(2L)), d().lancamentos.sortedBy { it.id }.map { it.sobras.keys })
        // Apagar um lançado não faz ele voltar, nem com a data de início mexida para trás.
        dao.apagarLancamento(d().completos.values.first { it.l.periodo == dia("2027-01-31") }.l.id); assertEquals(0, dao.lancarRecorrentes(dia("2027-02-01")))
        val c = d().recorrencias.getValue(id); dao.salvarRecorrencia(c.copy(r = c.r.copy(inicio = dia("2026-10-31"), feitas = 0)))
        assertEquals(1, dao.lancarRecorrentes(dia("2027-02-28"))); assertEquals("2027-02-28", periodos().last()); assertEquals(4, periodos().size)
    }

    @Test fun fimEPausa() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas.take(3))); dao.salvarRecorrencia(aluguel("2026-10-10", fim = "2026-12-10"))
        assertEquals(3, dao.lancarRecorrentes(dia("2028-01-01"))); assertEquals(0, dao.lancarRecorrentes(dia("2029-01-01")))
        dao.salvarRecorrencia(aluguel("2026-10-10").let { it.copy(r = it.r.copy(pausada = true)) }); assertEquals(0, dao.lancarRecorrentes(dia("2028-01-01")))
    }

    @Test fun vaiEVoltaNoBackup() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas.take(3))); dao.salvarRecorrencia(aluguel("2026-10-10")); dao.lancarRecorrentes(dia("2026-12-15"))
        val b = dao.tudo(); val texto = Json { encodeDefaults = true }.encodeToString(Backup.serializer(), b)
        dao.lancarRecorrentes(dia("2027-01-15")); dao.trocarTudo(lerBackup(texto))
        assertEquals(b, dao.tudo()); assertEquals(1, dao.lancarRecorrentes(dia("2027-01-15"))); assertEquals(4, periodos().size)
        // Um lançamento que aponta para uma recorrência que não está no arquivo vira um gasto comum.
        val solto = lerBackup(Json { encodeDefaults = true }.encodeToString(Backup.serializer(), b.copy(recorrencias = emptyList())))
        assertTrue(solto.lancamentos.all { it.recorrenciaId == null && it.periodo == null } && solto.recorrenciaPessoas.isEmpty())
        assertEquals(b.paraDados().liqGeral, solto.paraDados().liqGeral)
    }

    /** Um modelo impossível, vindo de um backup mexido à mão, não derruba o app. */
    @Test fun modeloSemDivisaoNaoTrava() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas.take(3)))
        for (m in listOf("IGUAL", "PARTES", "VALORES")) dao.salvarRecorrencia(RecorrenciaCompleta(RecorrenciaEnt(titulo = m, total = 100, modo = m, intervalo = "DIA", inicio = dia("2026-12-01")), if (m == "PARTES") listOf(RecorrenciaPessoaEnt(0, 2, valor = 0)) else emptyList()))
        assertEquals(6, dao.lancarRecorrentes(dia("2026-12-02"))); assertTrue(d().liqGeral.values.all { it == 0L })
    }

    @Test fun pessoaDeRecorrenciaNaoPodeSerApagada() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas.take(4)).comSobrasGravadas()); dao.salvarRecorrencia(aluguel("2030-01-01"))
        assertTrue(d().temHistorico(3)); assertTrue(!d().temHistorico(4))
    }

    /** Pela tela: criar com Repetir lança o primeiro na hora; pausar, editar e apagar. */
    @Test fun criarPausarEApagarPelaTela() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(3)))
        tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Internet"); digitarValor("9000"); tocar("Eu"); tocar("Todos"); tocar("Repetir"); foto("gasto-repetir")
        esperar { existe("Todo mês. Lança 1 gasto agora.", true) }; tocar("Outro"); foto("gasto-repetir-outro"); tocar("Todo mês"); tocar("Salvar")
        esperar("lançado") { d().lancamentos.size == 1 }; val r = d().recorrencias.values.single()
        assertEquals(hoje(), r.r.ultimo); assertEquals(1, r.r.feitas); assertEquals(hoje(), d().completos.values.single().l.periodo)
        // O gasto lançado leva à recorrência.
        tocar("Histórico"); tocar("Internet"); esperar { existe("Gasto recorrente") }; foto("gasto-lancado"); tocar("Voltar"); tocar("Voltar")
        tocar("Mais"); tocar("Gastos recorrentes"); esperar { existe("Internet") }; foto("recorrentes")
        // Espera a tela, e não só o banco: com ela ainda antiga, o segundo toque pausaria de novo.
        fun ligado() = tela.onAllNodes(androidx.compose.ui.test.isToggleable() and androidx.compose.ui.test.isOn()).fetchSemanticsNodes(false).size
        val antes = ligado(); tocar("Em pausa"); esperar { d().recorrencias.values.single().r.pausada && ligado() != antes }
        tocar("Em pausa"); esperar { !d().recorrencias.values.single().r.pausada && ligado() == antes }
        assertEquals(1, d().lancamentos.size)
        tocar("Internet"); esperar { existe("Próximo lançamento") }; foto("recorrente-editar"); trocarValor("12000"); tocar("Salvar"); esperar { d().recorrencias.values.single().r.total == 12000L }
        assertEquals(9000L, d().lancamentos.single().total); assertEquals(r.r.repeticao().data(1), d().recorrencias.values.single().r.let { it.repeticao().proxima(it.feitas) })
        tocar("Internet"); tocar("Apagar gasto recorrente"); tocar("Apagar"); esperar { d().recorrencias.isEmpty() }; assertEquals(1, d().lancamentos.size)
        tocar("Desfazer"); esperar { d().recorrencias.size == 1 }
    }

    /** Um gasto que já existe vira recorrente sem ser lançado de novo. */
    @Test fun tornarRecorrenteUmGastoQueExiste() {
        val agora = System.currentTimeMillis(); val b = Exemplo.backup(Exemplo.pessoas.take(3), ls = listOf(Exemplo.gasto(1, "Internet", 9000, 1, listOf(1, 2, 3))))
        abrir(b.copy(lancamentos = b.lancamentos.map { it.copy(dataHora = agora - 40 * Exemplo.DIA) }))
        tocar("Histórico"); tocar("Internet"); tocar("Repetir"); esperar { existe("Lança", true) }; tocar("Salvar")
        esperar { d().lancamentos.size == 2 }; assertEquals(1L, d().completos.values.minBy { it.l.dataHora }.l.id); assertEquals(1, d().recorrencias.size)
    }
}
