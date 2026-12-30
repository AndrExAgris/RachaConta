package io.github.andrexagris.rachaconta.logica

import java.text.Collator
import java.util.Locale

/*
 * Cálculo puro do Racha Conta: divisão, dívidas entre pares, saldos e acerto.
 * Todo valor está em centavos inteiros (Long). Nada aqui depende do Android.
 */

enum class Tipo { GASTO, PAGAMENTO, DIVIDA }

enum class ModoDivisao { IGUAL, VALORES, PARTES }

/**
 * Um lançamento, já no formato do cálculo.
 * - Gasto: [pagadores] (pessoa → centavos pagos) e [participantes] (pessoa → valor; no modo Igual o valor é ignorado,
 *   em Valores são centavos e em Partes é o peso).
 * - Pagamento "A pagou X para B": pagador A, participante B. Abate o que A deve a B.
 * - Dívida "A deve X a B": pagador B, participante A.
 * Sem pagador ou sem participante, o lançamento está pendente (ainda não pago / divisão em aberto) e não gera dívida.
 */
data class Lancamento(
    val id: Long,
    val tipo: Tipo,
    val titulo: String,
    val total: Long,
    val dataHora: Long,
    val eventoId: Long?,
    val modo: ModoDivisao,
    val pagadores: Map<Long, Long>,
    val participantes: Map<Long, Long>,
    /** Quem ficou com os centavos que sobraram nesta divisão (pessoa → centavos), como foi gravado ao salvar. */
    val sobras: Map<Long, Long> = emptyMap(),
) {
    val pendente: Boolean get() = pagadores.isEmpty() || participantes.isEmpty()
    val semPagador: Boolean get() = pagadores.isEmpty()
}

/** De onde vem uma dívida: um lançamento ou a linha deixada por um evento fechado. */
sealed interface Origem {
    val titulo: String
    val data: Long

    data class DeLancamento(val id: Long, override val titulo: String, override val data: Long, val tipo: Tipo) : Origem
    data class DeEvento(val eventoId: Long, override val titulo: String, override val data: Long) : Origem
}

/** "devedor deve centavos a credor", por causa de [origem]. */
data class Movimento(val devedor: Long, val credor: Long, val centavos: Long, val origem: Origem)

/** Um motivo do saldo de um par: [centavos] positivo aumenta o que o devedor do par deve ao credor. */
data class Motivo(val origem: Origem, val centavos: Long)

/** Saldo compensado de um par: [devedor] deve [centavos] a [credor] (sempre > 0), e os lançamentos que o formam. */
data class SaldoPar(val devedor: Long, val credor: Long, val centavos: Long, val motivos: List<Motivo>)

data class Transferencia(val de: Long, val para: Long, val centavos: Long)

/** Ordem alfabética em português (sem diferenciar acento e maiúscula), com o id para desempatar. */
class Ordem(private val nomes: Map<Long, String>) : Comparator<Long> {
    private val collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply { strength = Collator.PRIMARY }
    override fun compare(a: Long, b: Long): Int {
        val c = collator.compare(nomes[a] ?: "", nomes[b] ?: "")
        return if (c != 0) c else a.compareTo(b)
    }
}

object Divisao {
    /** [a] × [b] ÷ [c], arredondado para baixo, sem estourar o Long quando os valores são muito altos. */
    private fun proporcao(a: Long, b: Long, c: Long): Long =
        if (a == 0L || b <= Long.MAX_VALUE / a) a * b / c else (a.toBigInteger() * b.toBigInteger() / c.toBigInteger()).toLong()

    /** Parte de cada um arredondada para baixo, e quantos centavos sobram. No modo Valores nada sobra. */
    private fun semSobra(total: Long, modo: ModoDivisao, participantes: Map<Long, Long>): Pair<Map<Long, Long>, Long> {
        if (participantes.isEmpty() || modo == ModoDivisao.VALORES) return participantes to 0L
        val pesos = if (modo == ModoDivisao.IGUAL) participantes.mapValues { 1L } else participantes.mapValues { it.value.coerceAtLeast(0) }
        val soma = pesos.values.sum()
        if (soma == 0L) return pesos to 0L
        val base = pesos.mapValues { proporcao(total, it.value, soma) }
        return base to total - base.values.sum()
    }

