package io.github.andrexagris.rachaconta.logica

/** Uma pessoa no resumo do rolê: quanto pagou, quanto era a parte dela e o que tem a receber (negativo: a pagar). */
data class PessoaRelatorio(val nome: String, val pagou: Long, val parte: Long, val saldo: Long) {
    /** O que não é gasto: quanto já pagou a outras pessoas para acertar (negativo: quanto já recebeu). */
    val acertou: Long get() = saldo - (pagou - parte)
}

data class LancamentoRelatorio(val titulo: String, val detalhe: String, val observacao: String?, val valor: Long)

/** O conteúdo do PDF e da imagem de um rolê, já em texto pronto para desenhar. O que está em aberto só entra em [total] e na lista. */
data class Relatorio(
    val nome: String, val subtitulo: String, val total: Long, val pessoas: List<PessoaRelatorio>, val lancamentos: List<LancamentoRelatorio>,
    val acerto: List<Pair<String, Long>>, val pendentes: Int, val totalPendente: Long,
) {
    companion object {
        /**
         * Resumo dos lançamentos [ls] de um rolê. O acerto usa o menor número de transferências, como na aba Acerto do
         * evento. [nome] dá o nome de cada pessoa e [data] escreve a data de um lançamento.
         */
        fun de(
            evento: EventoInfo, participantes: Collection<Long>, ls: List<Lancamento>, observacoes: Map<Long, String>, ordem: Ordem,
            nome: (Long) -> String, data: (Long) -> String,
        ): Relatorio {
            val gastos = ls.filter { it.tipo == Tipo.GASTO }
            val saldos = Saldos.liquidos(Contas.doEvento(ls, evento.id, ordem))
            // Nas listas, a ordem é a dos nomes que aparecem (eu tenho outro nome aqui). As contas seguem a do app.
            val envolvidos = (participantes + ls.flatMap { it.pagadores.keys + it.participantes.keys }).distinct(); val leitura = Ordem(envolvidos.associateWith(nome))
            val todos = envolvidos.sortedWith(leitura); val valem = ls.filter { !it.pendente }
            fun nomes(ids: Collection<Long>) = ids.sortedWith(leitura).map(nome).let { n -> if (n.size < 2) n.joinToString() else n.dropLast(1).joinToString(", ") + " e " + n.last() }
            fun detalhe(l: Lancamento): String {
                val quem = when (l.tipo) {
                    Tipo.PAGAMENTO -> "${nomes(l.pagadores.keys)} pagou para ${nomes(l.participantes.keys)}"
                    Tipo.DIVIDA -> "${nomes(l.participantes.keys)} deve a ${nomes(l.pagadores.keys)}"
                    Tipo.GASTO -> {
                        val pagou = when (l.pagadores.size) {
                            0 -> "Ainda não pago"
                            1 -> "${nomes(l.pagadores.keys)} pagou"
                            else -> l.pagadores.keys.sortedWith(leitura).joinToString(", ") { "${nome(it)} pagou ${Valor.formatar(l.pagadores.getValue(it))}" }
                        }
                        val entre = when {
                            l.participantes.isEmpty() -> "divisão em aberto"
                            todos.size > 1 && l.participantes.keys.containsAll(todos) && l.modo == ModoDivisao.IGUAL -> "dividido entre todos"
                            l.modo == ModoDivisao.IGUAL -> "dividido entre ${nomes(l.participantes.keys)}"
                            else -> Divisao.partes(l, ordem).filterValues { it > 0 }.let { p -> p.keys.sortedWith(leitura).joinToString(", ") { "${nome(it)} ${Valor.formatar(p.getValue(it))}" } }
                        }
                        "$pagou · $entre"
                    }
                }
                return "${data(l.dataHora)} · $quem"
            }
            return Relatorio(
                nome = evento.nome,
                subtitulo = data(evento.data) + " · " + (if (todos.size == 1) "1 pessoa" else "${todos.size} pessoas"),
                total = gastos.sumOf { it.total },
                pessoas = todos.map { p -> PessoaRelatorio(nome(p), valem.filter { it.tipo == Tipo.GASTO }.sumOf { it.pagadores[p] ?: 0L }, Contas.parteDe(valem, p, ordem), saldos[p] ?: 0L) },
                lancamentos = ls.sortedWith(compareBy({ it.dataHora }, { it.id })).map { LancamentoRelatorio(it.titulo, detalhe(it), observacoes[it.id], it.total) },
                acerto = Acerto.otimizado(saldos, ordem).map { "${nome(it.de)} paga para ${nome(it.para)}" to it.centavos },
                pendentes = ls.count { it.pendente }, totalPendente = ls.filter { it.pendente }.sumOf { it.total },
            )
        }
    }
}
