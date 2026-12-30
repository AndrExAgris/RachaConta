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
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.LancamentoCompleto
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.MAX_OBSERVACAO
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.RecorrenciaCompleta
import io.github.andrexagris.rachaconta.dados.RecorrenciaEnt
import io.github.andrexagris.rachaconta.dados.RecorrenciaPessoaEnt
import io.github.andrexagris.rachaconta.dados.diaDe
import io.github.andrexagris.rachaconta.dados.minutoDe
import io.github.andrexagris.rachaconta.dados.repeticao
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.logica.Candidatos
import io.github.andrexagris.rachaconta.logica.Divisao
import io.github.andrexagris.rachaconta.logica.Intervalo
import io.github.andrexagris.rachaconta.logica.ModoDivisao
import io.github.andrexagris.rachaconta.logica.Repeticao
import io.github.andrexagris.rachaconta.logica.Rodizio
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo
import java.time.LocalDate

/**
 * Formulário de gasto. Nada vem marcado antes da hora: quem pagou e entre quem dividir começam vazios, e os dois podem
 * ficar em aberto (o gasto fica "ainda não pago" ou com a divisão em aberto e não gera dívida até ser completado).
 * Valor e título primeiro; o resto aparece depois que há um valor.
 *
 * Com [recorrenciaId], edita o modelo de um gasto recorrente: vale para os próximos lançamentos, e a data é a do próximo.
 */