    /** Quem pode receber um centavo que sobrou: todos na divisão igual, quem tem peso na divisão por partes. */
    private fun podeReceber(modo: ModoDivisao, participantes: Map<Long, Long>, pessoa: Long) =
        pessoa in participantes && (modo == ModoDivisao.IGUAL || participantes.getValue(pessoa) > 0)

    /**
     * Quem fica com os centavos que sobram, ou vazio se a divisão fecha exata. Vale o que está gravado no gasto
     * ([gravadas]). Sem uma escolha gravada que sirva, vale a regra das versões até a 0.5.0: tudo para a primeira pessoa
     * da divisão em ordem alfabética.
     */
    fun sobras(total: Long, modo: ModoDivisao, participantes: Map<Long, Long>, ordem: Ordem, gravadas: Map<Long, Long> = emptyMap()): Map<Long, Long> {
        val resto = semSobra(total, modo, participantes).second
        if (resto == 0L) return emptyMap()
        val uteis = gravadas.filterValues { it != 0L }
        if (uteis.values.sum() == resto && uteis.all { (p, v) -> v > 0 && podeReceber(modo, participantes, p) }) return uteis
        return mapOf(participantes.keys.filter { podeReceber(modo, participantes, it) }.sortedWith(ordem).first() to resto)
    }

    /** Escolhe quem fica com os centavos que sobram num gasto novo: um para cada, na ordem da [fila] (ver [Rodizio]). */
    fun distribuirSobra(total: Long, modo: ModoDivisao, participantes: Map<Long, Long>, fila: List<Long>): Map<Long, Long> {
        val resto = semSobra(total, modo, participantes).second
        return fila.filter { podeReceber(modo, participantes, it) }.take(resto.toInt()).associateWith { 1L }
    }

    /** Parte de cada participante no total, já com os centavos que sobram ([sobras]). No modo Valores, os valores como estão. */
    fun partes(total: Long, modo: ModoDivisao, participantes: Map<Long, Long>, ordem: Ordem, gravadas: Map<Long, Long> = emptyMap()): Map<Long, Long> {
        val base = semSobra(total, modo, participantes).first
        val extra = sobras(total, modo, participantes, ordem, gravadas)
        return if (extra.isEmpty()) base else base.mapValues { (p, v) -> v + (extra[p] ?: 0L) }
    }

    fun partes(l: Lancamento, ordem: Ordem) = partes(l.total, l.modo, l.participantes, ordem, l.sobras)

    /**
     * Completa uma divisão por valores: o que falta para o [total] é dividido igualmente entre quem ainda está em branco
     * (zero), com os centavos que sobram na ordem da [fila]. Quem já tem valor não muda. Sem ninguém em branco, ou se já
     * passou do total, devolve como está.
     */
    fun completar(total: Long, valores: Map<Long, Long>, fila: List<Long>): Map<Long, Long> {
        val vazios = valores.filterValues { it == 0L }
        val falta = total - valores.values.sum()
        if (vazios.isEmpty() || falta <= 0) return valores
        val extra = distribuirSobra(falta, ModoDivisao.IGUAL, vazios, fila)
        return valores + vazios.mapValues { falta / vazios.size + (extra[it.key] ?: 0L) }
    }

