package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.Cobranca
import io.github.andrexagris.rachaconta.logica.Contas
import io.github.andrexagris.rachaconta.logica.EventoInfo
import io.github.andrexagris.rachaconta.logica.FormatoCobranca
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.LinhaEvento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.SaldoPar
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CobrancaTest {
    private val EU = 1L; private val B = 2L; private val C = 3L
    private val zona = ZoneId.of("America/Sao_Paulo")
    private val ordem = Ordem(mapOf(EU to "Eu", B to "B", C to "C"))
    private fun dia(d: Int) = LocalDate.of(2026, 12, d).atTime(12, 0).atZone(zona).toInstant().toEpochMilli()

    private fun gasto(id: Long, titulo: String, dia: Int, total: Long, pagador: Long, vararg entre: Long) =
        Lancamento(id, Tipo.GASTO, titulo, total, dia(dia), null, ModoDivisao.IGUAL, mapOf(pagador to total), entre.associateWith { 1L })
    private fun pagamento(id: Long, dia: Int, total: Long, de: Long, para: Long) =
        Lancamento(id, Tipo.PAGAMENTO, "Pagamento", total, dia(dia), null, ModoDivisao.IGUAL, mapOf(de to total), mapOf(para to total))

    /** O par "B deve a mim", calculado como o app calcula (conta geral). */
    private fun parBEu(lancs: List<Lancamento>, linhas: List<LinhaEvento> = emptyList(), eventos: Map<Long, EventoInfo> = emptyMap()): SaldoPar =
        Saldos.pares(Contas.geral(lancs, linhas, eventos, ordem), ordem).single { it.devedor == B && it.credor == EU }

    private fun tabelaDe(msg: String) = msg.substringAfter("```\n").substringBefore("\n```").lines()
    private fun valorDaLinha(l: String): Long {
        val v = l.substringAfterLast("R$ ").replace(".", "").replace(",", "").toLong()
        return if (l.contains("-R$")) -v else v
    }

    private val mes = listOf(
        gasto(1, "Uber da UDESC", 2, 1600, EU, EU, B),           // B me deve 8,00
        gasto(2, "Açaí", 5, 900, B, EU, B),                      // eu devo 4,50 a B: abate
        gasto(3, "Rolê do shopping", 14, 4000, EU, EU, B),       // B me deve 20,00
    )

    @Test fun detalhadaComOExemploDoAndre() {
        val s = parBEu(mes)
        assertEquals(2350L, s.centavos)
        val msg = Cobranca.detalhada("B", s.motivos, s.centavos, null, zona)
        assertEquals(
            """
            Oi, B! Segue o que ficou entre a gente:
            ```
            02/12 Uber da UDESC      R$ 8,00
            05/12 Açaí              -R$ 4,50
            14/12 Rolê do shopping  R$ 20,00

            Total                   R$ 23,50
            ```
            """.trimIndent(),
            msg,
        )
    }

    @Test fun totalBateComOSaldoEComASomaDasLinhas() {
        val lancs = mes + pagamento(4, 16, 500, B, EU) + gasto(5, "Pizza", 18, 6000, EU, EU, B, C)
        val s = parBEu(lancs)
        val tabela = tabelaDe(Cobranca.detalhada("B", s.motivos, s.centavos, null, zona))
        val total = tabela.last()
        assertTrue(total.startsWith("Total"))
        assertEquals(s.centavos, valorDaLinha(total))
        assertEquals(s.centavos, tabela.dropLast(2).sumOf { valorDaLinha(it) })
    }

    @Test fun oQueAbateApareceNegativo() {
        val s = parBEu(mes + pagamento(4, 16, 500, B, EU))
        val tabela = tabelaDe(Cobranca.detalhada("B", s.motivos, s.centavos, null, zona))
        assertTrue(tabela.single { it.contains("Açaí") }.endsWith("-R$ 4,50"))
        assertTrue(tabela.single { it.contains("Pagamento") }.endsWith("-R$ 5,00"))
        assertEquals(1850L, valorDaLinha(tabela.last()))
    }

    @Test fun eventoFechadoViraUmaLinhaSo() {
        val noEvento = listOf(
            gasto(10, "Gasolina", 20, 9000, EU, EU, B, C).copy(eventoId = 7),
            gasto(11, "Pedágio", 20, 3000, EU, EU, B, C).copy(eventoId = 7),
            gasto(12, "Almoço", 21, 6000, C, EU, B, C).copy(eventoId = 7),
        )
        val linhas = Contas.fecharEvento(noEvento, 7, ordem)
        val eventos = mapOf(7L to EventoInfo(7, "Viagem pra praia", dia(20), fechado = true))
        val s = parBEu(mes + noEvento, linhas, eventos)
        val tabela = tabelaDe(Cobranca.detalhada("B", s.motivos, s.centavos, null, zona))
        assertEquals(1, tabela.count { it.contains("Viagem pra praia") })
        assertFalse(tabela.any { it.contains("Gasolina") || it.contains("Pedágio") || it.contains("Almoço") })
        assertEquals(s.centavos, valorDaLinha(tabela.last()))
    }

    @Test fun colunasAlinhadasENomesLongosCortados() {
        val lancs = mes + gasto(6, "Churrasco de fim de ano na casa da tia", 20, 250000, EU, EU, B)
        val s = parBEu(lancs)
        val tabela = tabelaDe(Cobranca.detalhada("B", s.motivos, s.centavos, null, zona)).filter { it.isNotEmpty() }
        // Todas as linhas com a mesma largura (valores alinhados à direita), dentro do limite.
        assertEquals(1, tabela.map { it.length }.distinct().size)
        assertTrue(tabela.first().length <= Cobranca.LARGURA)
        val longa = tabela.single { it.contains("Churrasco") }
        assertTrue(longa.contains("…"))
        assertTrue(longa.endsWith("R$ 1.250,00"))
        // A descrição termina no mesmo ponto em todas as linhas: o valor começa na mesma coluna.
        val inicioValor = tabela.map { l -> l.indexOf("R$").let { if (l[it - 1] == '-') it - 1 else it } }
        assertEquals(tabela.map { it.length - Cobranca.valor(valorDaLinha(it)).length }, inicioValor)
        assertEquals("Churrasco d…", Cobranca.caber("Churrasco de fim de ano", 12))
        assertEquals("Açaí        ", Cobranca.caber("Açaí", 12))
    }

    @Test fun curtaSemEComPix() {
        val s = parBEu(mes)
        val curta = Cobranca.mensagem(FormatoCobranca.CURTA, "B", s.motivos, s.centavos, null, zona)
        assertEquals("Oi, B! Ficou R$ 23,50 entre a gente (Rolê do shopping e Uber da UDESC).", curta)
        val comPix = Cobranca.mensagem(FormatoCobranca.CURTA, "B", s.motivos, s.centavos, "eu@exemplo.com", zona)
        assertEquals("$curta\n\nPix: eu@exemplo.com", comPix)
        // Chave em branco conta como sem chave.
        assertEquals(curta, Cobranca.mensagem(FormatoCobranca.CURTA, "B", s.motivos, s.centavos, "  ", zona))
    }

    @Test fun detalhadaSemEComPix() {
        val s = parBEu(mes)
        val sem = Cobranca.mensagem(FormatoCobranca.DETALHADA, "B", s.motivos, s.centavos, null, zona)
        assertTrue(sem.endsWith("```"))
        assertFalse(sem.contains("Pix"))
        val com = Cobranca.mensagem(FormatoCobranca.DETALHADA, "B", s.motivos, s.centavos, "48999990000", zona)
        assertEquals("$sem\n\nPix: 48999990000", com)
    }

    @Test fun curtaSemTituloESemRepetir() {
        fun m(titulo: String, i: Long) = io.github.andrexagris.rachaconta.logica.Motivo(io.github.andrexagris.rachaconta.logica.Origem.DeLancamento(i, titulo, i, Tipo.GASTO), 100)
        assertEquals("Oi, B! Ficou R$ 5,00 entre a gente.", Cobranca.curta("B", listOf(m("Dívida", 1)), 500, null))
        assertEquals("Oi, B! Ficou R$ 5,00 entre a gente (Uber).", Cobranca.curta("B", listOf(m("Uber", 1), m("Uber", 2)), 500, null))
        assertEquals("Oi, B! Ficou R$ 5,00 entre a gente (T5, T4, T3 e mais 2).", Cobranca.curta("B", (1L..5L).map { m("T$it", it) }, 500, null))
    }

    @Test fun numeroParaOWhatsApp() {
        val certo = "5548999990000"
        for (t in listOf("48 99999-0000", "(048) 99999-0000", "+55 48 99999-0000", "55 48 99999-0000", "0 15 48 99999-0000", "0055 48 99999-0000")) assertEquals(t, certo, Cobranca.numeroWhatsApp(t))
        assertEquals("554833330000", Cobranca.numeroWhatsApp("48 3333-0000"))
        assertEquals("5555999990000", Cobranca.numeroWhatsApp("55 99999-0000")) // DDD 55 (RS)
        assertEquals("351912345678", Cobranca.numeroWhatsApp("+351 912 345 678"))
        assertEquals(null, Cobranca.numeroWhatsApp("99999-0000")); assertEquals(null, Cobranca.numeroWhatsApp(""))
    }

    @Test fun resumoDoEventoParaOGrupo() {
        val nomes = mapOf(EU to "Eu", B to "Bia", C to "Caio")
        val ts = listOf(io.github.andrexagris.rachaconta.logica.Transferencia(B, EU, 1000), io.github.andrexagris.rachaconta.logica.Transferencia(C, B, 250))
        assertEquals(
            "Praia: R$ 90,00 no total.\nPara acertar:\n• Bia paga R$ 10,00 para mim\n• Caio paga R$ 2,50 para Bia\n\nPix: chave",
            Cobranca.resumoEvento("Praia", 9000, ts, EU, nomes::getValue, "chave"),
        )
        // Ninguém me paga: a chave não vai junto.
        assertFalse(Cobranca.resumoEvento("Praia", 9000, ts.drop(1), EU, nomes::getValue, "chave").contains("Pix"))
    }
}
