package io.github.andrexagris.rachaconta

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import io.github.andrexagris.rachaconta.dados.Banco
import io.github.andrexagris.rachaconta.dados.LancamentoCompleto
import io.github.andrexagris.rachaconta.dados.paraDados
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.CopyOnWriteArrayList

class DadosTest : BaseTelas() {
    /** Cada fotografia dos dados é inteira: um gasto pago nunca aparece, nem por um instante, como "ainda não pago". */
    @Test fun nuncaMostraLancamentoPelaMetade() = runBlocking {
        dao.restaurar(Exemplo.backup(Exemplo.pessoas))
        val vistos = CopyOnWriteArrayList<Int>()
        val ruins = CopyOnWriteArrayList<String>()
        val olheiro = launch(Dispatchers.IO) {
            Banco.de(RuntimeEnvironment.getApplication()).mudancas().collect { b ->
                val d = b.paraDados(); vistos += d.lancamentos.size
                d.lancamentos.filter { it.pendente }.forEach { ruins += it.titulo }
                if (d.liqGeral.values.sum() != 0L) ruins += "soma"
            }
        }
        for (i in 1L..40L) Exemplo.gasto(0, "Gasto $i", 1000 + i, 1 + i % 5, listOf(1, 2, 3)).let { (l, p, q) -> dao.salvarLancamento(LancamentoCompleto(l, p, q)) }
        val fim = System.currentTimeMillis() + 8000
        while (vistos.lastOrNull() != 40 && System.currentTimeMillis() < fim) Thread.sleep(20)
        olheiro.cancel()
        assertEquals(40, vistos.last()); assertEquals(emptyList<String>(), ruins.toList())
    }

    @Test fun doisToquesEmSalvarGravamUmGastoSo() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Uber"); digitarValor("3200")
        val acao = tela.onNode(hasText("Salvar") and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        tela.runOnUiThread { acao(); acao() }
        esperar { existe("Início") }; Thread.sleep(200)
        assertEquals(1, runBlocking { dao.todosLancamentos() }.count { it.titulo == "Uber" })
    }

    /** Três anos de uso intenso: montar tudo (com os saldos) precisa ser imperceptível. */
    @Test fun muitosLancamentosContinuamRapidos() {
        val b = Exemplo.backup(Exemplo.pessoas, ls = (1L..3000L).map { Exemplo.gasto(it, "Gasto $it", 100 + it, 1 + it % 9, (1L..9L).toList(), dias = it % 1000) })
        repeat(2) { b.paraDados().preparar() }
        val t = System.nanoTime(); b.paraDados().preparar(); val ms = (System.nanoTime() - t) / 1_000_000
        println("3000 lançamentos: $ms ms"); assertTrue("levou $ms ms", ms < 1500)
    }
}
