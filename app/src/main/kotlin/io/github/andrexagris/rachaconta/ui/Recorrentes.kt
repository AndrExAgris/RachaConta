package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdMovimento
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.LancamentoCompleto
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.dados.RecorrenciaCompleta
import io.github.andrexagris.rachaconta.dados.RecorrenciaEnt
import io.github.andrexagris.rachaconta.dados.diaDe
import io.github.andrexagris.rachaconta.dados.repeticao
import io.github.andrexagris.rachaconta.logica.Intervalo
import io.github.andrexagris.rachaconta.logica.Repeticao
import io.github.andrexagris.rachaconta.logica.Tipo
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Quantos gastos atrasados uma recorrência nova pode lançar de uma vez: mais que isso, a data deve estar errada. */
const val MAX_ATRASADOS = 60

/** O que o formulário guarda sobre a repetição. [fim]: dia desde 1970. */
data class Repete(val intervalo: Intervalo, val cada: Int, val fim: Long?)

val SalvarRepete: Saver<Repete?, Any> = listSaver(
    save = { x -> if (x == null) listOf("") else listOf(x.intervalo.name, x.cada.toString(), x.fim?.toString() ?: "") },
    restore = { l -> if (l.size < 3) null else Repete(Intervalo.valueOf(l[0]), l[1].toInt(), l[2].toLongOrNull()) },
)

/** Dia desde 1970 como dd/mm/aaaa. */
fun diaCurto(dia: Long): String = LocalDate.ofEpochDay(dia).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
private fun meioDia(dia: Long): Long = LocalDate.ofEpochDay(dia).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** "Todo mês · próximo em 10/01/2027 · até 10/12/2027". */
fun RecorrenciaEnt.descricao(): String {
    val r = repeticao(); val proxima = r.proxima(feitas)
    return listOfNotNull(
        Repeticao.descrever(r.intervalo, cada),
        when { proxima == null -> "terminou"; pausada -> "em pausa"; else -> "próximo em ${diaCurto(proxima.toEpochDay())}" },
        fim?.takeIf { proxima != null }?.let { "até ${diaCurto(it)}" },
    ).joinToString(" · ")
}

/** O modelo da recorrência como um gasto na data do próximo período, para o formulário preencher os campos. */
fun RecorrenciaCompleta.comoLancamento() = LancamentoCompleto(
    LancamentoEnt(tipo = Tipo.GASTO.name, titulo = r.titulo, total = r.total, dataHora = meioDia(r.repeticao().data(r.feitas).toEpochDay()), modo = r.modo, observacao = r.observacao, foto = r.foto),
    pessoas.filter { it.pago != null }.map { PagadorEnt(0, it.pessoaId, it.pago!!) },
    pessoas.filter { it.valor != null }.map { ParticipacaoEnt(0, it.pessoaId, it.valor!!) },
)

/** A linha acima do Salvar quando o gasto se repete. */
fun resumoRepete(x: Repete, dia: Long, existente: Boolean, antes: RecorrenciaEnt?): String {
    val r = Repeticao(x.intervalo, x.cada, LocalDate.ofEpochDay(dia), x.fim?.let { LocalDate.ofEpochDay(it) })
    val texto = Repeticao.descrever(x.intervalo, x.cada)
    if (antes?.pausada == true) return "$texto, em pausa: não lança até você retomar."
    val agora = r.devidas(if (existente && antes == null) 1 else 0, LocalDate.now(), MAX_ATRASADOS + 1).size
    val depois = generateSequence(0) { it + 1 }.take(MAX_ATRASADOS + 3).map { r.data(it) }.firstOrNull { it > LocalDate.now() }
    return texto + ". " + when {
        agora == 0 -> ""
        agora == 1 -> "Lança 1 gasto agora. "
        else -> "Lança os $agora gastos que já venceram. "
    } + when { depois == null -> ""; r.fim != null && depois > r.fim -> "Não lança mais depois disso."; else -> "O próximo entra em ${diaCurto(depois.toEpochDay())}." }
}