    /**
     * Dívidas criadas por um lançamento: cada participante deve sua parte a quem pagou; com vários pagadores, na
     * proporção do que cada um pagou (o centavo que sobra vai para o primeiro pagador em ordem alfabética).
     * Quem pagou não deve a si mesmo. Lançamento pendente não gera nada.
     */
    fun movimentos(l: Lancamento, ordem: Ordem): List<Movimento> {
        if (l.pendente) return emptyList()
        val origem = Origem.DeLancamento(l.id, l.titulo, l.dataHora, l.tipo)
        val partes = partes(l, ordem)
        val pagadores = l.pagadores.keys.sortedWith(ordem)
        val totalPago = l.pagadores.values.sum()
        if (totalPago <= 0L) return emptyList()
        // Matriz participante × pagador proporcional (arredondada para baixo); os centavos que faltam são
        // distribuídos em ordem alfabética, de modo que cada participante deve exatamente a sua parte e cada
        // pagador recebe exatamente o que pagou.
        val participantes = partes.keys.sortedWith(ordem)
        val m = mutableMapOf<Pair<Long, Long>, Long>()
        for (p in participantes) for (q in pagadores) m[p to q] = proporcao(partes.getValue(p), l.pagadores.getValue(q), totalPago)
        val faltaLinha = participantes.associateWith { p -> partes.getValue(p) - pagadores.sumOf { m.getValue(p to it) } }.toMutableMap()
        val faltaColuna = pagadores.associateWith { q -> l.pagadores.getValue(q) - participantes.sumOf { m.getValue(it to q) } }.toMutableMap()
        var i = 0; var j = 0
        while (i < participantes.size && j < pagadores.size) {
            val p = participantes[i]; val q = pagadores[j]
            val v = minOf(faltaLinha.getValue(p), faltaColuna.getValue(q))
            if (v > 0) { m[p to q] = m.getValue(p to q) + v; faltaLinha[p] = faltaLinha.getValue(p) - v; faltaColuna[q] = faltaColuna.getValue(q) - v }
            if (faltaLinha.getValue(p) <= 0) i++ else j++
        }
        val saida = mutableListOf<Movimento>()
        for ((pq, v) in m) if (pq.first != pq.second && v > 0) saida += Movimento(pq.first, pq.second, v, origem)
        return saida
    }
}

/** Rodízio do centavo que sobra: uma fila em que quem recebe um centavo vai para o fim. */
object Rodizio {
    /**
     * A fila das [pessoas], refeita pelos centavos gravados em [lancamentos] (o id cresce na ordem em que foram criados).
     * Começa em ordem alfabética, e quem recebe junto vai para o fim na ordem em que estava: num grupo que não muda,
     * ninguém fica mais de um centavo à frente dos outros. [menos]: o lançamento que está sendo editado, que não conta.
     */
    fun fila(lancamentos: Collection<Lancamento>, pessoas: Collection<Long>, ordem: Ordem, menos: Long? = null): List<Long> {
        var fila = pessoas.sortedWith(ordem)
        for (l in lancamentos.filter { l -> l.id != menos && l.sobras.keys.any { it in fila } }.sortedBy { it.id }) {
            val (receberam, esperam) = fila.partition { (l.sobras[it] ?: 0L) > 0 }
            if (receberam.isNotEmpty()) fila = esperam + receberam
        }
        return fila
    }
}

object Saldos {
    /** Junta todos os movimentos de cada par e compensa: se A deve 20 a B e B deve 12 a A, fica A deve 8 a B. */
    fun pares(movimentos: List<Movimento>, ordem: Ordem): List<SaldoPar> {
        val porPar = movimentos.groupBy { minOf(it.devedor, it.credor) to maxOf(it.devedor, it.credor) }
        val saida = mutableListOf<SaldoPar>()
        for ((par, movs) in porPar) {
            val (a, b) = par
            // saldo > 0: a deve a b
            val saldo = movs.sumOf { if (it.devedor == a) it.centavos else -it.centavos }
            if (saldo == 0L) continue
            val devedor = if (saldo > 0) a else b
            val credor = if (saldo > 0) b else a
            val motivos = movs.groupBy { it.origem }.map { (origem, ms) ->
                Motivo(origem, ms.sumOf { if (it.devedor == devedor) it.centavos else -it.centavos })
            }.filter { it.centavos != 0L }.sortedByDescending { it.origem.data }
            saida += SaldoPar(devedor, credor, kotlin.math.abs(saldo), motivos)
        }
        return saida.sortedWith(compareBy<SaldoPar, Long>(ordem) { it.devedor }.thenBy(ordem) { it.credor })
    }

