package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class EventoTest : BaseTelas() {
    private fun tudo() = runBlocking { dao.tudo() }
    private fun iguais(a: io.github.andrexagris.rachaconta.dados.Backup, b: io.github.andrexagris.rachaconta.dados.Backup) =
        a.lancamentos.toSet() == b.lancamentos.toSet() && a.pagadores.toSet() == b.pagadores.toSet() && a.participacoes.toSet() == b.participacoes.toSet() &&
            a.eventos.toSet() == b.eventos.toSet() && a.participantesEvento.toSet() == b.participantesEvento.toSet() && a.linhasEvento.toSet() == b.linhasEvento.toSet()

    @Test fun apagarEventoFechadoEDesfazerDevolveTudo() {
        abrir(Exemplo.cheio); val antes = tudo()
        tocar("Histórico"); tocar("Rolê do shopping", true); tocar("Apagar evento"); tocar("Apagar")
        esperar("apagado") { tudo().eventos.size == 1 && tudo().linhasEvento.isEmpty() && tudo().lancamentos.size == 8 }
        tocar("Desfazer"); esperar("tudo de volta") { iguais(antes, tudo()) }
        assertEquals(antes.paraDados().liqGeral, tudo().paraDados().liqGeral)
    }

    @Test fun adicionarVariosSemReabrirOMenu() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); tocar("Participantes")
        tocar("Gustavo"); tocar("Helena"); digitar("Buscar ou criar", "Igor"); foto("evento-criar"); tocar("Criar \"Igor\" e adicionar")
        esperar { existe("Participantes (9)") }; tocar("Pronto"); esperar { existe("9 pessoas") }
    }

    @Test fun minhaParteESaldoNoEvento() {
        val d = Exemplo.cheio.paraDados()
        // Carne 180/6 = 30; bebidas 95/6 = 15,83; restaurante 240/3 = 80.
        assertEquals(3000L + 1583L + 8000L, d.minhaParteEvento(2))
        assertEquals(18000L - 3000L - 1583L, d.meuSaldoEvento(2)) // o restaurante ainda não foi pago: não gera dívida
        // As partes de todos somam o total gasto.
        assertEquals(d.totalGastoEvento(2), (1L..6L).sumOf { io.github.andrexagris.rachaconta.logica.Contas.parteDe(d.lancamentosDoEvento(2), it, d.ordem) })
    }

    @Test fun fecharEDesfazer() {
        val b = Exemplo.cheio.let { x -> x.copy(lancamentos = x.lancamentos.filter { it.id != 9L }, participacoes = x.participacoes.filter { it.lancamentoId != 9L }) }
        abrir(b); val antes = tudo(); tocar("Churrasco", true); tocar("Fechar evento e levar", true); foto("evento-fechar"); tocar("Fechar evento")
        esperar("fechado") { tudo().eventos.all { it.fechado } }
        assertEquals(0L, tudo().paraDados().liqGeral.values.sum())
        esperar { existe("Desfazer") }; tocar("Desfazer"); esperar("reaberto") { iguais(antes, tudo()) }
    }
}
