package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.rachaconta.logica.Contas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdMedidas
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.logica.BuscaHistorico
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Um pedaço do Histórico: o nome do mês, um evento fechado ou uma sequência de lançamentos avulsos. */
private sealed interface Bloco {
    data class Mes(val nome: String) : Bloco
    data class DeEvento(val e: EventoEnt) : Bloco
    data class Avulsos(val ls: List<Lancamento>) : Bloco
}

/** Quantos lançamentos cabem num painel: em pedaços, a lista só desenha o que está à vista. */
private const val POR_PAINEL = 20

/** Primeiro instante do período escolhido. */
fun inicioDoPeriodo(periodo: String, hoje: LocalDate = LocalDate.now(), zona: ZoneId = ZoneId.systemDefault()): Long = when (periodo) {
    "mes" -> hoje.withDayOfMonth(1)
    "3meses" -> hoje.minusMonths(3)
    "ano" -> hoje.minusYears(1)
    else -> null
}?.atStartOfDay(zona)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE

private fun blocos(eventos: List<EventoEnt>, avulsos: List<Lancamento>): List<Bloco> {
    val zona = ZoneId.systemDefault()
    val formato = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"))
    val itens = (eventos.map { it.data to (it as Any) } + avulsos.map { it.dataHora to (it as Any) }).sortedByDescending { it.first }
    val saida = mutableListOf<Bloco>()
    var mes: YearMonth? = null
    var juntos = mutableListOf<Lancamento>()
    fun fechar() { if (juntos.isNotEmpty()) saida += Bloco.Avulsos(juntos); juntos = mutableListOf() }
    for ((quando, item) in itens) {
        val m = YearMonth.from(Instant.ofEpochMilli(quando).atZone(zona))
        if (m != mes) { fechar(); mes = m; saida += Bloco.Mes(m.format(formato).replaceFirstChar { it.uppercase() }) }
        if (item is Lancamento) { juntos += item; if (juntos.size == POR_PAINEL) fechar() } else { fechar(); saida += Bloco.DeEvento(item as EventoEnt) }
    }
    fechar()
    return saida
}

/** Histórico por mês: eventos fechados e lançamentos avulsos, com busca por título ou pessoa e filtro de período. */
@Composable
fun TelaHistorico(d: Dados, nav: Nav, pessoaInicial: Long? = null) {
    var pessoa by rememberSaveable { mutableStateOf(pessoaInicial) }
    var periodo by rememberSaveable { mutableStateOf("tudo") }
    var termo by rememberSaveable { mutableStateOf("") }
    val (eventos, avulsos) = remember(d, pessoa, periodo, termo) {
        val inicio = inicioDoPeriodo(periodo)
        val busca = BuscaHistorico(termo, d.paraBusca)
        fun serve(titulo: String, quem: Collection<Long>) = (pessoa == null || pessoa in quem) && busca.combina(titulo, quem)
        d.eventos.filter { it.fechado && it.data >= inicio && serve(it.nome, d.participantes[it.id].orEmpty()) } to
            d.lancamentos.filter { it.eventoId == null && it.dataHora >= inicio && serve(it.titulo, it.pagadores.keys + it.participantes.keys) }
    }
    val lista = remember(eventos, avulsos) { blocos(eventos, avulsos) }
    val gasto = avulsos.filter { it.tipo == Tipo.GASTO }.sumOf { it.total } + eventos.sumOf { d.totalGastoEvento(it.id) }

    // Quanto disso é a parte da pessoa escolhida (ou minha), tenha pagado ou não.
    val deQuem = pessoa ?: d.euId
    val parte = remember(d, eventos, avulsos, deQuem) { Contas.parteDe(avulsos + eventos.flatMap { d.lancamentosDoEvento(it.id) }, deQuem, d.ordem) }
    OdTelaApp("Histórico", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        Box(Modifier.padding(p)) {
            LazyColumn(
                Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(OdEspacos.e4),
                contentPadding = PaddingValues(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e4),
            ) {
                item("busca") { CampoTexto(termo, { termo = it }, "Buscar", dica = "Título ou pessoa") }
                item("periodo") { OdSegmentado(listOf("mes" to "Mês", "3meses" to "3 meses", "ano" to "1 ano", "tudo" to "Tudo"), periodo, { periodo = it }) }
                // As pessoas mais recentes a um toque; as outras, pela busca.
                item("pessoas") {
                    Chips {
                        Chip("Todos", pessoa == null, { pessoa = null })
                        for (pid in Selecao.faixa(d.pessoas.map { it.id }, listOfNotNull(pessoa), d.euId, d.recencia, d.ordem)) Chip(d.nome(pid), pessoa == pid, { pessoa = if (pessoa == pid) null else pid })
                    }
                }
                if (lista.isEmpty()) item("vazio") {
                    if (d.lancamentos.none { it.eventoId == null } && d.eventos.none { it.fechado }) OdVazio(OdIcones.Copiar, "Nada por aqui ainda", "Os gastos lançados e os eventos fechados aparecem aqui.")
                    else OdVazio(OdIcones.Copiar, "Nada encontrado", "Mude a busca, o período ou a pessoa.", acao = "Limpar filtros") { termo = ""; periodo = "tudo"; pessoa = null }
                } else item("total") {
                    Nota(listOfNotNull(if (avulsos.isEmpty()) null else plural(avulsos.size, "lançamento", "lançamentos"), if (eventos.isEmpty()) null else plural(eventos.size, "evento", "eventos"), "${reais(gasto)} em gastos", if (gasto == 0L) null else (if (deQuem == d.euId) "sua parte: " else "parte de ${d.nome(deQuem)}: ") + reais(parte)).joinToString(" · "))
                }
                items(lista.size, key = { i -> when (val b = lista[i]) { is Bloco.Mes -> "m${b.nome}"; is Bloco.DeEvento -> "e${b.e.id}"; is Bloco.Avulsos -> "l${b.ls.first().id}" } }, contentType = { lista[it]::class }) { i ->
                    when (val b = lista[i]) {
                        is Bloco.Mes -> OdTituloSecao(b.nome)
                        is Bloco.DeEvento -> CartaoEvento(d, b.e) { nav.abrir(Tela.Evento(b.e.id)) }
                        is Bloco.Avulsos -> PainelLista {
                            for (l in b.ls) LinhaValor(l.titulo, d.resumo(l), reais(l.total), icone = iconeTipo(l.tipo), etiqueta = etiquetaPendente(l)) { nav.editar(d, l.id) }
                        }
                    }
                }
            }
        }
    }
}
