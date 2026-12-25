package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rachaconta.dados.Dados
import java.util.Calendar

/** Histórico: eventos fechados e lançamentos avulsos, com filtro por pessoa e por período. */
@Composable
fun TelaHistorico(d: Dados, nav: Nav) {
    var pessoa by rememberSaveable { mutableStateOf<Long?>(null) }
    var periodo by rememberSaveable { mutableStateOf("tudo") }
    val inicio = when (periodo) {
        "mes" -> Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
        "3meses" -> Calendar.getInstance().apply { add(Calendar.MONTH, -3) }.timeInMillis
        "ano" -> Calendar.getInstance().apply { add(Calendar.YEAR, -1) }.timeInMillis
        else -> Long.MIN_VALUE
    }
    val eventos = d.eventos.filter { it.fechado && it.data >= inicio }
        .filter { e -> pessoa == null || pessoa in d.participantes[e.id].orEmpty() }
        .sortedByDescending { it.data }
    val avulsos = d.lancamentos.filter { it.eventoId == null && it.dataHora >= inicio }
        .filter { l -> pessoa == null || pessoa in l.pagadores || pessoa in l.participantes }
        .sortedByDescending { it.dataHora }

    OdTelaApp("Histórico", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            OdSegmentado(listOf("mes" to "Este mês", "3meses" to "3 meses", "ano" to "1 ano", "tudo" to "Tudo"), periodo, { periodo = it })
            Chips {
                Chip("Todos", pessoa == null, { pessoa = null })
                for (pe in d.pessoas.sortedWith { a, b -> d.ordem.compare(a.id, b.id) }) Chip(pe.nome, pessoa == pe.id, { pessoa = if (pessoa == pe.id) null else pe.id })
            }
            if (eventos.isEmpty() && avulsos.isEmpty()) OdVazio(OdIcones.Copiar, "Nada neste período", "Mude o período ou a pessoa do filtro.")
            if (eventos.isNotEmpty()) {
                OdTituloSecao("Eventos fechados")
                for (e in eventos) CartaoEvento(d, e) { nav.abrir(Tela.Evento(e.id)) }
            }
            if (avulsos.isNotEmpty()) {
                OdTituloSecao("Lançamentos avulsos")
                PainelLista {
                    for (l in avulsos) LinhaValor(l.titulo, d.resumo(l), reais(l.total), icone = iconeTipo(l.tipo), etiqueta = etiquetaPendente(l)) { nav.editar(d, l.id) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
