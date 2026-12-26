package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Arquivos
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Fotos
import io.github.andrexagris.rachaconta.dados.RecorrenciaCompleta
import io.github.andrexagris.rachaconta.dados.RecorrenciaEnt
import io.github.andrexagris.rachaconta.dados.RecorrenciaPessoaEnt
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.fotosUsadas
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Rodizio
import io.github.andrexagris.rachaconta.ui.DesenhoRole
import io.github.andrexagris.rachaconta.ui.relatorio
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlin.system.measureTimeMillis

/**
 * Muitos dados: 5.000 gastos e 200 fotos. Os limites são folgados (a máquina varia); servem para pegar algo que ficou
 * muitas vezes mais lento. Os tempos medidos saem no relatório do teste.
 */
class DesempenhoTest : BaseTelas() {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun medir(nome: String, limite: Long, bloco: () -> Unit) { val ms = measureTimeMillis(bloco); println("TEMPO $nome: $ms ms"); assertTrue("$nome: $ms ms", ms < limite) }
    private fun muitos(evento: Long? = null): Backup {
        val gente = Exemplo.cheio.pessoas.map { it.id }
        val ls = (1..5000L).map { i -> Exemplo.gasto(i, "Gasto $i", 1000 + i * 7, gente[(i % 6).toInt()], gente.take(3 + (i % 4).toInt()), evento, dias = i / 10) }
        return Exemplo.cheio.copy(lancamentos = ls.map { it.first }, pagadores = ls.flatMap { it.second }, participacoes = ls.flatMap { it.third }).comSobrasGravadas()
    }

    @Test fun contasEBanco() = runBlocking {
        val b = muitos(); val d = b.paraDados(); medir("saldos de 5.000 gastos", 5_000) { d.preparar() }
        medir("fila do rodízio", 1_000) { Rodizio.fila(d.lancamentos, d.pessoas.map { it.id }, d.ordem) }
        medir("gravar 5.000 gastos", 20_000) { runBlocking { dao.restaurar(b) } }
        dao.salvarRecorrencia(RecorrenciaCompleta(RecorrenciaEnt(titulo = "Pão", total = 1000, intervalo = "DIA", inicio = LocalDate.parse("2025-12-26").toEpochDay()), listOf(1L, 2L, 3L).map { RecorrenciaPessoaEnt(0, it, if (it == 1L) 1000 else null, 1) }))
        medir("lançar 366 recorrentes atrasados", 30_000) { assertEquals(366, runBlocking { dao.lancarRecorrentes(LocalDate.parse("2026-12-26").toEpochDay()) }) }
        medir("nada a lançar", 1_000) { assertEquals(0, runBlocking { dao.lancarRecorrentes(LocalDate.parse("2026-12-26").toEpochDay()) }) }
    }

    @Test fun pdfDeRoleEnorme() {
        val d = muitos(2).paraDados()
        medir("folhas de 5.000 gastos", 30_000) { assertTrue(DesenhoRole(d.relatorio(d.eventoPorId.getValue(2), "André")).folhas().size > 200) }
    }

    @Test fun backupComDuzentasFotos() {
        val nomes = List(200) { Fotos.gravar(app, ByteArray(400_000) { i -> (i * 31 + it).toByte() }) }
        val b = muitos().let { x -> x.copy(lancamentos = x.lancamentos.mapIndexed { i, l -> if (i < 200) l.copy(foto = nomes[i]) else l }) }
        val f = File.createTempFile("grande", ".zip"); medir("salvar backup com 200 fotos", 60_000) { f.outputStream().use { Arquivos.escreverBackup(app, b, it) } }
        medir("abrir o backup", 30_000) { Arquivos.ler(f) }; assertEquals(200, b.fotosUsadas().size); f.delete()
    }

    @Test fun fotoDeCamera() { val png = imagemDeTeste(4000, 3000); medir("comprimir foto de 12 MP", 30_000) { assertTrue(Fotos.comprimir { png.inputStream() }!!.size <= Fotos.ALVO) } }

    @Test fun imagemComprida() {
        val d = muitos(2).let { it.copy(lancamentos = it.lancamentos.take(110)) }.let { b -> b.copy(pagadores = b.pagadores.filter { it.lancamentoId <= 110 }, participacoes = b.participacoes.filter { it.lancamentoId <= 110 }) }.paraDados()
        medir("imagem de 110 gastos", 30_000) { DesenhoRole(d.relatorio(d.eventoPorId.getValue(2), "André"), DesenhoRole.LARGURA_IMAGEM, 24f).imagem(ByteArrayOutputStream()) }
    }
}