/** Intervalo e fim da repetição. Os intervalos comuns ficam a um toque; "Outro" abre o contador. */
@Composable
fun CampoRepetir(x: Repete, aoMudar: (Repete?) -> Unit, podeParar: Boolean) {
    val comum = x.cada == 1 && x.intervalo != Intervalo.DIA
    var outro by rememberSaveable { mutableStateOf(!comum) }
    val lugar = remember { BringIntoViewRequester() }
    // As opções abrem embaixo do botão tocado: rola até elas.
    LaunchedEffect(outro) { delay(80); lugar.bringIntoView() }
    Column(Modifier.bringIntoViewRequester(lugar), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RotuloCampo("Repetir")
        Chips {
            if (podeParar) Chip("Não repete", false, { aoMudar(null) })
            for ((i, t) in listOf(Intervalo.SEMANA to "Toda semana", Intervalo.MES to "Todo mês", Intervalo.ANO to "Todo ano"))
                Chip(t, !outro && x.intervalo == i, { outro = false; aoMudar(x.copy(intervalo = i, cada = 1)) })
            Chip("Outro", outro, { outro = true })
        }
        if (outro) {
            OdLinhaContador("A cada", x.cada, { aoMudar(x.copy(cada = it)) }, min = 1, max = 99)
            Chips {
                for ((i, t) in listOf(Intervalo.DIA to "Dias", Intervalo.SEMANA to "Semanas", Intervalo.MES to "Meses", Intervalo.ANO to "Anos")) Chip(t, x.intervalo == i, { aoMudar(x.copy(intervalo = i)) })
            }
        }
        CampoDataHora(x.fim?.let { meioDia(it) }, { aoMudar(x.copy(fim = it?.let(::diaDe))) }, comHora = false, rotuloVazio = "Sem fim", titulo = "Termina em")
    }
}

/** Gastos recorrentes: pausar e retomar na própria lista; tocar abre para editar ou apagar. */
@Composable
fun TelaRecorrentes(d: Dados, nav: Nav) {
    OdTelaApp("Gastos recorrentes", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            val lista = d.recorrencias.values.sortedWith(compareBy({ it.r.repeticao().proxima(it.r.feitas) == null }, { it.r.pausada }, { it.r.repeticao().data(it.r.feitas) }))
            if (lista.isEmpty()) OdVazio(
                OdIcones.Refazer, "Nenhum gasto recorrente", "Para criar um, lance um gasto e toque em Repetir. Aluguel, internet e assinaturas entram sozinhos na data.",
                acao = "Novo gasto",
            ) { nav.abrir(Tela.FormGasto(null, null)) }
            else OdAjuda("Eles entram na conta geral quando você abre o app na data ou depois dela.")
            for (c in lista) PainelLista {
                LinhaValor(c.r.titulo, c.r.descricao(), reais(c.r.total), icone = OdIcones.Refazer) { nav.abrir(Tela.FormRecorrencia(c.r.id)) }
                if (c.r.repeticao().proxima(c.r.feitas) != null) OdLinhaInterruptor("Em pausa", c.r.pausada, { pausar ->
                    if (pausar) nav.vm.pausarRecorrencia(c) else nav.vm.retomarRecorrencia(c)
                    nav.toasts.mostrar(if (pausar) "${c.r.titulo} em pausa." else "${c.r.titulo} volta a ser lançado. O que passou na pausa não entra.")
                })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

fun apagarRecorrencia(nav: Nav, c: RecorrenciaCompleta) {
    nav.vm.apagarRecorrencia(c.r.id)
    nav.voltarDe(Tela.FormRecorrencia(c.r.id))
    nav.toasts.mostrar("${c.r.titulo} não se repete mais.", OdTipoToast.Info, acao = "Desfazer", aoAgir = { nav.vm.restaurarRecorrencia(c) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
}
