package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.opendesign.OdMovimento
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdBotaoPasso
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdLinhaOpcao
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.LancamentoCompleto
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.logica.Candidatos
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo

/**
 * Formulário de gasto. Nada vem marcado antes da hora: quem pagou e entre quem dividir começam vazios, e os dois podem
 * ficar em aberto (o gasto fica "ainda não pago" ou com a divisão em aberto e não gera dívida até ser completado).
 * Valor e título primeiro; o resto aparece depois que há um valor.
 */
@Composable
fun FormGasto(d: Dados, nav: Nav, id: Long?, eventoIdInicial: Long?) {
    val original = id?.let { d.completos[it] }
    val ol = original?.l
    var digitos by rememberSaveable { mutableStateOf(ol?.total?.toString() ?: "") }
    var titulo by rememberSaveable { mutableStateOf(ol?.titulo ?: "") }
    val pagadores: SnapshotStateMap<Long, String> = rememberSaveable(saver = salvarMapa) {
        mutableStateMapOf<Long, String>().apply { original?.pagadores?.forEach { put(it.pessoaId, it.centavos.toString()) } }
    }
    var variosPagadores by rememberSaveable { mutableStateOf((original?.pagadores?.size ?: 0) > 1) }
    var modo by rememberSaveable { mutableStateOf(ol?.let { ModoDivisao.valueOf(it.modo) } ?: ModoDivisao.IGUAL) }
    // Valor de cada participante: centavos (Valores) ou peso (Partes); no modo Igual, só a presença conta.
    val entre: SnapshotStateMap<Long, String> = rememberSaveable(saver = salvarMapa) {
        mutableStateMapOf<Long, String>().apply { original?.participacoes?.forEach { put(it.pessoaId, it.valor.toString()) } }
    }
    var dataHora by rememberSaveable { mutableStateOf(ol?.dataHora) }
    var eventoId by rememberSaveable { mutableStateOf(ol?.eventoId ?: eventoIdInicial) }
    var escolherEvento by rememberSaveable { mutableStateOf(false) }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }
    val focoValor = remember { FocusRequester() }

    val total = digitosParaCentavos(digitos)
    val evento = eventoId?.let { d.eventoPorId[it] }
    val editavel = evento?.fechado != true
    val participantesEvento = evento?.let { d.participantes[it.id].orEmpty() }
    // Chips: fora de evento, as pessoas ativas; dentro de um evento, só os participantes dele.
    val candidatos = Candidatos.paraLancamento(d.ativas.map { it.id }, participantesEvento, pagadores.keys + entre.keys, d.euId, d.ordem)

    fun valoresEntre(): Map<Long, Long> = entre.mapValues { (_, v) ->
        when (modo) { ModoDivisao.IGUAL -> 1L; ModoDivisao.VALORES -> digitosParaCentavos(v); ModoDivisao.PARTES -> v.toLongOrNull() ?: 0L }
    }

    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    fun salvar() {
        if (salvo) return
        // Lê tudo do estado atual (não de valores calculados numa composição anterior).
        val total = digitosParaCentavos(digitos)
        val erro = when {
            total <= 0 -> "Digite o valor do gasto."
            titulo.isBlank() -> "Dê um título ao gasto (ex.: Uber, açaí)."
            variosPagadores && pagadores.isNotEmpty() && pagadores.values.sumOf { digitosParaCentavos(it) } != total ->
                "Os valores dos pagadores somam ${reais(pagadores.values.sumOf { digitosParaCentavos(it) })}, e o gasto é de ${reais(total)}."
            variosPagadores && pagadores.values.any { digitosParaCentavos(it) <= 0 } -> "Digite quanto cada pagador pagou, ou desmarque quem não pagou."
            entre.isNotEmpty() && modo == ModoDivisao.VALORES && valoresEntre().values.sum() != total ->
                "Os valores da divisão somam ${reais(valoresEntre().values.sum())}, e o gasto é de ${reais(total)}."
            entre.isNotEmpty() && modo == ModoDivisao.PARTES && valoresEntre().values.sum() <= 0 -> "Dê pelo menos uma parte a alguém."
            else -> null
        }
        if (erro != null) { nav.toasts.mostrar(erro, OdTipoToast.Erro); return }
        salvo = true
        val pags = if (variosPagadores) pagadores.map { (p, v) -> PagadorEnt(0, p, digitosParaCentavos(v)) }
        else pagadores.keys.map { PagadorEnt(0, it, total) }
        val parts = valoresEntre().map { (p, v) -> ParticipacaoEnt(0, p, v) }
        nav.vm.salvarLancamento(
            LancamentoCompleto(
                LancamentoEnt(
                    id = ol?.id ?: 0, tipo = Tipo.GASTO.name, titulo = titulo.trim(), total = total,
                    dataHora = dataHora ?: System.currentTimeMillis(), eventoId = eventoId, modo = modo.name,
                ),
                pags, parts,
            ),
        )
        val aviso = when {
            pags.isEmpty() && parts.isEmpty() -> "Gasto salvo como ainda não pago, com a divisão em aberto."
            pags.isEmpty() -> "Gasto salvo como ainda não pago. Ele gera dívida quando alguém for marcado como pagador."
            parts.isEmpty() -> "Gasto salvo com a divisão em aberto."
            else -> if (ol == null) "Gasto salvo." else "Gasto atualizado."
        }
        nav.toasts.mostrar(aviso, if (pags.isEmpty() || parts.isEmpty()) OdTipoToast.Info else OdTipoToast.Sucesso)
        nav.voltar()
    }

    TelaFormulario(
        if (ol == null) "Novo gasto" else "Editar gasto", nav, if (editavel) ({ salvar() }) else null, habilitado = total > 0,
        resumo = if (total > 0) resumoGasto(d, total, modo, pagadores.keys, entre.size) else null,
        preenchido = listOf(titulo, digitos, pagadores.toSortedMap(), entre.toSortedMap(), modo, dataHora, eventoId),
        acoes = { if (ol != null && editavel) OdBotaoIcone(OdIcones.Lixeira, "Apagar gasto", { confirmarApagar = true }) },
    ) {
            if (!editavel) Nota("Este gasto é de um evento fechado. Reabra o evento para editar.", OdTema.cores.aviso.texto)
            // 1. Título no topo, com o teclado normal já aberto num gasto novo; Enter passa para o valor.
            CampoTexto(titulo, { titulo = it }, "Título", dica = "Ex.: Uber, açaí, mercado", focar = ol == null, aoEnter = { focoValor.requestFocus() })
            // Títulos de sempre, a um toque; o foco vai direto para o valor.
            if (ol == null && total == 0L) {
                val sugestoes = remember(titulo, d) { Selecao.titulos(d.lancamentos, titulo) }
                if (sugestoes.isNotEmpty()) Chips { for (t in sugestoes) Chip(t, false, { titulo = t; focoValor.requestFocus() }) }
            }
            // 2. Valor grande, com o teclado numérico.
            CampoCentavos(digitos, { digitos = it }, Modifier.fillMaxWidth(), grande = true, foco = focoValor)

            AnimatedVisibility(total > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (evento != null && candidatos.isEmpty()) Nota("Este evento ainda não tem participantes. Adicione em Participantes, na tela do evento.", OdTema.cores.aviso.texto)
                    // 3. Quem pagou? Começa sem ninguém: em aberto = ainda não pago.
                    RotuloCampo(
                        "Quem pagou?",
                        if (pagadores.isEmpty()) "Ainda não pago" else null, OdTema.cores.aviso.texto,
                    )
                    SeletorPessoas(
                        d, nav, candidatos.toSet(), pagadores.keys.toSet(), evento?.id,
                        aoTocar = { pid ->
                            if (pid in pagadores) pagadores.remove(pid)
                            else { if (!variosPagadores) pagadores.clear(); pagadores[pid] = "" }
                        },
                        depois = {
                            if (!variosPagadores) Chip("+ outro pagador", false, { variosPagadores = true })
                            else Chip("Um só pagador", false, {
                                variosPagadores = false
                                val primeiro = pagadores.keys.firstOrNull(); pagadores.clear(); if (primeiro != null) pagadores[primeiro] = ""
                            })
                        },
                    )
                    if (variosPagadores && pagadores.isNotEmpty()) {
                        val soma = pagadores.values.sumOf { digitosParaCentavos(it) }
                        for (pid in pagadores.keys.sortedWith(d.ordem)) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.nome(pid), style = OdTema.tipografia.ui, modifier = Modifier.weight(1f))
                            CampoCentavos(pagadores[pid] ?: "", { pagadores[pid] = it })
                        }
                        FaltaOuSobra(total, soma, completarValores(d, total, pagadores))
                    }

                    // 4. Dividir entre: começa sem ninguém; "Todos" marca todos de uma vez.
                    RotuloCampo("Dividir entre", if (entre.isEmpty()) "Divisão em aberto" else "${entre.size} pessoa${if (entre.size > 1) "s" else ""}", if (entre.isEmpty()) OdTema.cores.aviso.texto else OdTema.cores.texto2)
                    SeletorPessoas(
                        d, nav, candidatos.toSet(), entre.keys.toSet(), evento?.id,
                        aoTocar = { pid -> if (pid in entre) entre.remove(pid) else entre[pid] = valorInicial(modo) },
                        antes = {
                            // "Todos" só quando faz sentido marcar todo mundo: no evento, ou com poucas pessoas.
                            val todos = candidatos
                            // O mesmo grupo do último gasto, com um toque.
                            if (entre.isEmpty()) Selecao.ultimoGrupo(d.lancamentos, eventoId, candidatos)?.takeIf { it.id != id && it.participantes.size < todos.size }?.let { u ->
                                Chip("Mesmos de ${u.titulo}", false, { u.participantes.keys.forEach { entre[it] = valorInicial(modo) } })
                            }
                            if (todos.size > 1 && (evento != null || todos.size <= Selecao.TAMANHO_FAIXA))
                                Chip(if (evento != null) "Todos do evento" else "Todos", todos.all { it in entre }, {
                                    if (todos.all { it in entre }) entre.clear() else todos.forEach { if (it !in entre) entre[it] = valorInicial(modo) }
                                })
                        },
                    )

                    if (entre.isNotEmpty()) {
                        // 5. Modo.
                        OdSegmentado(
                            listOf(ModoDivisao.IGUAL to "Igual", ModoDivisao.VALORES to "Valores", ModoDivisao.PARTES to "Partes"), modo,
                            { novo -> modo = novo; entre.keys.toList().forEach { entre[it] = valorInicial(novo) } },
                        )
                        // 6. Prévia ao vivo da parte de cada um.
                        Previa(d, total, modo, entre) { valoresEntre() }
                    }

                    // 7. Data e hora.
                    CampoDataHora(dataHora, { dataHora = it })
                    if (evento != null) LinhaValor("Evento", evento.nome, null, icone = OdIcones.Estrela,
                        aoTocar = if (eventoIdInicial == null && editavel && ol?.eventoId == null) ({ escolherEvento = true }) else null)
                    else if (d.eventosAbertos.isNotEmpty()) LinhaValor("Evento", "Nenhum: vai direto para a conta geral", null, icone = OdIcones.Estrela) { escolherEvento = true }
                }
            }
    }

    if (escolherEvento) MenuFlutuante({ escolherEvento = false }, titulo = "Lançar em qual evento?") {
        OdLinhaOpcao("Nenhum (conta geral)", eventoId == null, { eventoId = null; escolherEvento = false })
        for (e in d.eventosAbertos) OdLinhaOpcao(e.nome, eventoId == e.id, {
            eventoId = e.id
            // Dentro do evento só valem os participantes dele.
            val parts = d.participantes[e.id].orEmpty()
            pagadores.keys.filter { it !in parts }.forEach { pagadores.remove(it) }
            entre.keys.filter { it !in parts }.forEach { entre.remove(it) }
            escolherEvento = false
        })
    }
    if (confirmarApagar && original != null) OdDialogo(
        "Apagar o gasto \"${original.l.titulo}\"?", "Os saldos são recalculados na hora. Dá para desfazer logo depois.",
        "Apagar", { confirmarApagar = false; apagarComDesfazer(nav, original) }, { confirmarApagar = false },
    )
}

