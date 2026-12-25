package io.github.andrexagris.rachaconta.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaOpcao
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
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
fun FormPagamentoOuDivida(d: Dados, nav: Nav, id: Long?, eventoIdInicial: Long?, divida: Boolean) {
    val original = id?.let { d.completos[it] }
    val ol = original?.l
    val pagador = original?.pagadores?.firstOrNull()?.pessoaId
    val participante = original?.participacoes?.firstOrNull()?.pessoaId
    var digitos by rememberSaveable { mutableStateOf(ol?.total?.toString() ?: "") }
    // primeira = quem pagou (pagamento) ou quem deve (dívida); segunda = para quem
    var primeira by rememberSaveable { mutableStateOf(if (divida) participante else pagador) }
    var segunda by rememberSaveable { mutableStateOf(if (divida) pagador else participante) }
    var descricao by rememberSaveable { mutableStateOf(ol?.titulo?.takeIf { divida && it != "Dívida" } ?: "") }
    var dataHora by rememberSaveable { mutableStateOf(ol?.dataHora) }
    var eventoId by rememberSaveable { mutableStateOf(ol?.eventoId ?: eventoIdInicial) }
    var escolherEvento by rememberSaveable { mutableStateOf(false) }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }
    val focoValor = remember { FocusRequester() }

    val total = digitosParaCentavos(digitos)
    val evento = eventoId?.let { d.eventoPorId[it] }
    val editavel = evento?.fechado != true
    val noEvento = evento?.let { d.participantes[it.id].orEmpty() }
    // Chips: fora de evento, as pessoas ativas; dentro de um evento, só os participantes dele.
    val candidatos = Candidatos.paraLancamento(d.ativas.map { it.id }, noEvento, listOfNotNull(primeira, segunda).toSet(), d.euId, d.ordem)
    val nomeTipo = if (divida) "dívida" else "pagamento"

    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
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
                ),
                listOf(PagadorEnt(0, pag, total)), listOf(ParticipacaoEnt(0, part, total)),
            ),
        )
        nav.toasts.mostrar(
            if (divida) "${d.quem(a, true)} deve ${reais(total)} a ${d.quem(b)}." else "${d.quem(a, true)} pagou ${reais(total)} para ${d.quem(b)}.",
        )
        nav.voltar()
    }

    OdTelaApp(
        when { ol != null -> "Editar $nomeTipo"; divida -> "Nova dívida"; else -> "Novo pagamento" }, aoVoltar = { nav.voltar() }, toasts = nav.toasts,
        acoes = { if (ol != null && editavel) OdBotaoIcone(OdIcones.Lixeira, "Apagar $nomeTipo", { confirmarApagar = true }) },
    ) { p ->
        OdColuna(p) {
            if (!editavel) Nota("Este lançamento é de um evento fechado. Reabra o evento para editar.", OdTema.cores.aviso.texto)
            // Dívida: descrição no topo (teclado normal), Enter passa para o valor. Pagamento: só o valor, já com o teclado numérico.
            if (divida) CampoTexto(descricao, { descricao = it }, "Descrição (opcional)", dica = "Ex.: ingresso do show", focar = ol == null, aoEnter = { focoValor.requestFocus() })
            CampoCentavos(digitos, { digitos = it }, Modifier.fillMaxWidth(), grande = true, focar = ol == null && !divida, foco = focoValor)
            AnimatedVisibility(total > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    if (primeira != null && segunda != null) Nota(
                        if (divida) "${d.quem(primeira!!, true)} deve ${reais(total)} a ${d.quem(segunda!!)}."
                        else "${d.quem(primeira!!, true)} pagou ${reais(total)} para ${d.quem(segunda!!)}. Isso abate o que ${d.quem(primeira!!)} deve a ${d.quem(segunda!!)}.",
                    )
                    CampoDataHora(dataHora, { dataHora = it })
                    if (evento != null) LinhaValor("Evento", evento.nome, null, icone = OdIcones.Estrela)
                    else if (d.eventosAbertos.isNotEmpty()) LinhaValor("Evento", "Nenhum: vai direto para a conta geral", null, icone = OdIcones.Estrela) { escolherEvento = true }
                }
            }
            if (editavel) OdBotao("Salvar", { salvar() }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, habilitado = total > 0)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (escolherEvento) MenuFlutuante({ escolherEvento = false }, titulo = "Lançar em qual evento?") {
        OdLinhaOpcao("Nenhum (conta geral)", eventoId == null, { eventoId = null; escolherEvento = false })
        for (e in d.eventosAbertos) OdLinhaOpcao(e.nome, eventoId == e.id, {
            eventoId = e.id
            val parts = d.participantes[e.id].orEmpty()
            if (primeira !in parts) primeira = null
            if (segunda !in parts) segunda = null
            escolherEvento = false
        })
    }
    if (confirmarApagar && original != null) OdDialogo(
        "Apagar esta $nomeTipo?", "Os saldos são recalculados na hora. Dá para desfazer logo depois.",
        "Apagar", { confirmarApagar = false; apagarComDesfazer(nav, original) }, { confirmarApagar = false },
    )
}
