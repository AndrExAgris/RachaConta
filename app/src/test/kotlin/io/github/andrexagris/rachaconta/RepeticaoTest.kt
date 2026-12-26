package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.DividaAntiga
import io.github.andrexagris.rachaconta.logica.Intervalo
import io.github.andrexagris.rachaconta.logica.Motivo
import io.github.andrexagris.rachaconta.logica.Origem
import io.github.andrexagris.rachaconta.logica.Repeticao
import io.github.andrexagris.rachaconta.logica.SaldoPar
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RepeticaoTest {
    private fun dia(t: String) = LocalDate.parse(t)

    @Test fun dia31NaoAndaParaTras() {
        val r = Repeticao(Intervalo.MES, 1, dia("2026-12-31"))
        assertEquals(listOf("2026-12-31", "2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30").map(::dia), (0..4).map { r.data(it) })
        assertEquals(dia("2028-02-29"), Repeticao(Intervalo.ANO, 1, dia("2024-02-29")).data(4)); assertEquals(dia("2027-01-14"), Repeticao(Intervalo.SEMANA, 2, dia("2026-12-31")).data(1))
        assertEquals(dia("2027-01-10"), Repeticao(Intervalo.DIA, 10, dia("2026-12-31")).data(1))
    }

    @Test fun lancaOsAtrasadosEParaNoFim() {
        val r = Repeticao(Intervalo.MES, 1, dia("2026-10-10"), fim = dia("2027-01-10"))
        assertEquals(emptyList<LocalDate>(), r.devidas(0, dia("2026-10-09"))); assertEquals(1, r.devidas(0, dia("2026-10-10")).size)
        assertEquals(listOf("2026-11-10", "2026-12-10").map(::dia), r.devidas(1, dia("2027-01-09")))
        assertEquals(4, r.devidas(0, dia("2030-01-01")).size); assertEquals(dia("2027-01-10"), r.proxima(3)); assertEquals(null, r.proxima(4))
        assertEquals(400, Repeticao(Intervalo.DIA, 1, dia("2000-01-01")).devidas(0, dia("2026-12-26")).size)
    }

    @Test fun pausaPulaOQuePassou() {
        val r = Repeticao(Intervalo.MES, 1, dia("2026-01-10"))
        assertEquals(12, r.pularAte(3, dia("2026-12-26"))); assertEquals(11, r.pularAte(3, dia("2026-12-10"))); assertEquals(3, r.pularAte(3, dia("2026-02-01")))
    }

    @Test fun mesmoPeriodo() {
        assertTrue(Repeticao.mesmoPeriodo(Intervalo.MES, dia("2026-12-01"), dia("2026-12-31"))); assertFalse(Repeticao.mesmoPeriodo(Intervalo.MES, dia("2026-12-01"), dia("2025-12-01")))
        // Semana que atravessa o ano.
        assertTrue(Repeticao.mesmoPeriodo(Intervalo.SEMANA, dia("2026-12-28"), dia("2027-01-03"))); assertFalse(Repeticao.mesmoPeriodo(Intervalo.SEMANA, dia("2027-01-03"), dia("2027-01-04")))
        assertTrue(Repeticao.mesmoPeriodo(Intervalo.ANO, dia("2026-01-01"), dia("2026-12-31"))); assertFalse(Repeticao.mesmoPeriodo(Intervalo.DIA, dia("2026-01-01"), dia("2026-01-02")))
    }

    private fun par(centavos: Long, vararg m: Pair<String, Long>) =
        SaldoPar(1, 2, centavos, m.map { (d, v) -> Motivo(Origem.DeLancamento(0, d, dia(d).toEpochDay(), Tipo.GASTO), v) }.sortedByDescending { it.origem.data })

    /** O pagamento abate primeiro o mais antigo: a idade é a do que ainda falta pagar. */
    @Test fun idadeDaDivida() {
        fun desde(s: SaldoPar) = LocalDate.ofEpochDay(Saldos.desde(s))
        assertEquals(dia("2026-01-05"), desde(par(1000, "2026-01-05" to 1000L)))
        assertEquals(dia("2026-03-01"), desde(par(500, "2026-01-05" to 1000L, "2026-03-01" to 500L, "2026-02-01" to -1000L)))
        assertEquals(dia("2026-01-05"), desde(par(1200, "2026-01-05" to 1000L, "2026-03-01" to 500L, "2026-04-01" to -300L)))
    }

    @Test fun avisaNoPrazoEDeNovoACadaPrazo() {
        val desde = dia("2026-11-01")
        assertFalse(DividaAntiga.avisar(desde, null, 30, dia("2026-11-30"))); assertTrue(DividaAntiga.avisar(desde, null, 30, dia("2026-12-01")))
        assertFalse(DividaAntiga.avisar(desde, dia("2026-12-01"), 30, dia("2026-12-30"))); assertTrue(DividaAntiga.avisar(desde, dia("2026-12-01"), 30, dia("2026-12-31")))
        // O aviso sobre uma dívida anterior, já quitada, não atrasa o da nova.
        assertTrue(DividaAntiga.avisar(desde, dia("2026-10-30"), 7, dia("2026-11-08")))
    }
}