@Composable
fun FormGasto(d: Dados, nav: Nav, id: Long?, eventoIdInicial: Long?, recorrenciaId: Long? = null) {
    val rec = recorrenciaId?.let { d.recorrencias[it] ?: run { SairDaTela(nav, Tela.FormRecorrencia(it)); return } }
    val original = if (rec != null) rec.comoLancamento() else id?.let { d.completos[it] }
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
    var observacao by rememberSaveable { mutableStateOf(ol?.observacao ?: "") }
    var comObservacao by rememberSaveable { mutableStateOf(ol?.observacao != null) }
    var foto by rememberSaveable { mutableStateOf(ol?.foto) }
    // Endereço da imagem escolhida que ainda está sendo comprimida: guardado, para continuar se a tela girar no meio.
    var fotoChegando by rememberSaveable { mutableStateOf<String?>(null) }
    var escolherFoto by rememberSaveable { mutableStateOf(false) }
    var repete by rememberSaveable(stateSaver = SalvarRepete) { mutableStateOf(rec?.r?.let { Repete(Intervalo.valueOf(it.intervalo), it.cada, it.fim) }) }
    // Divisão por valores: quem recebeu um centavo a mais em "Dividir o que falta", e com que valor ficou.
    val comCentavo: SnapshotStateMap<Long, String> = rememberSaveable(saver = salvarMapa) {
        mutableStateMapOf<Long, String>().apply { if (ol?.modo == ModoDivisao.VALORES.name) original.participacoes.filter { it.sobra > 0 }.forEach { put(it.pessoaId, it.valor.toString()) } }
    }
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

    // Refazer a fila percorre todos os gastos: só quando os dados ou as pessoas mudam, não a cada letra digitada.
    val filas = remember(d, id) { HashMap<Set<Long>, List<Long>>() }
    fun fila(dados: Dados, quem: Set<Long>): List<Long> =
        if (dados === d) filas.getOrPut(quem.toSet()) { Rodizio.fila(d.lancamentos, quem, d.ordem, menos = id) } else Rodizio.fila(dados.lancamentos, quem, dados.ordem, menos = id)

    /** Quem fica com os centavos que sobram: o que já estava gravado, se a divisão não mudou; senão, quem está na vez. */
    fun sobras(dados: Dados, total: Long, partes: Map<Long, Long>): Map<Long, Long> {
        if (modo == ModoDivisao.VALORES) return partes.filter { (p, v) -> v > 0 && comCentavo[p] == v.toString() }.mapValues { 1L }
        val mesma = rec == null && ol != null && ol.total == total && ol.modo == modo.name && original.participacoes.associate { it.pessoaId to if (modo == ModoDivisao.IGUAL) 1L else it.valor } == partes
        return if (mesma) Divisao.sobras(total, modo, partes, dados.ordem, original.participacoes.associate { it.pessoaId to it.sobra })
        else Divisao.distribuirSobra(total, modo, partes, fila(dados, partes.keys))
    }

    /** Se este gasto se repete, a recorrência a gravar; ou a mensagem do que está errado nela. */
    fun recorrencia(x: Repete, total: Long): Pair<RecorrenciaEnt?, String?> {
        val quando = dataHora ?: System.currentTimeMillis(); val dia = diaDe(quando)
        val base = RecorrenciaEnt(
            id = rec?.r?.id ?: 0, titulo = titulo.trim(), total = total, modo = modo.name, observacao = observacao.trim().ifEmpty { null },
            intervalo = x.intervalo.name, cada = x.cada, inicio = dia, minuto = minutoDe(quando), fim = x.fim, foto = foto,
        )
        val antes = rec?.r
        val r = when {
            // As datas não mudaram: continua contando do mesmo início (um gasto do dia 31 não vira do dia 28).
            antes != null && antes.intervalo == base.intervalo && antes.cada == base.cada && diaDe(ol!!.dataHora) == dia ->
                base.copy(inicio = antes.inicio, minuto = antes.minuto, feitas = antes.feitas, ultimo = antes.ultimo, pausada = antes.pausada)
            antes != null -> base.copy(ultimo = antes.ultimo, minuto = antes.minuto, pausada = antes.pausada)
            // O gasto que já existe é o primeiro período.
            ol != null -> base.copy(feitas = 1, ultimo = dia, foto = null)
            else -> base
        }
        val atrasados = r.repeticao().devidas(r.feitas, LocalDate.now()).size
        val erro = when {
            r.feitas == 0 && r.ultimo != null && (dia <= r.ultimo || Repeticao.mesmoPeriodo(x.intervalo, LocalDate.ofEpochDay(r.ultimo), LocalDate.ofEpochDay(dia))) ->
                "O gasto de ${diaCurto(r.ultimo)} já foi lançado nesse período. Escolha uma data mais adiante."
            x.fim != null && x.fim < dia -> "A data em que termina é antes da data do gasto."
            !r.pausada && atrasados > MAX_ATRASADOS -> "Com essa data, seriam lançados $atrasados gastos de uma vez. Escolha uma data mais perto de hoje."
            else -> null
        }
        return r to erro
    }
    val podeRepetir = rec != null || (eventoId == null && ol?.recorrenciaId == null)

    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    // Num lançamento avulso (não aberto de dentro de um evento), dá para levar para um rolê aberto.
    val podeEscolherEvento = eventoIdInicial == null && ol?.eventoId == null && editavel && d.eventosAbertos.isNotEmpty()
    fun escolherEvento(novo: Long?) {
        eventoId = novo
        // Dentro do evento só valem os participantes dele.
        val parts = novo?.let { d.participantes[it].orEmpty() } ?: return
        pagadores.keys.filter { it !in parts }.forEach { pagadores.remove(it) }
        entre.keys.filter { it !in parts }.forEach { entre.remove(it) }
    }

    fun salvar() {
        if (salvo) return
        if (fotoChegando != null) { nav.toasts.mostrar("Espere a foto terminar de carregar.", OdTipoToast.Info); return }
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
        val (nova, erroRepete) = repete?.takeIf { podeRepetir }?.let { recorrencia(it, total) } ?: (null to null)
        (erro ?: erroRepete)?.let { nav.toasts.mostrar(it, OdTipoToast.Erro); return }
        salvo = true
        val pags = if (variosPagadores) pagadores.map { (p, v) -> PagadorEnt(0, p, digitosParaCentavos(v)) }
        else pagadores.keys.map { PagadorEnt(0, it, total) }
        val partes = valoresEntre()
        val sobra = sobras(nav.vm.dados.value ?: d, total, partes)
        val parts = partes.map { (p, v) -> ParticipacaoEnt(0, p, v, sobra[p] ?: 0L) }
        val gasto = LancamentoCompleto(
            // Copia do original o que a tela não mostra (a recorrência que o lançou).
            (ol ?: LancamentoEnt(tipo = Tipo.GASTO.name, titulo = "", total = 0, dataHora = 0)).copy(
                titulo = titulo.trim(), total = total, dataHora = dataHora ?: System.currentTimeMillis(), eventoId = eventoId, modo = modo.name,
                observacao = observacao.trim().ifEmpty { null }, foto = foto,
            ),
            pags, parts,
        )
        if (nova != null) {
            val quem = (pags.map { it.pessoaId } + partes.keys).distinct().map { p -> RecorrenciaPessoaEnt(0, p, pags.firstOrNull { it.pessoaId == p }?.centavos, partes[p]) }
            nav.vm.salvarRecorrencia(RecorrenciaCompleta(nova, quem), primeiro = if (rec == null && ol != null) gasto else null)
            val proxima = nova.repeticao().proxima(nova.feitas)
            when {
                rec != null -> nav.toasts.mostrar("Gasto recorrente atualizado.")
                ol != null -> nav.toasts.mostrar("Gasto atualizado. ${Repeticao.descrever(repete!!.intervalo, repete!!.cada)}, ele entra de novo.")
                // Se a data já chegou, quem avisa é o próprio lançamento.
                proxima != null && proxima > LocalDate.now() -> nav.toasts.mostrar("Gasto recorrente salvo. O primeiro entra em ${diaCurto(proxima.toEpochDay())}.")
            }
            nav.voltar()
            return
        }
        nav.vm.salvarLancamento(gasto)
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
        when { rec != null -> "Gasto recorrente"; ol == null -> "Novo gasto"; else -> "Editar gasto" }, nav, if (editavel) ({ salvar() }) else null, habilitado = total > 0 && fotoChegando == null,
        resumo = when {
            fotoChegando != null -> "Preparando a foto…"
            total <= 0 -> null
            podeRepetir && repete != null -> resumoRepete(repete!!, diaDe(dataHora ?: System.currentTimeMillis()), existente = ol != null, rec?.r)
            else -> resumoGasto(d, total, modo, pagadores.keys, entre.size)
        },
        preenchido = listOf(titulo, digitos, pagadores.toSortedMap(), entre.toSortedMap(), modo, dataHora, eventoId, observacao, foto, fotoChegando, repete),
        acoes = { if (ol != null && editavel) OdBotaoIcone(OdIcones.Lixeira, if (rec != null) "Apagar gasto recorrente" else "Apagar gasto", { confirmarApagar = true }) },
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
                    if (podeEscolherEvento) EscolhaEvento(d, eventoId, ::escolherEvento)
                    if (evento != null && candidatos.isEmpty()) Nota("Este evento ainda não tem participantes. Adicione em Participantes, na tela do evento.", OdTema.cores.aviso.texto)
                    // O caso mais comum num toque só; continua sendo uma escolha, nada vem marcado.
                    if (ol == null && rec == null && pagadores.isEmpty() && entre.isEmpty() && d.euId in candidatos && candidatos.size > 1) Chips {
                        fun euPaguei(quem: Collection<Long>) { pagadores[d.euId] = ""; quem.forEach { entre[it] = valorInicial(modo) } }
                        Selecao.ultimoGrupo(d.lancamentos, eventoId, candidatos)?.takeIf { it.participantes.size < candidatos.size }?.let { u ->
                            Chip("Eu paguei, mesmos de ${u.titulo}", false, { euPaguei(u.participantes.keys) })
                        }
                        if (evento != null || candidatos.size <= Selecao.TAMANHO_FAIXA) Chip("Eu paguei, para todos", false, { euPaguei(candidatos) })
                    }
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
                        FaltaOuSobra(total, soma, completarValores(total, pagadores, pagadores.keys.sortedWith(d.ordem)))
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
                        val valores = valoresEntre()
                        Previa(
                            d, total, modo, entre, valores, sobras(d, total, valores),
                            completarValores(total, entre, fila(d, entre.keys)) { extra -> comCentavo.clear(); extra.forEach { comCentavo[it] = entre.getValue(it) } },
                        )
                    }

                    // 7. Data e hora.
                    CampoDataHora(
                        dataHora, { dataHora = it }, comHora = rec == null, podeLimpar = rec == null,
                        titulo = if (rec != null) "Próximo lançamento" else "Data e hora",
                    )
                    if (evento != null && !podeEscolherEvento) LinhaValor("Evento", evento.nome, null, icone = OdIcones.Estrela)

                    // 8. O que é opcional: cada um só ocupa espaço depois de um toque.
                    if (comObservacao) CampoTexto(
                        observacao, { observacao = it.take(MAX_OBSERVACAO) }, "Observação", dica = "Ex.: faltou a gorjeta", linhas = 5, focar = observacao.isEmpty(),
                    )
                    foto?.let { f -> FotoDoGasto(nav, f, aoTrocar = { escolherFoto = true }, aoTirar = { foto = null }, editavel) }
                    if (podeRepetir) repete?.let { x -> CampoRepetir(x, { repete = it }, podeParar = rec == null) }
                    ol?.recorrenciaId?.let { d.recorrencias[it] }?.let { c ->
                        LinhaValor("Gasto recorrente", c.r.descricao(), null, icone = OdIcones.Refazer) { nav.abrir(Tela.FormRecorrencia(c.r.id)) }
                    }
                    if (editavel && (!comObservacao || (foto == null && rec == null) || (repete == null && podeRepetir))) Chips {
                        if (!comObservacao) Chip("Observação", false, { comObservacao = true }, icone = OdIcones.Somar)
                        if (foto == null && rec == null) Chip(if (fotoChegando != null) "Preparando a foto…" else "Foto", false, { if (fotoChegando == null) escolherFoto = true }, icone = OdIcones.Somar)
                        if (repete == null && podeRepetir) Chip("Repetir", false, { repete = Repete(Intervalo.MES, 1, null) }, icone = OdIcones.Somar)
                    }
                }
            }
    }
    EscolherFoto(nav, aberto = escolherFoto, aoFechar = { escolherFoto = false }, chegando = fotoChegando, aoChegar = { fotoChegando = it }, aoPronta = { foto = it ?: foto; fotoChegando = null })

    if (confirmarApagar && rec != null) OdDialogo(
        "Apagar \"${rec.r.titulo}\"?", "Ele para de ser lançado. Os gastos que já entraram continuam.",
        "Apagar", { confirmarApagar = false; apagarRecorrencia(nav, rec) }, { confirmarApagar = false },
    ) else if (confirmarApagar && original != null) OdDialogo(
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

/** Ação "dividir o que falta" entre quem está em branco, ou null se não há o que completar. [aoDar] recebe quem ficou com um centavo a mais. */
private fun completarValores(total: Long, valores: SnapshotStateMap<Long, String>, fila: List<Long>, aoDar: (Set<Long>) -> Unit = {}): (() -> Unit)? {
    val v = valores.mapValues { digitosParaCentavos(it.value) }
    if (v.values.none { it == 0L } || v.values.sum() >= total) return null
    return {
        Divisao.completar(total, v, fila).forEach { (p, c) -> if (c > 0) valores[p] = c.toString() }
        aoDar(Divisao.distribuirSobra(total - v.values.sum(), ModoDivisao.IGUAL, v.filterValues { it == 0L }, fila).keys)
    }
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
private fun Previa(
    d: Dados, total: Long, modo: ModoDivisao, entre: SnapshotStateMap<Long, String>, v: Map<Long, Long>, sobras: Map<Long, Long>, completar: (() -> Unit)?,
) {
    val partes = Divisao.partes(total, modo, v, d.ordem, sobras)
    OdPainel(titulo = "Parte de cada um") {
        for (pid in entre.keys.sortedWith(d.ordem)) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Column(Modifier.weight(1f)) {
                Text(d.nome(pid), style = OdTema.tipografia.ui)
                if (modo != ModoDivisao.VALORES) sobras[pid]?.let { Nota(if (it == 1L) "com o centavo que sobra" else "com os $it centavos que sobram") }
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
        if (modo == ModoDivisao.VALORES) FaltaOuSobra(total, v.values.sum(), completar)
    }
}