    /**
     * Desde quando existe o que ainda se deve neste saldo: pagamentos e descontos abatem primeiro o mais antigo, então o
     * que resta são os motivos mais novos até completar o valor.
     */
    fun desde(s: SaldoPar): Long {
        var soma = 0L; var data = Long.MAX_VALUE
        for (m in s.motivos.filter { it.centavos > 0 }.sortedByDescending { it.origem.data }) {
            soma += m.centavos; data = m.origem.data
            if (soma >= s.centavos) break
        }
        return data
    }

    /** Quanto [a] deve a [b], compensado (negativo: é [b] quem deve a [a]). */
    fun entre(movimentos: List<Movimento>, a: Long, b: Long): Long = movimentos.sumOf {
        when { it.devedor == a && it.credor == b -> it.centavos; it.devedor == b && it.credor == a -> -it.centavos; else -> 0L }
    }

    /** Saldo líquido de cada pessoa: positivo = tem a receber, negativo = tem a pagar. A soma é sempre zero. */
    fun liquidos(movimentos: List<Movimento>): Map<Long, Long> {
        val r = mutableMapOf<Long, Long>()
        for (m in movimentos) {
            r[m.credor] = (r[m.credor] ?: 0) + m.centavos
            r[m.devedor] = (r[m.devedor] ?: 0) - m.centavos
        }
        return r
    }
}

object Acerto {
    /** Limite para procurar o mínimo exato de transferências; acima disso, fica o guloso. */
    const val LIMITE_EXATO = 12

    /** Modo Direto: cada par acerta o próprio saldo. */
    fun direto(pares: List<SaldoPar>): List<Transferencia> = pares.map { Transferencia(it.devedor, it.credor, it.centavos) }

    /**
     * Dívidas que se anulam em círculo: A deve a B, B deve a C e C deve a A, e cada um termina com saldo zero. Acontece
     * depois de pagar tudo pelo Otimizado: ninguém precisa pagar mais nada, mas os pares continuam com dívida no papel.
     * Devolve os pares dos grupos (pessoas ligadas por dívidas) em que o saldo de todo mundo é zero.
     */
    fun emCirculo(pares: List<SaldoPar>): List<SaldoPar> {
        val grupo = mutableMapOf<Long, Long>()
        fun raiz(p: Long): Long { var r = p; while (grupo.getOrPut(r) { r } != r) r = grupo.getValue(r); return r }
        for (s in pares) grupo[raiz(s.devedor)] = raiz(s.credor)
        val liquido = mutableMapOf<Long, Long>()
        for (s in pares) { liquido.merge(s.devedor, -s.centavos, Long::plus); liquido.merge(s.credor, s.centavos, Long::plus) }
        val comSaldo = liquido.filterValues { it != 0L }.keys.map { raiz(it) }.toSet()
        return pares.filter { raiz(it.devedor) !in comSaldo }
    }

    /**
     * Modo Otimizado: com até [LIMITE_EXATO] pessoas com saldo, separa no máximo de subgrupos que se zeram sozinhos
     * (o mínimo exato de transferências é n − número de subgrupos) e acerta cada subgrupo ligando o maior devedor ao
     * maior credor. Acima disso, só o guloso. Sempre no máximo n − 1 transferências.
     */
    fun otimizado(saldos: Map<Long, Long>, ordem: Ordem): List<Transferencia> {
        val ids = saldos.filterValues { it != 0L }.keys.sortedWith(ordem)
        if (ids.isEmpty()) return emptyList()
        if (ids.size > LIMITE_EXATO) return guloso(ids.associateWith { saldos.getValue(it) }, ordem)
        val grupos = subgruposQueZeram(ids.map { saldos.getValue(it) })
        return grupos.flatMap { g -> guloso(g.associate { ids[it] to saldos.getValue(ids[it]) }, ordem) }
    }

