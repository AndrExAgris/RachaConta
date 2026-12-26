package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.logica.Acerto
import io.github.andrexagris.rachaconta.logica.Contas
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.EventoInfo
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.LinhaEvento
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Movimento
import io.github.andrexagris.rachaconta.logica.Ordem
import io.github.andrexagris.rachaconta.logica.Origem
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Tipo
import io.github.andrexagris.rachaconta.logica.Transferencia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LogicaTest {
    // Pessoas do cenário: Eu, A, B, C, D, E
    private val EU = 1L; private val A = 2L; private val B = 3L; private val C = 4L; private val D = 5L; private val E = 6L
    private val nomes = mapOf(EU to "Eu", A to "A", B to "B", C to "C", D to "D", E to "E")
    private val ordem = Ordem(nomes)
    private var proximoId = 1L

    private fun gasto(
        titulo: String, total: Long, pagadores: Map<Long, Long>, entre: List<Long>,
        evento: Long? = null, modo: ModoDivisao = ModoDivisao.IGUAL, valores: Map<Long, Long>? = null,
    ) = Lancamento(proximoId++, Tipo.GASTO, titulo, total, proximoId * 1000, evento, modo, pagadores, valores ?: entre.associateWith { 1L })

    private fun pagamento(de: Long, para: Long, v: Long, evento: Long? = null) =
        Lancamento(proximoId++, Tipo.PAGAMENTO, "Pagamento", v, proximoId * 1000, evento, ModoDivisao.IGUAL, mapOf(de to v), mapOf(para to 1L))

    private fun divida(devedor: Long, credor: Long, v: Long) =
        Lancamento(proximoId++, Tipo.DIVIDA, "Dívida", v, proximoId * 1000, null, ModoDivisao.IGUAL, mapOf(credor to v), mapOf(devedor to 1L))

    private fun deve(pares: List<io.github.andrexagris.rachaconta.logica.SaldoPar>, devedor: Long, credor: Long): Long =
        pares.firstOrNull { it.devedor == devedor && it.credor == credor }?.centavos
            ?: -(pares.firstOrNull { it.devedor == credor && it.credor == devedor }?.centavos ?: 0L)

    // ---------- Divisão e centavos ----------

    @Test fun divisaoIgualSemPerderCentavos() {
        val o = Ordem(mapOf(10L to "Caio", 11L to "Ana", 12L to "Bia"))
        val p = Divisao.partes(100, ModoDivisao.IGUAL, mapOf(10L to 1L, 11L to 1L, 12L to 1L), o)
        assertEquals(100L, p.values.sum())
        assertEquals(34L, p[11L]) // sem escolha gravada, vale a regra antiga: Ana, a primeira em ordem alfabética
        assertEquals(33L, p[10L]); assertEquals(33L, p[12L])
        assertEquals(mapOf(11L to 1L), Divisao.sobras(100, ModoDivisao.IGUAL, mapOf(10L to 1L, 11L to 1L, 12L to 1L), o))
        assertEquals(emptyMap<Long, Long>(), Divisao.sobras(99, ModoDivisao.IGUAL, mapOf(10L to 1L, 11L to 1L, 12L to 1L), o))
    }

    @Test fun divisaoPorPartesEValores() {
        val p = Divisao.partes(1000, ModoDivisao.PARTES, mapOf(A to 2L, B to 1L, C to 0L), ordem)
        assertEquals(1000L, p.values.sum())
        assertEquals(667L, p[A]); assertEquals(333L, p[B]); assertEquals(0L, p[C])
        val v = Divisao.partes(1000, ModoDivisao.VALORES, mapOf(A to 300L, B to 700L), ordem)
        assertEquals(mapOf(A to 300L, B to 700L), v)
    }

    @Test fun centavosNuncaSePerdemEmDivisoesAleatorias() {
        val r = Random(7)
        repeat(500) {
            val pessoas = (1L..(2 + r.nextInt(8))).toList()
            val o = Ordem(pessoas.associateWith { "P$it" })
            val total = r.nextLong(1, 100_000)
            val modo = if (r.nextBoolean()) ModoDivisao.IGUAL else ModoDivisao.PARTES
            val entre = pessoas.filter { r.nextBoolean() }.ifEmpty { listOf(pessoas.first()) }
            val pagadores = pessoas.filter { r.nextInt(3) == 0 }.ifEmpty { listOf(pessoas.last()) }
            // divide o total entre os pagadores
            val pagos = pagadores.associateWith { total / pagadores.size }.toMutableMap()
            pagos[pagadores.first()] = pagos.getValue(pagadores.first()) + total - pagos.values.sum()
            val l = Lancamento(1, Tipo.GASTO, "x", total, 0, null, modo, pagos, entre.associateWith { 1L + r.nextInt(3) })
            // Metade com o centavo gravado pelo rodízio, metade pela regra antiga.
            .let { if (it.total % 2 == 0L) it else it.copy(sobras = Divisao.distribuirSobra(total, modo, it.participantes, pessoas.shuffled(r))) }
            val partes = Divisao.partes(l, o)
            assertEquals(total, partes.values.sum())
            val movs = Divisao.movimentos(l, o)
            // O que cada participante deve, somado ao que ele mesmo pagou da própria parte, é a parte dele.
            val liq = Saldos.liquidos(movs)
            assertEquals(0L, liq.values.sum())
            for (p in pessoas) {
                val esperado = (pagos[p] ?: 0L) - (partes[p] ?: 0L)
                assertEquals("pessoa $p", esperado, liq[p] ?: 0L)
            }
        }
    }

    @Test fun valoresMuitoAltosNaoEstouram() {
        val max = 99_999_999_999L // o maior valor que o campo aceita
        val l = gasto("Casa", max, mapOf(A to max - 7, B to 7), listOf(A, B, C), modo = ModoDivisao.PARTES, valores = mapOf(A to 1L, B to 999L, C to 7L))
        val partes = Divisao.partes(max, l.modo, l.participantes, ordem); assertEquals(max, partes.values.sum())
        val liq = Saldos.liquidos(Divisao.movimentos(l, ordem)); assertEquals(0L, liq.values.sum())
        for (p in listOf(A, B, C)) assertEquals((l.pagadores[p] ?: 0L) - partes.getValue(p), liq[p] ?: 0L)
    }

    @Test fun variosPagadoresNaProporcao() {
        // 90 pago por A (60) e B (30), dividido igual entre A, B e C: cada um 30.
        val l = gasto("Pizza", 9000, mapOf(A to 6000, B to 3000), listOf(A, B, C))
        val pares = Saldos.pares(Divisao.movimentos(l, ordem), ordem)
        assertEquals(2000L, deve(pares, C, A))
        assertEquals(1000L, deve(pares, C, B))
        assertEquals(1000L, deve(pares, B, A)) // B devia 20 a A e A devia 10 a B
    }

    @Test fun gastoAindaNaoPagoNaoGeraDivida() {
        val semPagador = gasto("Restaurante", 10000, emptyMap(), listOf(A, B))
        val semDivisao = gasto("Compras do rolê", 5000, mapOf(A to 5000), emptyList())
        assertTrue(semPagador.pendente); assertTrue(semDivisao.pendente)
        assertTrue(Divisao.movimentos(semPagador, ordem).isEmpty())
        assertTrue(Divisao.movimentos(semDivisao, ordem).isEmpty())
    }

    // ---------- Compensação entre pares ----------

    @Test fun compensacaoEntrePares() {
        // Eu devo 20 ao B, B me deve 12 → fica Eu devo 8 ao B.
        val movs = Divisao.movimentos(divida(EU, B, 2000), ordem) + Divisao.movimentos(divida(B, EU, 1200), ordem)
        val pares = Saldos.pares(movs, ordem)
        assertEquals(1, pares.size)
        assertEquals(800L, deve(pares, EU, B))
        assertEquals(2, pares.single().motivos.size)
    }

    @Test fun pagamentoAbateDivida() {
        val movs = listOf(divida(A, B, 5000), pagamento(A, B, 3000)).flatMap { Divisao.movimentos(it, ordem) }
        assertEquals(2000L, deve(Saldos.pares(movs, ordem), A, B))
        val quitado = movs + Divisao.movimentos(pagamento(A, B, 2000), ordem)
        assertTrue(Saldos.pares(quitado, ordem).isEmpty())
    }

    // ---------- Acerto ----------

    private fun aplicar(saldos: Map<Long, Long>, ts: List<Transferencia>): Map<Long, Long> {
        val s = saldos.toMutableMap()
        for (t in ts) {
            assertTrue(t.centavos > 0)
            s[t.de] = (s[t.de] ?: 0) + t.centavos
            s[t.para] = (s[t.para] ?: 0) - t.centavos
        }
        return s
    }

    @Test fun otimizadoZeraTudoComNoMaximoNMenosUm() {
        val r = Random(42)
        repeat(300) {
            val n = 2 + r.nextInt(14) // cobre o exato (até 12) e o guloso (acima)
            val ids = (100L until 100L + n).toList()
            val o = Ordem(ids.associateWith { "P$it" })
            val vals = ids.dropLast(1).associateWith { r.nextLong(-50_000, 50_000) }.toMutableMap()
            vals[ids.last()] = -vals.values.sum()
            assertEquals(0L, vals.values.sum())
            val ts = Acerto.otimizado(vals, o)
            val comSaldo = vals.count { it.value != 0L }
            assertTrue("n=$comSaldo t=${ts.size}", ts.size <= maxOf(0, comSaldo - 1))
            assertTrue(aplicar(vals, ts).values.all { it == 0L })
        }
    }

    @Test fun otimizadoAchaOMinimoExato() {
        // Dois subgrupos que se zeram sozinhos: {+5, −5} e {+3, +4, −7}. Mínimo = 5 − 2 = 3 transferências.
        val o = Ordem((1L..5L).associateWith { "P$it" })
        val saldos = mapOf(1L to 500L, 2L to -500L, 3L to 300L, 4L to 400L, 5L to -700L)
        val ts = Acerto.otimizado(saldos, o)
        assertEquals(3, ts.size)
        assertTrue(aplicar(saldos, ts).values.all { it == 0L })
        // O guloso puro, nesse caso, precisaria de 4.
        val g = Acerto.guloso(mapOf(1L to 600L, 2L to -500L, 3L to 300L, 4L to 300L, 5L to -700L), o)
        assertTrue(g.size <= 4)
    }

    @Test fun diretoAcertaCadaPar() {
        val movs = listOf(divida(A, B, 1000), divida(B, C, 1000)).flatMap { Divisao.movimentos(it, ordem) }
        val pares = Saldos.pares(movs, ordem)
        assertEquals(setOf(Transferencia(A, B, 1000), Transferencia(B, C, 1000)), Acerto.direto(pares).toSet())
        // O otimizado liga A direto a C.
        assertEquals(listOf(Transferencia(A, C, 1000)), Acerto.otimizado(Saldos.liquidos(movs), ordem))
    }

    // ---------- Eventos ----------

    @Test fun fecharEReabrirEvento() {
        val ev = 50L
        val lancs = mutableListOf(
            gasto("Pizza", 6000, mapOf(A to 6000), listOf(A, B, C), evento = ev),
            pagamento(B, A, 2000, evento = ev),
        )
        val info = mapOf(ev to EventoInfo(ev, "Rolê", 0, fechado = false))
        // Aberto: nada na conta geral.
        assertTrue(Contas.geral(lancs, emptyList(), info, ordem).isEmpty())
        // Com gasto ainda não pago, não fecha.
        val comPendente = lancs + gasto("Sorvete", 1500, emptyMap(), listOf(A, B), evento = ev)
        assertEquals(1, Contas.pendentesDoEvento(comPendente, ev).size)
        assertTrue(runCatching { Contas.fecharEvento(comPendente, ev, ordem) }.isFailure)
        // Fecha: sobra C devendo 20 a A.
        val linhas = Contas.fecharEvento(lancs, ev, ordem)
        assertEquals(listOf(LinhaEvento(ev, C, A, 2000)), linhas)
        val fechado = mapOf(ev to EventoInfo(ev, "Rolê", 0, fechado = true))
        val geral = Contas.geral(lancs, linhas, fechado, ordem)
        assertEquals(1, geral.size)
        assertTrue(geral.single().origem is Origem.DeEvento)
        assertEquals(2000L, deve(Saldos.pares(geral, ordem), C, A))
        // Reabrir: as linhas saem (o app apaga) e o evento volta a ficar fora da conta geral.
        assertTrue(Contas.geral(lancs, linhas, info, ordem).isEmpty())
        assertTrue(Contas.geral(lancs, emptyList(), info, ordem).isEmpty())
    }

    @Test fun eventoTodoAcertadoNaoLevaNada() {
        val ev = 51L
        val lancs = listOf(
            gasto("Pizza", 6000, mapOf(A to 6000), listOf(A, B, C), evento = ev),
            pagamento(B, A, 2000, evento = ev),
            pagamento(C, B, 2000, evento = ev), // C pagou B, que repassa…
            pagamento(B, A, 2000, evento = ev), // …para A: pares diretos não zeram, mas o líquido zera
        )
        assertTrue(Contas.fecharEvento(lancs, ev, ordem).isEmpty())
    }

    // ---------- Cenário do mês com A, B, C, D e E ----------

    @Test fun cenarioDoMes() {
        val ev = 77L
        val todos = listOf(EU, A, B, C, D, E)
        val lancs = listOf(
            gasto("Uber", 2000, mapOf(EU to 2000), listOf(EU, A)),
            gasto("Uber", 3000, mapOf(EU to 3000), listOf(EU, A, B)),
            gasto("Açaí", 6000, mapOf(B to 6000), todos),
            gasto("Uber", 3300, mapOf(EU to 3300), listOf(EU, A, B)),
            gasto("Shopping", 12000, mapOf(C to 12000), todos),
            gasto("Cinema", 5000, mapOf(E to 5000), listOf(EU, E)),
            // Evento com todos: D pagou a pizza (180, 30 de cada); quase todos acertaram, B pagou só 12.
            gasto("Pizza", 18000, mapOf(D to 18000), todos, evento = ev),
            pagamento(EU, D, 3000, ev), pagamento(A, D, 3000, ev), pagamento(C, D, 3000, ev),
            pagamento(E, D, 3000, ev), pagamento(B, D, 1200, ev),
        )
        val linhas = Contas.fecharEvento(lancs, ev, ordem)
        assertEquals(listOf(LinhaEvento(ev, B, D, 1800)), linhas) // sobrou B devendo 18 a D

        val eventos = mapOf(ev to EventoInfo(ev, "Rolê do shopping", 0, fechado = true))
        val movs = Contas.geral(lancs, linhas, eventos, ordem)
        val pares = Saldos.pares(movs, ordem)

        // Meus Ubers: A me deve 10 + 10 + 11 = 31.
        assertEquals(3100L, deve(pares, A, EU))
        // O açaí do B (10) descontado dos meus Ubers (10 + 11): B me deve 11.
        assertEquals(1100L, deve(pares, B, EU))
        val motivosB = pares.single { it.devedor == B && it.credor == EU }.motivos
        assertEquals(3, motivosB.size)
        assertEquals(listOf(-1000L), motivosB.filter { it.origem.titulo == "Açaí" }.map { it.centavos })
        assertEquals(2100L, motivosB.filter { it.origem.titulo == "Uber" }.sumOf { it.centavos })
        // Eu devo a C a minha parte do shopping e a E a minha parte do cinema.
        assertEquals(2000L, deve(pares, EU, C))
        assertEquals(2500L, deve(pares, EU, E))
        // C só recebe: 20 de cada um, menos o açaí que C devia ao B (B deve 20 − 10 = 10 a C).
        assertEquals(2000L, deve(pares, A, C))
        assertEquals(1000L, deve(pares, B, C))
        assertEquals(2000L, deve(pares, D, C))
        assertEquals(2000L, deve(pares, E, C))
        // D: deve o shopping a C e o açaí a B, e recebe do B o que sobrou do evento (18 − 10 = 8).
        assertEquals(800L, deve(pares, B, D))
        assertEquals(0L, deve(pares, D, EU))
        // E: deve o shopping a C e o açaí a B, e recebe a minha parte do cinema.
        assertEquals(1000L, deve(pares, E, B))
        // A deve o açaí a B.
        assertEquals(1000L, deve(pares, A, B))

        val liq = Saldos.liquidos(movs)
        assertEquals(0L, liq.values.sum())
        assertEquals(9000L, liq[C]) // C a receber
        assertEquals(-300L, liq[EU]) // 31 + 11 − 20 − 25
        assertEquals(-6100L, liq[A]) // 31 (Eu) + 10 (B, açaí) + 20 (C, shopping)
        assertEquals(-900L, liq[B]) // −11 (Eu) −10 (C) −8 (D) +10 (A) +10 (E)
        assertEquals(-1200L, liq[D]) // −20 (C, shopping) +8 (B: 18 do evento − 10 do açaí)
        assertEquals(-500L, liq[E]) // +25 (Eu, cinema) −20 (C) −10 (B)
        // Cada saldo é explicado pelos lançamentos que o formam: a soma dos motivos dá o saldo do par.
        for (p in pares) assertEquals(p.centavos, p.motivos.sumOf { it.centavos })
        // A linha do evento aparece como motivo do par B → D.
        assertTrue(pares.single { it.devedor == B && it.credor == D }.motivos.any { it.origem is Origem.DeEvento && it.centavos == 1800L })

        // Acerto otimizado da conta geral zera tudo com no máximo n − 1 transferências.
        val ts = Acerto.otimizado(liq, ordem)
        assertTrue(ts.size <= liq.count { it.value != 0L } - 1)
        assertTrue(aplicar(liq, ts).values.all { it == 0L })
    }

    @Test fun somaDosSaldosSempreZero() {
        val r = Random(3)
        val ids = (1L..7L).toList()
        val o = Ordem(ids.associateWith { "P$it" })
        val lancs = (1..200).map { i ->
            val pag = ids.random(r)
            val total = r.nextLong(1, 30_000)
            Lancamento(i.toLong(), Tipo.GASTO, "g$i", total, i.toLong(), null, ModoDivisao.IGUAL, mapOf(pag to total), ids.filter { r.nextBoolean() }.ifEmpty { ids }.associateWith { 1L })
        }
        val movs: List<Movimento> = lancs.flatMap { Divisao.movimentos(it, o) }
        assertEquals(0L, Saldos.liquidos(movs).values.sum())
        // Pares e líquidos concordam.
        val pares = Saldos.pares(movs, o)
        val liqPares = mutableMapOf<Long, Long>()
        for (p in pares) { liqPares[p.credor] = (liqPares[p.credor] ?: 0) + p.centavos; liqPares[p.devedor] = (liqPares[p.devedor] ?: 0) - p.centavos }
        assertEquals(Saldos.liquidos(movs).filterValues { it != 0L }, liqPares.filterValues { it != 0L })
    }
}
