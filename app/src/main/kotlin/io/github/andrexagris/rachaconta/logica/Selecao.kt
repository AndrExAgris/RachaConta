package io.github.andrexagris.rachaconta.logica

import java.text.Normalizer

/** Pessoa vista pela busca: só o que a seleção precisa. */
data class PessoaBusca(val id: Long, val nome: String, val apelido: String? = null, val arquivada: Boolean = false)

/** Resultado da busca: quem achou, e o que oferecer se o nome digitado não estiver entre os candidatos. */
data class ResultadoBusca(
    val achados: List<Long>,
    /** Nome a criar ("Criar pessoa 'Nome'"), quando ninguém tem exatamente esse nome. */
    val criar: String?,
    /** Pessoa que já existe com esse nome mas está fora dos candidatos (fora do evento): oferecer trazer para o evento. */
    val trazer: Long?,
)

/**
 * Seleção de pessoas nos lançamentos: uma faixa curta de chips ("Eu" e as mais recentes) e uma busca para o resto.
 */
object Selecao {
    /** Quantas pessoas cabem na faixa de chips (duas linhas na tela de um Galaxy A24, com o "Eu"). */
    const val TAMANHO_FAIXA = 6

    /** Sem acento, minúsculas e sem espaços sobrando: "  Jóão " e "joao" ficam iguais. */
    fun normalizar(texto: String): String =
        Normalizer.normalize(texto.trim(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().replace(Regex("\\s+"), " ")

    /**
     * Quando cada pessoa foi usada pela última vez: o maior id de lançamento em que ela aparece (o id cresce na ordem em
     * que os lançamentos foram criados, mesmo com a data do gasto mudada para trás).
     */
    fun recencia(lancamentos: List<Lancamento>): Map<Long, Long> {
        val r = HashMap<Long, Long>()
        for (l in lancamentos) for (p in l.pagadores.keys + l.participantes.keys) if ((r[p] ?: Long.MIN_VALUE) < l.id) r[p] = l.id
        return r
    }

    /**
     * Faixa de chips: "Eu" primeiro (se for candidato), depois os candidatos usados mais recentemente, completando com a
     * ordem alfabética quem nunca foi usado; até [tamanho]. Quem já está marcado e ficou de fora entra no fim, para estar
     * sempre visível. A ordem não depende do que está marcado, para os chips não pularem de lugar ao tocar.
     */
    fun faixa(candidatos: Collection<Long>, marcados: Collection<Long>, eu: Long, recencia: Map<Long, Long>, ordem: Ordem, tamanho: Int = TAMANHO_FAIXA): List<Long> {
        val outros = candidatos.filter { it != eu }.sortedWith(
            compareByDescending<Long> { recencia[it] ?: Long.MIN_VALUE }.then { a, b -> ordem.compare(a, b) },
        )
        val base = (if (eu in candidatos) listOf(eu) else emptyList()) + outros
        val curta = base.take(tamanho)
        val fora = marcados.filter { it !in curta }.sortedWith { a, b -> ordem.compare(a, b) }
        return curta + fora
    }

    /**
     * Títulos já usados em gastos, para não digitar de novo: os que começam (ou têm palavra que começa) com [termo], do
     * mais repetido entre os últimos gastos para o menos, e o mais recente no empate. Igual ao já digitado não aparece.
     */
    fun titulos(lancamentos: List<Lancamento>, termo: String, limite: Int = 4, ultimos: Int = 60): List<String> {
        val t = normalizar(termo)
        return lancamentos.filter { it.tipo == Tipo.GASTO }.sortedByDescending { it.id }.take(ultimos)
            .groupBy { normalizar(it.titulo) }
            .filterKeys { k -> k.isNotEmpty() && k != t && (t.isEmpty() || k.startsWith(t) || k.split(' ').any { it.startsWith(t) }) }
            .values.sortedWith(compareByDescending<List<Lancamento>> { it.size }.thenByDescending { it.first().id })
            .take(limite).map { it.first().titulo }
    }

    /**
     * O último gasto (do mesmo evento, ou fora de evento) dividido entre duas pessoas ou mais, todas ainda disponíveis:
     * serve para repetir o mesmo grupo com um toque.
     */
    fun ultimoGrupo(lancamentos: List<Lancamento>, eventoId: Long?, candidatos: Collection<Long>): Lancamento? =
        lancamentos.filter { it.tipo == Tipo.GASTO && it.eventoId == eventoId && it.participantes.size > 1 && candidatos.containsAll(it.participantes.keys) }
            .maxByOrNull { it.id }

    /**
     * Busca por nome ou apelido, sem acento e sem diferenciar maiúsculas, só entre os [candidatos] (no evento, os
     * participantes). Quem começa com o termo vem antes de quem só o contém. Se nenhuma pessoa (nem fora dos candidatos)
     * tem exatamente o nome digitado, oferece criar; se tem e ela está fora dos candidatos e ativa, oferece trazer.
     */
    fun buscar(termo: String, pessoas: List<PessoaBusca>, candidatos: Set<Long>, ordem: Ordem, limite: Int = 8): ResultadoBusca {
        val t = normalizar(termo)
        if (t.isEmpty()) return ResultadoBusca(emptyList(), null, null)
        fun campos(p: PessoaBusca) = listOfNotNull(normalizar(p.nome), p.apelido?.let { normalizar(it) }?.takeIf { it.isNotEmpty() })
        val achados = pessoas.filter { it.id in candidatos }
            .mapNotNull { p ->
                val cs = campos(p)
                when {
                    cs.any { c -> c.startsWith(t) || c.split(' ').any { it.startsWith(t) } } -> p.id to 0
                    cs.any { it.contains(t) } -> p.id to 1
                    else -> null
                }
            }
            .sortedWith(compareBy<Pair<Long, Int>> { it.second }.then { a, b -> ordem.compare(a.first, b.first) })
            .map { it.first }.take(limite)
        val mesmoNome = pessoas.firstOrNull { normalizar(it.nome) == t }
        return ResultadoBusca(
            achados,
            criar = if (mesmoNome == null) termo.trim().replace(Regex("\\s+"), " ") else null,
            trazer = mesmoNome?.takeIf { it.id !in candidatos && !it.arquivada }?.id,
        )
    }
}

/** Busca do Histórico: o termo aparece no título ou no começo do nome (ou apelido) de alguém envolvido. */
class BuscaHistorico(termo: String, pessoas: List<PessoaBusca>) {
    private val t = Selecao.normalizar(termo)
    private val quem: Set<Long> = if (t.isEmpty()) emptySet() else pessoas.filter { p ->
        listOfNotNull(p.nome, p.apelido).any { n -> Selecao.normalizar(n).split(' ').any { it.startsWith(t) } }
    }.map { it.id }.toSet()

    fun combina(titulo: String, envolvidos: Collection<Long>): Boolean =
        t.isEmpty() || Selecao.normalizar(titulo).contains(t) || envolvidos.any { it in quem }
}
