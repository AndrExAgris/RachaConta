package io.github.andrexagris.rachaconta

import android.content.Context
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Contas
import io.github.andrexagris.rachaconta.ui.Tela
import io.github.andrexagris.rachaconta.ui.esquecerCobrancas
import io.github.andrexagris.rachaconta.ui.novosDesde
import io.github.andrexagris.rachaconta.ui.ultimaCobranca
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** Entender de onde vem cada saldo e lançar com menos toques. */
class RoleMelhorTest : BaseTelas() {
    private val pagamentoNoRole = Triple(LancamentoEnt(10, "PAGAMENTO", "Pagamento", 1000, Exemplo.base, 2), listOf(PagadorEnt(10, 3, 1000)), listOf(ParticipacaoEnt(10, 1, 1000)))

    /** A conta de cada um fecha: saldo = pagou − parte + acertou, a soma dos saldos é zero e as partes somam os gastos divididos. */
    @Test fun contaDeCadaUmFecha() {
        val b = Exemplo.cheio
        val d = b.copy(lancamentos = b.lancamentos + pagamentoNoRole.first, pagadores = b.pagadores + pagamentoNoRole.second, participacoes = b.participacoes + pagamentoNoRole.third).paraDados()
        val c = Contas.porPessoa(d.lancamentos, 2, d.ordem)
        assertEquals(0L, c.values.sumOf { it.saldo })
        assertEquals(27500L, c.values.sumOf { it.parte }) // o Restaurante, em aberto, não entra
        assertEquals(27500L, c.values.sumOf { it.pagou })
        assertEquals(1000L, c.getValue(3).acertou); assertEquals(-1000L, c.getValue(1).acertou); assertEquals(0L, c.getValue(4).acertou)
        assertEquals(d.liqEvento(2).filterValues { it != 0L }, c.mapValues { it.value.saldo }.filterValues { it != 0L })
    }

    @Test fun quemPagaAProxima() {
        val d = Exemplo.cheio.paraDados(); val c = Contas.porPessoa(d.lancamentos, 2, d.ordem)
        assertEquals(c.values.minOf { it.saldo }, c.getValue(Contas.proximoAPagar(c, d.ordem)!!).saldo)
        assertEquals(3L, Contas.proximoAPagar(c, d.ordem)) // Bruno: empata com outros e vem antes no alfabeto
        assertEquals(null, Contas.proximoAPagar(emptyMap(), d.ordem))
    }

    @Test fun acertoMostraAContaDeCadaUm() {
        abrir(Exemplo.cheio); tocar("Churrasco na praia", true); tocar("Acerto"); esperar { existe("Conta de cada um") }
        foto("evento-por-pessoa"); assertEquals(emptyList<String>(), problemasDeLayout())
    }

    @Test fun euPagueiParaTodosNoRole() {
        abrir(Exemplo.cheio); tocar("Churrasco na praia", true); tocar("Novo lançamento no evento"); tocar("Gasto"); digitar("Título", "Gelo"); digitarValor("1200")
        foto("gasto-eu-paguei"); tocar("Eu paguei, para todos"); tocar("Salvar"); esperar { runBlocking { dao.tudo() }.lancamentos.any { it.titulo == "Gelo" } }
        val b = runBlocking { dao.tudo() }; val l = b.lancamentos.first { it.titulo == "Gelo" }
        assertEquals(listOf(1L to 1200L), b.pagadores.filter { it.lancamentoId == l.id }.map { it.pessoaId to it.centavos })
        assertEquals((1L..6L).toSet(), b.participacoes.filter { it.lancamentoId == l.id }.map { it.pessoaId }.toSet())
    }

    @Test fun pagamentoComObservacao() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Pagamento"); tocar("Você deve a", true); tocar("Observação"); digitar("Observação", "em dinheiro"); tocar("Salvar")
        esperar { runBlocking { dao.tudo() }.lancamentos.any { it.tipo == "PAGAMENTO" && it.observacao == "em dinheiro" } }
    }

    @Test fun historicoDeUmaPessoa() {
        abrir(Exemplo.cheio); foto("inicio-ordem"); tocar("Ana"); foto("pessoa"); tocar("Histórico com Ana"); esperar { existe("parte de Ana", true) }; foto("historico-ana")
        assertTrue(!existe("Cinema"))
    }

    @Test fun cobrarAnotaQuando() {
        val c = RuntimeEnvironment.getApplication()
        abrir(Exemplo.cheio); tocar("Ana"); tocar("Cobrar", true); tocar("Copiar"); esperar { existe("Última cobrança", true) }
        assertTrue(ultimaCobranca(c, 2) > 0)
        c.getSharedPreferences("cobranca", Context.MODE_PRIVATE).edit().putString("formato", "CURTA").commit()
        esquecerCobrancas(c)
        assertEquals(0L, ultimaCobranca(c, 2)); assertEquals("CURTA", c.getSharedPreferences("cobranca", Context.MODE_PRIVATE).getString("formato", null))
    }

    @Test fun backupDizOQueFicouDeFora() {
        val d = Exemplo.cheio.paraDados()
        assertEquals("", novosDesde(d, Exemplo.base)); assertEquals(" Depois dele, 1 lançamento novo.", novosDesde(d, Exemplo.base - 2 * Exemplo.DIA))
    }

    /** A pilha salva pela versão anterior, em que o Histórico não tinha pessoa, continua abrindo. */
    @Test fun historicoDaPilhaAntigaAbre() {
        assertEquals(Tela.Historico(null), Json.decodeFromString(Tela.serializer(), """{"type":"io.github.andrexagris.rachaconta.ui.Tela.Historico"}"""))
    }

    @Test fun saldosPorNome() {
        val b = Exemplo.backup(Exemplo.pessoas, ls = (2L..8L).map { Exemplo.gasto(it, "Lanche $it", 1000 * it, 1, listOf(1, it)) })
        abrir(b); esperar { existe("Maior valor") }
        fun topo(nome: String) = tela.onNode(androidx.compose.ui.test.hasText(nome) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().positionInRoot.y
        assertTrue(topo("Gustavo") < topo("Ana")); tocar("Nome"); assertTrue(topo("Ana") < topo("Gustavo")); foto("inicio-por-nome")
    }
}
