package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.rachaconta.dados.MAX_OBSERVACAO
import androidx.compose.ui.platform.LocalFocusManager
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Origem
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdPainel
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.LancamentoCompleto
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.logica.Candidatos
import io.github.andrexagris.rachaconta.logica.Tipo

/**
 * Pagamento ("A pagou R$ X para B") e Dívida ("A deve R$ X a B"), no mesmo estilo do gasto e com menos campos.
 * Por baixo: o pagamento é pago por A e dividido só com B; a dívida é paga por B e dividida só com A.
 * As duas pessoas começam sem escolha.
 */
@Composable
fun FormPagamentoOuDivida(d: Dados, nav: Nav, id: Long?, eventoIdInicial: Long?, divida: Boolean, sugestao: Sugestao? = null) {
    val original = id?.let { d.completos[it] }
    val ol = original?.l
    val pagador = original?.pagadores?.firstOrNull()?.pessoaId
    val participante = original?.participacoes?.firstOrNull()?.pessoaId
    var digitos by rememberSaveable { mutableStateOf((ol?.total ?: sugestao?.centavos)?.toString() ?: "") }
    // primeira = quem pagou (pagamento) ou quem deve (dívida); segunda = para quem
    var primeira by rememberSaveable { mutableStateOf(if (divida) participante else pagador ?: sugestao?.de) }
    var segunda by rememberSaveable { mutableStateOf(if (divida) pagador else participante ?: sugestao?.para) }
    var descricao by rememberSaveable { mutableStateOf(ol?.titulo?.takeIf { divida && it != "Dívida" } ?: "") }
    var dataHora by rememberSaveable { mutableStateOf(ol?.dataHora) }
    var observacao by rememberSaveable { mutableStateOf(ol?.observacao ?: "") }
    var comObservacao by rememberSaveable { mutableStateOf(ol?.observacao != null) }
    var eventoId by rememberSaveable { mutableStateOf(ol?.eventoId ?: eventoIdInicial) }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }
    val focoValor = remember { FocusRequester() }
    val foco = LocalFocusManager.current

    val total = digitosParaCentavos(digitos)
    val evento = eventoId?.let { d.eventoPorId[it] }
    val editavel = evento?.fechado != true
    val noEvento = evento?.let { d.participantes[it.id].orEmpty() }
    // Chips: fora de evento, as pessoas ativas; dentro de um evento, só os participantes dele.
    val candidatos = Candidatos.paraLancamento(d.ativas.map { it.id }, noEvento, listOfNotNull(primeira, segunda).toSet(), d.euId, d.ordem)
    val nomeTipo = if (divida) "dívida" else "pagamento"

    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    // Num lançamento avulso (não aberto de dentro de um evento), dá para levar para um rolê aberto.
    val podeEscolherEvento = eventoIdInicial == null && ol?.eventoId == null && editavel && d.eventosAbertos.isNotEmpty()
    fun escolherEvento(novo: Long?) {
        eventoId = novo
        // Dentro do evento só valem os participantes dele.
        val parts = novo?.let { d.participantes[it].orEmpty() } ?: return
        if (primeira !in parts) primeira = null
        if (segunda !in parts) segunda = null
    }

    fun salvar() {
        if (salvo) return
        val total = digitosParaCentavos(digitos)
        val erro = when {
            total <= 0 -> "Digite o valor."
            primeira == null -> if (divida) "Escolha quem deve." else "Escolha quem pagou."
            segunda == null -> if (divida) "Escolha a quem deve." else "Escolha para quem foi o pagamento."
            primeira == segunda -> "Escolha duas pessoas diferentes."
            else -> null
        }
        if (erro != null) { nav.toasts.mostrar(erro, OdTipoToast.Erro); return }
        salvo = true
        val a = primeira!!; val b = segunda!!
        val (pag, part) = if (divida) b to a else a to b
        nav.vm.salvarLancamento(
            LancamentoCompleto(
                LancamentoEnt(
                    id = ol?.id ?: 0, tipo = if (divida) Tipo.DIVIDA.name else Tipo.PAGAMENTO.name,
                    titulo = if (divida) descricao.trim().ifEmpty { "Dívida" } else "Pagamento",
                    total = total, dataHora = dataHora ?: System.currentTimeMillis(), eventoId = eventoId,
                    observacao = observacao.trim().ifEmpty { null },
                ),
                listOf(PagadorEnt(0, pag, total)), listOf(ParticipacaoEnt(0, part, total)),
            ),
        )
        nav.toasts.mostrar(
            if (divida) "${d.quem(a, true)} deve ${reais(total)} a ${d.quem(b)}." else "${d.quem(a, true)} pagou ${reais(total)} para ${d.quem(b)}.",
        )
        nav.voltar()
    }

    val a = primeira; val b = segunda
    // Os saldos de onde este lançamento entra (sem ele mesmo, ao editar).
    val movs = (if (eventoId == null) d.movGeral else d.movEvento(eventoId!!)).filter { (it.origem as? Origem.DeLancamento)?.id != id || id == null }
    val pares = if (divida || ol != null || total > 0) emptyList() else Saldos.pares(movs, d.ordem)
        .sortedByDescending { it.devedor == d.euId || it.credor == d.euId }
    TelaFormulario(
        when { ol != null -> "Editar $nomeTipo"; divida -> "Nova dívida"; else -> "Novo pagamento" }, nav, if (editavel) ({ salvar() }) else null, habilitado = total > 0,
        resumo = if (total <= 0 || a == null || b == null) null
        else if (divida) "${d.quem(a, true)} deve ${reais(total)} a ${d.quem(b)}." else "${d.quem(a, true)} pagou ${reais(total)} para ${d.quem(b)}. " + comoFica(d, a, b, Saldos.entre(movs, a, b), total),
        preenchido = listOf(descricao, digitos, primeira, segunda, dataHora, eventoId, observacao),
        acoes = { if (ol != null && editavel) OdBotaoIcone(OdIcones.Lixeira, "Apagar $nomeTipo", { confirmarApagar = true }) },
    ) {
            if (!editavel) Nota("Este lançamento é de um evento fechado. Reabra o evento para editar.", OdTema.cores.aviso.texto)
            // Dívida: descrição no topo (teclado normal), Enter passa para o valor. Pagamento: só o valor, já com o teclado numérico.
            if (divida) CampoTexto(descricao, { descricao = it }, "Descrição (opcional)", dica = "Ex.: ingresso do show", focar = ol == null, aoEnter = { focoValor.requestFocus() })
            CampoCentavos(digitos, { digitos = it }, Modifier.fillMaxWidth(), grande = true, focar = ol == null && !divida && sugestao == null, foco = focoValor)
            // Saldos que já existem: um toque preenche o pagamento inteiro.
            if (pares.isNotEmpty()) {
                OdTituloSecao(if (evento != null) "Acertar um saldo do evento" else "Acertar um saldo")
                OdPainel {
                    Column {
                        for (s in pares.take(6)) LinhaValor(
                            "${d.quem(s.devedor, true)} deve a ${d.quem(s.credor)}", null, reais(s.centavos),
                        ) { digitos = s.centavos.toString(); primeira = s.devedor; segunda = s.credor; foco.clearFocus() }
                    }
                }
            }
            AnimatedVisibility(total > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (podeEscolherEvento) EscolhaEvento(d, eventoId, ::escolherEvento)
                    RotuloCampo(if (divida) "Quem deve?" else "Quem pagou?")
                    SeletorPessoas(d, nav, candidatos.toSet(), setOfNotNull(primeira), evento?.id, aoTocar = { pid ->
                        primeira = if (pid == primeira) null else pid
                        if (primeira == segunda) segunda = null
                    })
                    if (primeira != null) {
                        RotuloCampo(if (divida) "A quem?" else "Para quem?")
                        SeletorPessoas(d, nav, candidatos.toSet() - setOfNotNull(primeira), setOfNotNull(segunda), evento?.id, aoTocar = { pid ->
                            segunda = if (pid == segunda) null else pid
                        })
                    }
                    CampoDataHora(dataHora, { dataHora = it })
                    if (comObservacao) CampoTexto(
                        observacao, { observacao = it.take(MAX_OBSERVACAO) }, "Observação", dica = if (divida) "Ex.: paga no mês que vem" else "Ex.: em dinheiro", linhas = 5, focar = observacao.isEmpty(),
                    ) else if (editavel) Chips { Chip("Observação", false, { comObservacao = true }, icone = OdIcones.Somar) }
                    if (evento != null && !podeEscolherEvento) LinhaValor("Evento", evento.nome, null, icone = OdIcones.Estrela)
                }
            }
    }
    if (confirmarApagar && original != null) OdDialogo(
        "Apagar esta $nomeTipo?", "Os saldos são recalculados na hora. Dá para desfazer logo depois.",
        "Apagar", { confirmarApagar = false; apagarComDesfazer(nav, original) }, { confirmarApagar = false },
    )
}

/** O que sobra entre os dois depois de um pagamento de [total], sabendo que [a] devia [devia] a [b] (negativo: o contrário). */
fun comoFica(d: Dados, a: Long, b: Long, devia: Long, total: Long): String {
    val resta = devia - total
    return when {
        resta == 0L -> "Fica tudo acertado entre os dois."
        resta > 0 -> "Ainda ficam faltando ${reais(resta)}."
        else -> "${d.quem(b, true)} passa a dever ${reais(resta)} a ${d.quem(a)}."
    }
}

/**
 * Onde lançar, quando há rolê aberto: conta geral ou um dos eventos. Fica logo depois do valor, porque muda quem aparece
 * para escolher (e lançar no lugar errado passava despercebido no fim do formulário).
 */
@Composable
fun EscolhaEvento(d: Dados, eventoId: Long?, aoEscolher: (Long?) -> Unit) {
    RotuloCampo("Onde lançar?")
    Chips {
        Chip("Conta geral", eventoId == null, { aoEscolher(null) })
        for (e in d.eventosAbertos) Chip(e.nome, eventoId == e.id, { aoEscolher(e.id) })
    }
}
