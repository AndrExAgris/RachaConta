package io.github.andrexagris.rachaconta

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.rachaconta.ui.App
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavegacaoTest : BaseTelas() {
    /** Girar a tela, ou responder uma mensagem e o sistema encerrar o app, não pode perder o gasto digitado. */
    @Test fun gastoDigitadoSobreviveAoAppSerEncerrado() {
        runBlocking { dao.restaurar(Exemplo.cheio) }
        val restauro = StateRestorationTester(tela)
        restauro.setContent { OpenDesignTema(OdPreferencias()) { App(OdPreferencias()) {} } }
        esperar { existe("Início") }
        tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Uber"); digitarValor("3200")
        tocar("Ana"); tocar("Bruno", indice = 1)
        restauro.emulateSavedInstanceStateRestore()
        esperar { existe("Novo gasto") }
        assertTrue(tela.onAllNodes(hasSetTextAction() and hasText("Uber")).fetchSemanticsNodes().isNotEmpty())
        tocar("Salvar"); esperar { existe("Início") }
        val c = runBlocking { val l = dao.todosLancamentos().maxBy { it.id }; Triple(l, dao.todosPagadores().filter { it.lancamentoId == l.id }, dao.todasParticipacoes().filter { it.lancamentoId == l.id }) }
        assertEquals("Uber", c.first.titulo); assertEquals(3200L, c.first.total)
        assertEquals(listOf(2L), c.second.map { it.pessoaId }); assertEquals(listOf(3L), c.third.map { it.pessoaId })
    }

    @Test fun voltarDeUmLancamentoMantemAAbaDoEvento() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); tocar("Acerto"); esperar { existe("Otimizado") }
        tocar("Editar evento"); esperar { existe("Salvar") }; tocar("Voltar")
        esperar("aba Acerto ainda aberta") { existe("Otimizado") }
    }

    @Test fun formularioFechadoNaoVoltaPreenchido() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Errado"); tocar("Voltar")
        esperar { existe("Descartar o que foi preenchido?") }; foto("descartar"); tocar("Continuar preenchendo"); esperar { contar("Errado") > 0 }
        tela.runOnUiThread { tela.activity.onBackPressedDispatcher.onBackPressed() }; tocar("Descartar"); esperar { existe("Racha Conta") }
        tocar("Novo lançamento"); tocar("Gasto"); esperar { existe("Novo gasto") }
        assertEquals(0, contar("Errado"))
    }

    @Test fun eventoNovoAbreAoSalvar() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Novo evento"); digitar("Nome do evento", "Praia"); tocar("Todos"); tocar("Salvar")
        esperar { existe("Fechar evento e levar para a conta geral") && existe("9 pessoas") }; Thread.sleep(300); tela.waitForIdle()
        assertTrue(existe("Fechar evento e levar para a conta geral"))
    }

    @Test fun apagarEventoVoltaUmaTelaSo() {
        abrir(Exemplo.cheio); tocar("Histórico"); tocar("Rolê do shopping", true); tocar("Apagar evento"); tocar("Apagar")
        esperar { existe("Dezembro de 2026") }; Thread.sleep(300); tela.waitForIdle()
        assertTrue("continua no Histórico", existe("Histórico") && !existe("Racha Conta"))
    }
}