    /** Liga repetidamente o maior devedor ao maior credor. */
    fun guloso(saldos: Map<Long, Long>, ordem: Ordem): List<Transferencia> {
        val s = saldos.filterValues { it != 0L }.toMutableMap()
        val saida = mutableListOf<Transferencia>()
        while (true) {
            val devedor = s.filterValues { it < 0 }.entries
                .sortedWith(compareBy<Map.Entry<Long, Long>> { it.value }.thenBy(ordem) { it.key }).firstOrNull() ?: break
            val credor = s.filterValues { it > 0 }.entries
                .sortedWith(compareByDescending<Map.Entry<Long, Long>> { it.value }.thenBy(ordem) { it.key }).firstOrNull() ?: break
            val v = minOf(-devedor.value, credor.value)
            saida += Transferencia(devedor.key, credor.key, v)
            s[devedor.key] = devedor.value + v
            s[credor.key] = credor.value - v
            if (s[devedor.key] == 0L) s.remove(devedor.key)
            if (s[credor.key] == 0L) s.remove(credor.key)
        }
        return saida
    }

    /**
     * Partição dos índices no máximo de subgrupos de soma zero (programação dinâmica sobre subconjuntos).
     * dp[m] = maior número de subgrupos de soma zero em que dá para separar m (para m de soma zero).
     */
    internal fun subgruposQueZeram(valores: List<Long>): List<List<Int>> {
        val n = valores.size
        val total = 1 shl n
        val soma = LongArray(total)
        for (m in 1 until total) {
            val bit = Integer.numberOfTrailingZeros(m)
            soma[m] = soma[m and (m - 1)] + valores[bit]
        }
        val dp = IntArray(total)
        for (m in 1 until total) {
            var melhor = 0
            var resto = m
            while (resto != 0) {
                val bit = resto and -resto
                melhor = maxOf(melhor, dp[m xor bit])
                resto = resto xor bit
            }
            dp[m] = melhor + if (soma[m] == 0L) 1 else 0
        }
        // Reconstrução: tira um subgrupo de soma zero de cada vez sem perder subgrupos.
        val grupos = mutableListOf<List<Int>>()
        var restante = total - 1
        while (restante != 0) {
            var escolhido = restante
            var sub = restante
            while (sub != 0) {
                if (sub != restante && soma[sub] == 0L && dp[restante xor sub] == dp[restante] - 1 &&
                    Integer.bitCount(sub) < Integer.bitCount(escolhido)
                ) escolhido = sub
                sub = (sub - 1) and restante
            }
            grupos += (0 until n).filter { escolhido and (1 shl it) != 0 }
            restante = restante xor escolhido
        }
        return grupos
    }
}

/** Uma linha deixada na conta geral por um evento fechado: "evento: devedor deve centavos a credor". */
data class LinhaEvento(val eventoId: Long, val devedor: Long, val credor: Long, val centavos: Long)

data class EventoInfo(val id: Long, val nome: String, val data: Long, val fechado: Boolean)

/** A conta de uma pessoa num evento: [saldo] = [pagou] − [parte] + [acertou] (positivo: tem a receber). */
data class ContaPessoa(val pagou: Long, val parte: Long, val saldo: Long) {
    /** O que não é gasto: pagamentos feitos e dívidas a receber (negativo: pagamentos recebidos e dívidas a pagar). */
    val acertou: Long get() = saldo - (pagou - parte)
}

object Contas {
    /** A conta de cada pessoa que aparece nos lançamentos já completos do evento; os que estão em aberto não entram. */
    fun porPessoa(lancamentos: List<Lancamento>, eventoId: Long, ordem: Ordem): Map<Long, ContaPessoa> {
        val valem = lancamentos.filter { it.eventoId == eventoId && !it.pendente }
        val saldos = Saldos.liquidos(doEvento(valem, eventoId, ordem))
        return valem.flatMap { it.pagadores.keys + it.participantes.keys }.distinct().associateWith { p ->
            ContaPessoa(valem.filter { it.tipo == Tipo.GASTO }.sumOf { it.pagadores[p] ?: 0L }, parteDe(valem, p, ordem), saldos[p] ?: 0L)
        }
    }

