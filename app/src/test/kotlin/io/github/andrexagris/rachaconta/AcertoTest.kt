package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.Acerto
import io.github.andrexagris.rachaconta.logica.Movimento
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Origem
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Tipo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AcertoTest : BaseTelas() {
    private fun dados() = runBlocking { dao.tudo().paraDados() }

    @Test fun marcarPagoEDesfazer() {
        abrir(Exemplo.cheio); val antes = dados().liqGeral
        tocar("Acertar contas"); tocar("Já pagou"); foto("acerto-confirmar"); tocar("Marcar como pago")
        esperar { existe("Pagamento registrado.") }
        assertEquals(10, dados().lancamentos.size); assertEquals(0L, dados().liqGeral.values.sum())
        tocar("Desfazer"); esperar("desfeito") { dados().lancamentos.size == 9 }
        assertEquals(antes, dados().liqGeral)
    }

    @Test fun motivoDeCadaTransferencia() {
        abrir(Exemplo.cheio); tocar("Acertar contas"); tocar("Ana → você"); esperar { existe("10/12 · Uber da UDESC") }; foto("acerto-motivo")
        tocar("Otimizado"); tocar("Você → Diego Albuquerque"); esperar { existe("não devem nada um ao outro", true) }; foto("acerto-motivo-otimizado")
    }

    /** Depois de pagar tudo pelo Otimizado, o que sobra entre os pares é só círculo, e dá para zerar. */
    @Test fun pagarTudoPeloOtimizadoTermina() {
        val d = Exemplo.cheio.paraDados()
        fun mov(t: io.github.andrexagris.rachaconta.logica.Transferencia, i: Int) = Movimento(t.para, t.de, t.centavos, Origem.DeLancamento(100L + i, "Pagamento", 0, Tipo.PAGAMENTO))
        assertEquals(emptyList<Any>(), Acerto.emCirculo(d.paresGeral))
        val pagos = d.movGeral + Acerto.otimizado(d.liqGeral, d.ordem).mapIndexed { i, t -> mov(t, i) }
        assertTrue(Saldos.liquidos(pagos).values.all { it == 0L })
        val sobra = Saldos.pares(pagos, d.ordem); assertTrue(sobra.isNotEmpty())
        assertEquals(sobra, Acerto.emCirculo(sobra))
        assertEquals(emptyList<Any>(), Saldos.pares(pagos + Acerto.direto(sobra).mapIndexed { i, t -> mov(t, 50 + i) }, d.ordem))
    }

    @Test fun zerarOCirculoPelaTela() {
        val ps = Exemplo.pessoas.take(4)
        abrir(Exemplo.backup(ps, ls = listOf(Exemplo.gasto(1, "Uber", 1000, 1, listOf(2)), Exemplo.gasto(2, "Pizza", 1000, 2, listOf(3)), Exemplo.gasto(3, "Bar", 1000, 3, listOf(1)))))
        tocar("Acertar contas"); esperar { existe("Dívidas que se anulam") }; foto("acerto-circulo"); tocar("Zerar estas dívidas")
        esperar("tudo zerado") { dados().paresGeral.isEmpty() }; esperar { existe("Tudo acertado") }
    }

    @Test fun outroValorDentroDoEvento() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); tocar("Acerto"); tocar("Já pagou"); tocar("Pagou outro valor")
        esperar { existe("Churrasco na praia") }; trocarValor("500"); tocar("Salvar")
        esperar("salvo no evento") { dados().lancamentos.any { it.tipo == Tipo.PAGAMENTO && it.total == 500L && it.eventoId == 2L } }
    }

    /** Em redes de dívida ao acaso, os dois modos zeram todo mundo, e o Otimizado nunca usa mais transferências. */
    @Test fun osDoisModosSempreZeramTodosOsSaldos() {
        val r = Random(42)
        repeat(300) { rodada ->
            val n = 2 + r.nextInt(13); val ordem = Ordem((1L..n).associateWith { "P$it" })
            val movs = List(1 + r.nextInt(30)) {
                val a = 1L + r.nextInt(n); var b = 1L + r.nextInt(n); if (a == b) b = a % n + 1
                Movimento(a, b, 1L + r.nextInt(if (rodada % 2 == 0) 5 else 50_000), Origem.DeLancamento(it.toLong(), "x", 0, Tipo.GASTO))
            }
            val liq = Saldos.liquidos(movs); val direto = Acerto.direto(Saldos.pares(movs, ordem)); val otimo = Acerto.otimizado(liq, ordem)
            for (ts in listOf(direto, otimo)) {
                val s = liq.toMutableMap()
                for (t in ts) { assertTrue(t.centavos > 0 && t.de != t.para); s[t.de] = s.getValue(t.de) + t.centavos; s[t.para] = s.getValue(t.para) - t.centavos }
                assertTrue("sobrou saldo: $s", s.values.all { it == 0L })
            }
            val comSaldo = liq.count { it.value != 0L }
            assertTrue(otimo.size <= maxOf(0, comSaldo - 1)); if (comSaldo <= Acerto.LIMITE_EXATO) assertTrue("otimizado ${otimo.size} > direto ${direto.size}", otimo.size <= direto.size)
        }
    }
}
