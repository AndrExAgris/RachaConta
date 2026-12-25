package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.ui.porQue
import io.github.andrexagris.rachaconta.ui.quando
import io.github.andrexagris.rachaconta.ui.resumo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TextosTest {
    private fun ms(dia: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, dia, h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun datasDasListas() {
        val agora = ms(25, 0, 30)
        assertEquals("hoje, 00:10", quando(ms(25, 0, 10), agora))
        assertEquals("ontem, 23:50", quando(ms(24, 23, 50), agora)) // vinte minutos antes, mas já é outro dia
        assertEquals("23/12/2026", quando(ms(23, 12, 0), agora))
    }

    @Test fun resumoDoLancamentoFalaComVoce() {
        val d = Exemplo.cheio.paraDados(); fun r(id: Long) = d.resumo(d.lancamentos.first { it.id == id }).substringBeforeLast(" · ")
        assertEquals("Você pagou · entre 2", r(1)); assertEquals("Bruno pagou · entre 6", r(2)); assertEquals("Dividido entre 4", r(5))
    }

    @Test fun porQueDoSaldo() {
        val d = Exemplo.cheio.paraDados()
        assertEquals(" · Uber da UDESC, Uber de volta", porQue(d.paresGeral.first { it.devedor == 2L && it.credor == 1L }))
    }
}