/** A linha acima do Salvar: o que este gasto vai virar. */
private fun resumoGasto(d: Dados, total: Long, modo: ModoDivisao, pagadores: Set<Long>, entre: Int): String {
    val quem = when (pagadores.size) { 0 -> ""; 1 -> "${d.quem(pagadores.first(), true)} pagou"; else -> "${pagadores.size} pessoas pagaram" }
    return when {
        pagadores.isEmpty() && entre == 0 -> "Ainda não pago e sem divisão: não gera dívida por enquanto."
        pagadores.isEmpty() -> "Ainda não pago: não gera dívida até marcar quem pagou."
        entre == 0 -> "$quem, sem divisão: não gera dívida até marcar entre quem."
        modo == ModoDivisao.IGUAL && entre > 1 -> "$quem ${reais(total)}: ${if (total % entre == 0L) "" else "cerca de "}${reais(total / entre)} para cada um."
        else -> "$quem ${reais(total)}, dividido entre ${plural(entre, "pessoa", "pessoas")}."
    }
}

private fun valorInicial(modo: ModoDivisao) = when (modo) { ModoDivisao.PARTES -> "1"; else -> "" }

/** Apaga o lançamento e mostra "Desfazer" no aviso. */
fun apagarComDesfazer(nav: Nav, c: LancamentoCompleto) {
    nav.vm.apagarLancamento(c.l.id)
    nav.voltar()
    val nome = when (c.l.tipo) { "PAGAMENTO" -> "Pagamento"; "DIVIDA" -> "Dívida"; else -> "Gasto" }
    nav.toasts.mostrar("$nome apagado.", OdTipoToast.Info, acao = "Desfazer", aoAgir = { nav.vm.salvarLancamento(c) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
}

/** Ação "dividir o que falta" entre quem está em branco, ou null se não há o que completar. */
private fun completarValores(d: Dados, total: Long, valores: SnapshotStateMap<Long, String>): (() -> Unit)? {
    val v = valores.mapValues { digitosParaCentavos(it.value) }
    if (v.values.none { it == 0L } || v.values.sum() >= total) return null
    return { Divisao.completar(total, v, d.ordem).forEach { (p, c) -> if (c > 0) valores[p] = c.toString() } }
}

@Composable
fun FaltaOuSobra(total: Long, soma: Long, completar: (() -> Unit)? = null) {
    val dif = total - soma
    if (completar != null) OdBotao("Dividir os ${reais(dif)} que faltam", completar, Modifier.fillMaxWidth())
    else Nota(
        when {
            dif > 0 -> "Falta ${reais(dif)} para chegar ao total."
            dif < 0 -> "Passou ${reais(-dif)} do total."
            else -> "Fecha com o total."
        },
        if (dif == 0L) OdTema.cores.sucesso.texto else OdTema.cores.aviso.texto,
    )
}

@Composable
private fun Previa(d: Dados, total: Long, modo: ModoDivisao, entre: SnapshotStateMap<Long, String>, valores: () -> Map<Long, Long>) {
    val v = valores()
    val partes = Divisao.partes(total, modo, v, d.ordem)
    val resto = Divisao.quemFicaComOResto(total, modo, v, d.ordem)
    OdPainel(titulo = "Parte de cada um") {
        for (pid in entre.keys.sortedWith(d.ordem)) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Column(Modifier.weight(1f)) {
                Text(d.nome(pid), style = OdTema.tipografia.ui)
                if (pid == resto) Nota("fica com o centavo que sobra")
            }
            when (modo) {
                ModoDivisao.VALORES -> CampoCentavos(entre[pid] ?: "", { entre[pid] = it })
                ModoDivisao.PARTES -> {
                    val peso = entre[pid]?.toLongOrNull() ?: 0
                    OdBotaoPasso(OdIcones.Subtrair, "Menos uma parte para ${d.nome(pid)}", { if (peso > 0) entre[pid] = (peso - 1).toString() }, habilitado = peso > 0)
                    Text("$peso×", style = OdTema.tipografia.uiMedio, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                    OdBotaoPasso(OdIcones.Somar, "Mais uma parte para ${d.nome(pid)}", { entre[pid] = (peso + 1).toString() })
                    Spacer(Modifier.width(8.dp))
                    Text(reais(partes[pid] ?: 0), style = OdTema.tipografia.uiMedio.copy(fontWeight = FontWeight.SemiBold))
                }
                ModoDivisao.IGUAL -> Text(reais(partes[pid] ?: 0), style = OdTema.tipografia.uiMedio.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        if (modo == ModoDivisao.VALORES) FaltaOuSobra(total, v.values.sum(), completarValores(d, total, entre))
    }
}

/** Ignora toques (usado em formulários de evento fechado). */
@Composable
fun Modifier.somenteLeitura(ativo: Boolean): Modifier = if (ativo) this.odClicavel({}, habilitado = false) else this
