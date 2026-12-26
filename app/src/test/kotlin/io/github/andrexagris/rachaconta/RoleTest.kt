package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Um rolê inteiro, do app vazio até cobrar, só pela interface. */
class RoleTest : BaseTelas() {
    private fun d() = runBlocking { dao.tudo().paraDados() }
    private fun id(n: String) = d().pessoas.first { it.nome == n }.id

    @Test fun doAppVazioAteCobrar() {
        abrir(); tocar("Pessoas"); tocar("Adicionar pessoa")
        for (n in listOf("Ana", "Bruno")) { digitar("Nome", n); tocar("Salvar e pôr outra"); esperar { d().pessoas.any { it.nome == n } } }
        tocar("Voltar"); tocar("Início"); esperar { existe("Racha Conta") }
        // O rolê
        tocar("Novo lançamento"); tocar("Novo evento"); digitar("Nome do evento", "Praia"); tocar("Todos"); tocar("Salvar"); esperar { existe("Fechar evento") }
        // 1. Lanche, pago por mim, de todos: R$ 100,00
        tocar("Novo lançamento no evento"); tocar("Gasto"); digitar("Título", "Lanche"); digitarValor("10000"); tocar("Eu"); tocar("Todos do evento"); tocar("Salvar"); esperar { existe("Lanche") }
        // 2. Restaurante ainda não pago; não deixa fechar; depois a Ana paga
        tocar("Novo lançamento no evento"); tocar("Gasto"); digitar("Título", "Jantar"); digitarValor("9000"); tocar("Todos do evento"); tocar("Salvar"); esperar { existe("Ainda não pago") }
        foto("role-pendente"); tocar("Fechar evento"); tocar("Ver o primeiro"); esperar { existe("Editar gasto") }; tocar("Ana"); tocar("Salvar")
        esperar("jantar pago") { d().lancamentos.none { it.pendente } }; esperar { existe("Fechar evento") && !existe("Ainda não pago") }
        // 3. Gelo lançado pelo Início, mas no rolê
        tocar("Voltar"); tocar("Novo lançamento"); tocar("Gasto"); digitar("Título", "Gelo"); digitarValor("1000"); esperar { existe("Onde lançar?") }; tocar("Praia"); foto("role-onde")
        tocar("Bruno"); tocar("Todos do evento"); tocar("Salvar"); esperar("gelo no evento") { d().lancamentos.any { it.titulo == "Gelo" && it.eventoId != null } }
        // Nada na conta geral enquanto o evento está aberto.
        assertEquals(emptyMap<Long, Long>(), d().liqGeral)
        tocar("Praia", true); esperar { existe("Fechar evento") }; tocar("Fechar evento"); foto("role-fechar"); tocar("Fechar evento", indice = 1); esperar("fechado") { d().eventos.all { it.fechado } }
        // 200,00 em três partes: 66,68 / 66,66 / 66,66 no total, sem perder centavo; Bruno pagou 10,00.
        val liq = d().liqGeral; assertEquals(0L, liq.values.sum())
        assertEquals(20000L, d().lancamentos.sumOf { it.total }); assertEquals(liq.getValue(id("Bruno")), 1000L - d().lancamentos.sumOf { l -> io.github.andrexagris.rachaconta.logica.Divisao.partes(l, d().ordem)[id("Bruno")]!! })
        tocar("Voltar"); esperar { existe("Bruno") && existe("Praia", true) }; foto("role-inicio")
        tocar("Bruno", true); tocar("Cobrar", true); esperar { existe("Oi, Bruno! Ficou", true) }; foto("role-cobrar")
    }

    /** Um celular manda o rolê; no outro, vazio, ele é importado. O saldo de cada pessoa é o mesmo nos dois. */
    @Test fun doMeuCelularParaODaAna() {
        abrir(); tocar("Pessoas"); tocar("Adicionar pessoa")
        for (n in listOf("Ana", "Bruno")) { digitar("Nome", n); tocar("Salvar e pôr outra"); esperar { d().pessoas.any { it.nome == n } } }
        tocar("Voltar"); tocar("Início"); tocar("Novo lançamento"); tocar("Novo evento"); digitar("Nome do evento", "Praia"); tocar("Todos"); tocar("Salvar"); esperar { existe("Fechar evento") }
        tocar("Novo lançamento no evento"); tocar("Gasto"); digitar("Título", "Lanche"); digitarValor("10000"); tocar("Eu"); tocar("Todos do evento"); tocar("Observação"); digitar("Observação", "sem a gorjeta"); tocar("Salvar"); esperar { existe("Lanche") }
        tocar("Exportar ou mandar o rolê"); tocar("Arquivo"); digitar("Seu nome no arquivo", "André"); tocar("Compartilhar")
        val pasta = java.io.File(org.robolectric.RuntimeEnvironment.getApplication().cacheDir, "compartilhar")
        esperar("arquivo") { pasta.walk().any { it.name == "praia.rachaconta" && it.length() > 0 } && !existe("Compartilhar") }
        val aqui = d().let { x -> x.liqEvento(x.eventos.single().id).mapKeys { if (it.key == x.euId) "André" else x.nome(it.key) } }
        // O celular da Ana, sem nada.
        runBlocking { dao.trocarTudo(Exemplo.backup(listOf(io.github.andrexagris.rachaconta.dados.PessoaEnt(1, "Eu", eu = true)))) }; esperar { existe("Racha Conta") }
        val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[io.github.andrexagris.rachaconta.dados.EstadoApp::class.java]
        tela.runOnUiThread { vm.abrirArquivo(android.net.Uri.fromFile(pasta.walk().first { it.name == "praia.rachaconta" })) }
        esperar { existe("Falta dizer qual das pessoas é você.") }; tocar("Ana"); tocar("Importar"); esperar { existe("Fechar evento") }
        assertEquals(aqui, d().let { x -> x.liqEvento(x.eventos.single().id).mapKeys { if (it.key == x.euId) "Ana" else x.nome(it.key) } })
        assertEquals("sem a gorjeta", d().completos.values.single().l.observacao); assertEquals(setOf("Eu", "André", "Bruno"), d().pessoas.map { it.nome }.toSet())
    }
}