    /**
     * Movimentos da conta geral: lançamentos avulsos e as linhas dos eventos fechados.
     * Lançamentos de evento (aberto ou fechado) não entram: o evento aberto fica só nele, e o fechado já virou linha.
     */
    fun geral(lancamentos: List<Lancamento>, linhas: List<LinhaEvento>, eventos: Map<Long, EventoInfo>, ordem: Ordem): List<Movimento> {
        val avulsos = lancamentos.filter { it.eventoId == null }.flatMap { Divisao.movimentos(it, ordem) }
        val deEventos = linhas.filter { eventos[it.eventoId]?.fechado == true }.map {
            val e = eventos.getValue(it.eventoId)
            Movimento(it.devedor, it.credor, it.centavos, Origem.DeEvento(e.id, e.nome, e.data))
        }
        return avulsos + deEventos
    }

    /** Quem deveria pagar o próximo gasto do evento para a conta se equilibrar: quem mais deve. Null se ninguém deve. */
    fun proximoAPagar(contas: Map<Long, ContaPessoa>, ordem: Ordem): Long? =
        contas.filterValues { it.saldo < 0 }.entries.sortedWith(compareBy<Map.Entry<Long, ContaPessoa>> { it.value.saldo }.thenBy(ordem) { it.key }).firstOrNull()?.key

    /** Quanto os gastos já divididos custam para [pessoa]: a soma das partes dela, tenha pagado ou não. */
    fun parteDe(lancamentos: List<Lancamento>, pessoa: Long, ordem: Ordem): Long =
        lancamentos.filter { it.tipo == Tipo.GASTO && pessoa in it.participantes }.sumOf { Divisao.partes(it, ordem)[pessoa] ?: 0L }

    /** Movimentos de dentro de um evento. */
    fun doEvento(lancamentos: List<Lancamento>, eventoId: Long, ordem: Ordem): List<Movimento> =
        lancamentos.filter { it.eventoId == eventoId }.flatMap { Divisao.movimentos(it, ordem) }

    /** Gastos do evento ainda não pagos ou com a divisão em aberto: precisam ser resolvidos antes de fechar. */
    fun pendentesDoEvento(lancamentos: List<Lancamento>, eventoId: Long): List<Lancamento> =
        lancamentos.filter { it.eventoId == eventoId && it.pendente }

    /**
     * Fechar evento: o saldo que sobrou vira o menor conjunto de linhas que zera o evento (modo Otimizado).
     * Se todo mundo acertou dentro do evento, não sobra nenhuma linha. Gera erro se houver gasto pendente.
     */
    fun fecharEvento(lancamentos: List<Lancamento>, eventoId: Long, ordem: Ordem): List<LinhaEvento> {
        require(pendentesDoEvento(lancamentos, eventoId).isEmpty()) { "Há gastos ainda não pagos no evento" }
        val liquidos = Saldos.liquidos(doEvento(lancamentos, eventoId, ordem))
        return Acerto.otimizado(liquidos, ordem).map { LinhaEvento(eventoId, it.de, it.para, it.centavos) }
    }
}

object Candidatos {
    /**
     * Pessoas que aparecem nos chips de um lançamento ("Quem pagou?", "Dividir entre", "Para quem?").
     * - Fora de evento: as pessoas ativas.
     * - Dentro de evento: só os participantes do evento; outros amigos não aparecem.
     * Em qualquer caso, quem já está marcado no lançamento continua aparecendo (para não sumir ao editar).
     * Ordem: "Eu" primeiro, depois alfabética.
     */
    fun paraLancamento(ativas: List<Long>, participantesEvento: Set<Long>?, marcados: Set<Long>, eu: Long, ordem: Ordem): List<Long> {
        val base = participantesEvento ?: ativas.toSet()
        return (base + marcados).sortedWith { a, b -> if ((a == eu) != (b == eu)) (if (a == eu) -1 else 1) else ordem.compare(a, b) }
    }
}
