package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Saldos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PagamentoTest : BaseTelas() {
    private fun devo(a: Long, b: Long) = runBlocking { Saldos.entre(dao.tudo().paraDados().movGeral, a, b) }

    @Test fun saldoEntreDoisTemSentido() {
        val m = Exemplo.cheio.paraDados().movGeral
        assertEquals(2368L, Saldos.entre(m, 2, 1)); assertEquals(-2368L, Saldos.entre(m, 1, 2)); assertEquals(0L, Saldos.entre(m, 7, 1))
        for (p in Exemplo.cheio.paraDados().paresGeral) assertEquals(p.centavos, Saldos.entre(m, p.devedor, p.credor))
    }

    @Test fun acertarUmSaldoPelaSugestao() {
        abrir(Exemplo.cheio); tocar("Novo lançamento"); tocar("Pagamento"); esperar { existe("Acertar um saldo") }
        tocar("Ana deve a você"); esperar { existe("Fica tudo acertado", true) }; foto("pagamento-sugerido"); tocar("Salvar")
        esperar("quitado") { devo(2, 1) == 0L }
    }

    @Test fun pagamentoParcialPelaTelaDaPessoa() {
        abrir(Exemplo.cheio); tocar("Pessoas"); tocar("Elisa", true); tocar("Paguei", true)
        esperar { existe("Fica tudo acertado", true) }
        trocarValor("1000"); esperar { existe("Ainda ficam faltando R$ 20,00", true) }
        tocar("Salvar"); esperar("parcial") { devo(1, 6) == 2000L }
    }

    @Test fun pagarAMaisDizQuemPassaADever() {
        abrir(Exemplo.cheio); tocar("Pessoas"); tocar("Elisa", true); tocar("Paguei", true)
        trocarValor("3500"); esperar { existe("Elisa passa a dever R$ 5,00 a você.", true) }
    }
}
