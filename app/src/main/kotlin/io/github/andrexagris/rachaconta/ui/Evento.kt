package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.rachaconta.logica.Movimento
import io.github.andrexagris.opendesign.OdMovimento
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.odClicavel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import io.github.andrexagris.rachaconta.logica.Acerto
import io.github.andrexagris.rachaconta.logica.Contas
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Transferencia

@Composable
fun TelaEvento(d: Dados, nav: Nav, id: Long) {
    val e = d.eventoPorId[id] ?: run { SairDaTela(nav, Tela.Evento(id)); return }
    var aba by rememberSaveable { mutableStateOf("lancamentos") }
    var menu by remember { mutableStateOf(false) }
    var dialogo by remember { mutableStateOf<String?>(null) }
    var tirar by remember { mutableStateOf<Long?>(null) }
    val parts = d.participantes[id].orEmpty().sortedWith(d.ordem)
    val lancs = d.lancamentosDoEvento(id)
    val pendentes = d.pendentesDoEvento(id)
    val aberto = !e.fechado

    OdTelaApp(
        e.nome, aoVoltar = { nav.voltar() }, toasts = nav.toasts,
        acoes = {
            if (aberto) OdBotaoIcone(OdIcones.Ajustes, "Editar evento", { nav.abrir(Tela.FormEvento(id)) }, navega = true)
            OdBotaoIcone(OdIcones.Lixeira, "Apagar evento", { dialogo = "apagar" })
        },
    ) { p ->
        Box(Modifier.fillMaxSize()) {
            OdColuna(p) {
                // Cabeçalho: data, total e participantes.
                OdPainel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(data(e.data) + if (e.fechado) " · Fechado" else " · Aberto", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                            Text("Total gasto", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                        }
                        ValorGrande(reais(d.totalGastoEvento(id)), OdTema.cores.texto)
                    }
                    Spacer(Modifier.height(12.dp))
                    // Ações do evento no próprio cartão: adicionar lançamento e participantes.
                    // Participantes à esquerda; à direita, o mesmo botão + quadrado da tela inicial, no topo.
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CaixaParticipantes(parts.size, Modifier.weight(1f)) { dialogo = "participantes" }
                        if (aberto) FloatingActionButton(
                            onClick = { menu = true },
                            containerColor = OdTema.cores.primaria.cor, contentColor = OdTema.cores.primaria.sobre,
                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                        ) { Icon(OdIcones.Somar, "Novo lançamento no evento") }
                    }
                    if (parts.isEmpty() && aberto) Nota("Adicione quem estava no rolê em Participantes.")
                }
                if (pendentes.isNotEmpty()) Nota(
                    (if (pendentes.size == 1) "1 gasto ainda em aberto" else "${pendentes.size} gastos ainda em aberto") +
                        ": marque quem pagou e entre quem dividir antes de fechar.", OdTema.cores.aviso.texto,
                )
                OdSegmentado(listOf("lancamentos" to "Lançamentos", "acerto" to "Acerto"), aba, { aba = it })
                if (aba == "lancamentos") {
                    if (lancs.isEmpty()) OdVazio(OdIcones.Copiar, "Nenhum lançamento", "Toque em + para lançar o primeiro gasto do evento.")
                    else OdPainel {
                        for (l in lancs) LinhaValor(l.titulo, d.resumo(l), reais(l.total), icone = iconeTipo(l.tipo), etiqueta = etiquetaPendente(l)) { nav.editar(d, l.id) }
                    }
                } else AbaAcertoEvento(d, nav, e)

                if (aberto) OdBotao(
                    "Fechar evento e levar para a conta geral",
                    { dialogo = if (pendentes.isNotEmpty()) "pendentes" else "fechar" }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Secundario,
                ) else {
                    val linhas = d.linhas.filter { it.eventoId == id }
                    OdTituloSecao("Na conta geral")
                    if (linhas.isEmpty()) OdAjuda("Todo mundo acertou dentro do evento: nada foi para a conta geral.")
                    else OdPainel { for (l in linhas) LinhaValor("${d.quem(l.devedor, true)} deve a ${d.quem(l.credor)}", e.nome, reais(l.centavos), corPagar()) }
                    OdBotao("Reabrir evento", { dialogo = "reabrir" }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Contornado)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (menu) MenuNovo(nav, eventoId = id) { menu = false }

    when (dialogo) {
        "pendentes" -> OdDialogo(
            "Resolva os gastos em aberto", "Antes de fechar, marque quem pagou e entre quem dividir: " + pendentes.joinToString(", ") { it.titulo } + ".",
            "Ver o primeiro", { dialogo = null; nav.editar(d, pendentes.first().id) }, { dialogo = null },
        )
        "fechar" -> {
            val previa = Contas.fecharEvento(d.lancamentos, id, d.ordem)
            OdDialogo(
                "Fechar ${e.nome}?",
                if (previa.isEmpty()) "Todo mundo acertou dentro do evento: nada vai para a conta geral."
                else "Vai para a conta geral: " + previa.joinToString("; ") { "${d.quem(it.devedor, true)} deve ${reais(it.centavos)} a ${d.quem(it.credor)}" } +
                    ". Os lançamentos continuam no histórico, e dá para reabrir.",
                "Fechar evento",
                {
                    dialogo = null
                    try {
                        nav.vm.fecharEvento(d, e)
                        nav.toasts.mostrar("${e.nome} fechado.")
                    } catch (ex: IllegalArgumentException) { nav.toasts.mostrar("Há gastos em aberto no evento.", OdTipoToast.Erro) }
                },
                { dialogo = null },
            )
        }
        "reabrir" -> OdDialogo(
            "Reabrir ${e.nome}?", "A linha dele sai da conta geral e os lançamentos voltam a ser editáveis.",
            "Reabrir", { dialogo = null; nav.vm.reabrirEvento(e); nav.toasts.mostrar("${e.nome} reaberto.") }, { dialogo = null },
        )
        "apagar" -> OdDialogo(
            "Apagar ${e.nome}?", "Apaga o evento e " + (if (lancs.size == 1) "o lançamento dele" else "os ${lancs.size} lançamentos dele") + (if (e.fechado) ", e a linha na conta geral" else "") + ". Isso não se desfaz.",
            "Apagar", { dialogo = null; nav.vm.apagarEvento(id); nav.voltar(); nav.toasts.mostrar("${e.nome} apagado.") }, { dialogo = null },
            destrutivo = true,
        )
        "participantes" -> MenuParticipantes(d, nav, e, aoTirar = { tirar = it }) { dialogo = null }
    }
    tirar?.let { pid ->
        val usado = lancs.any { pid in it.pagadores || pid in it.participantes }
        OdDialogo(
            if (usado) "${d.nome(pid)} está em lançamentos" else "Tirar ${d.nome(pid)} do evento?",
            if (usado) "Tire ${d.nome(pid)} dos lançamentos do evento antes." else null,
            if (usado) "OK" else "Tirar", { if (!usado) nav.vm.tirarParticipante(id, pid); tirar = null }, { tirar = null },
            cancelar = if (usado) null else "Cancelar",
        )
    }
}

/** Caixa "Participantes" com a quantidade; tocar abre a lista. */
@Composable
private fun CaixaParticipantes(n: Int, modifier: Modifier, aoTocar: () -> Unit) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.controle)
    Row(
        modifier.height(56.dp).clip(forma).background(c.superficieAlta, forma).border(1.dp, c.borda, forma)
            .odClicavel(aoTocar, rotulo = "Ver participantes").padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OdIcones.Usuarios, null, Modifier.size(20.dp), tint = c.texto2)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("Participantes", style = OdTema.tipografia.uiPequeno, color = c.texto2)
            Text(if (n == 0) "Ninguém ainda" else plural(n, "pessoa", "pessoas"), style = OdTema.tipografia.uiMedio, color = c.texto)
        }
        Icon(OdIcones.Seta, null, Modifier.size(16.dp), tint = c.texto3)
    }
}

/**
 * Lista das pessoas do evento. Evento aberto: tocar numa pessoa oferece tirar do evento, e embaixo dá para adicionar
 * alguém da lista de pessoas ou criar uma pessoa nova ali mesmo.
 */
@Composable
private fun MenuParticipantes(d: Dados, nav: Nav, e: EventoEnt, aoTirar: (Long) -> Unit, aoFechar: () -> Unit) {
    var nova by remember { mutableStateOf("") }
    var adicionando by remember { mutableStateOf(false) }
    val dentro = d.participantes[e.id].orEmpty().sortedWith(d.ordem)
    val fora = d.ativas.filter { it.id !in dentro }
    val repetido = nova.isNotBlank() && d.pessoas.any { it.nome.trim().equals(nova.trim(), ignoreCase = true) }
    MenuFlutuante(aoFechar, titulo = if (adicionando) "Adicionar participante" else "Participantes (${dentro.size})") {
        if (!adicionando) {
            if (dentro.isEmpty()) Nota("Ninguém no evento ainda.")
            for (pid in dentro) LinhaValor(
                d.nome(pid) + if (pid == d.euId) " (você)" else "", if (!e.fechado) "Tocar para tirar do evento" else null, null,
                aoTocar = if (!e.fechado) ({ aoFechar(); aoTirar(pid) }) else null,
            )
            if (!e.fechado) {
                Spacer(Modifier.height(8.dp))
                OdBotao("Adicionar participante", { adicionando = true }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Secundario, icone = OdIcones.Somar)
            }
        } else {
            if (fora.size > 1) OdItemFolha("Todos os que faltam (${fora.size})", OdIcones.Usuarios) {
                fora.forEach { nav.vm.adicionarParticipante(e.id, it.id) }; adicionando = false
            }
            for (pe in fora) OdItemFolha(pe.nome) { nav.vm.adicionarParticipante(e.id, pe.id); adicionando = false }
            if (fora.isEmpty()) Nota("Todas as pessoas já estão no evento. Crie uma nova abaixo.")
            Spacer(Modifier.height(8.dp))
            CampoTexto(nova, { nova = it }, "Pessoa nova", erro = if (repetido) "Já existe alguém com esse nome" else null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OdBotao("Voltar", { adicionando = false }, tipo = OdTipoBotao.Terciario)
                OdBotao("Criar e adicionar", {
                    val nome = nova.trim()
                    nav.vm.salvarPessoa(PessoaEnt(nome = nome)) { novoId -> nav.vm.adicionarParticipante(e.id, novoId) }
                    nova = ""; adicionando = false
                    nav.toasts.mostrar("$nome entrou no evento.")
                }, habilitado = nova.isNotBlank() && !repetido, tipo = OdTipoBotao.Primario)
            }
        }
    }
}

@Composable
private fun AbaAcertoEvento(d: Dados, nav: Nav, e: EventoEnt) {
    // Dentro do evento, o padrão é o Otimizado: todos estavam juntos.
    ListaAcerto(d, nav, d.movEvento(e.id), padraoOtimizado = true, eventoId = e.id, editavel = !e.fechado)
}

@Composable
fun TelaAcertoGeral(d: Dados, nav: Nav) {
    OdTelaApp("Acertar contas", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            // Na conta geral, o padrão é o Direto: ninguém paga alguém com quem nunca saiu.
            ListaAcerto(d, nav, d.movGeral, padraoOtimizado = false, eventoId = null, editavel = true)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ListaAcerto(d: Dados, nav: Nav, movs: List<Movimento>, padraoOtimizado: Boolean, eventoId: Long?, editavel: Boolean) {
    var modo by rememberSaveable(eventoId) { mutableStateOf(if (padraoOtimizado) "otimizado" else "direto") }
    var confirmar by remember { mutableStateOf<Transferencia?>(null) }
    var explicada by remember(modo) { mutableStateOf<Transferencia?>(null) }
    val pares = remember(movs) { Saldos.pares(movs, d.ordem) }
    val liq = remember(movs) { Saldos.liquidos(movs) }
    val otimizado = remember(movs) { Acerto.otimizado(liq, d.ordem) }
    // As transferências que me envolvem vêm primeiro.
    val lista = (if (modo == "direto") Acerto.direto(pares) else otimizado).sortedByDescending { it.de == d.euId || it.para == d.euId }
    if (pares.isEmpty()) {
        OdVazio(OdIcones.Sucesso, "Tudo acertado", "Ninguém deve nada a ninguém aqui.")
        return
    }
    fun registrar(ts: List<Transferencia>, aviso: String) = nav.vm.marcarPagos(ts, eventoId) { ids ->
        nav.toasts.mostrar(aviso, acao = "Desfazer", aoAgir = { nav.vm.apagarLancamentos(ids) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
    }
    val circulo = remember(pares) { Acerto.emCirculo(pares) }
    if (circulo.isNotEmpty() && editavel) OdPainel(titulo = "Dívidas que se anulam") {
        Text(
            circulo.joinToString(", ") { "${d.quem(it.devedor)} → ${d.quem(it.credor)} (${reais(it.centavos)})" } +
                ". Cada um tem a pagar o mesmo que tem a receber: ninguém precisa pagar nada.",
            style = OdTema.tipografia.ui, color = OdTema.cores.texto2,
        )
        OdBotao("Zerar estas dívidas", { registrar(Acerto.direto(circulo), "Dívidas zeradas.") }, Modifier.fillMaxWidth())
    }
    if (circulo.size == pares.size) return
    OdSegmentado(listOf("direto" to "Direto", "otimizado" to "Otimizado"), modo, { modo = it })
    OdAjuda(
        when {
            modo == "direto" -> "Cada um paga a quem deve: ${plural(pares.size, "transferência", "transferências")}. Toque numa linha para ver o motivo."
            otimizado.size < pares.size -> "O menor número de transferências: ${otimizado.size} em vez de ${pares.size}. Alguém pode pagar a quem não devia, mas cada um termina pagando o mesmo total. Toque numa linha para ver o motivo."
            else -> "O Direto já usa o menor número de transferências: ${otimizado.size}."
        },
    )
    OdPainel {
        for (t in lista) Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.weight(1f).heightIn(min = 48.dp).odClicavel({ explicada = if (explicada == t) null else t }, rotulo = "Ver o motivo"),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("${d.quem(t.de, true)} → ${d.quem(t.para)}", style = OdTema.tipografia.ui)
                    Text(
                        reais(t.centavos), style = OdTema.tipografia.uiMedio.copy(fontFeatureSettings = "tnum"),
                        color = when (d.euId) { t.para -> corReceber(); t.de -> corPagar(); else -> OdTema.cores.texto2 },
                    )
                }
                if (editavel) OdBotao("Já pagou", { confirmar = t }, tipo = OdTipoBotao.Secundario)
            }
            if (explicada == t) {
                val par = pares.firstOrNull { it.devedor == t.de && it.credor == t.para }
                if (modo == "direto" && par != null) Column(Modifier.padding(top = 4.dp)) {
                    for (m in par.motivos) Row(Modifier.fillMaxWidth()) {
                        Text(m.origem.titulo + if (m.centavos < 0) " (desconta)" else "", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2, modifier = Modifier.weight(1f))
                        Text((if (m.centavos < 0) "−" else "+") + reais(m.centavos), style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                    }
                } else Nota(
                    "Somando tudo, ${d.quem(t.de)} tem ${reais(liq[t.de] ?: 0)} a pagar e ${d.quem(t.para)} tem ${reais(liq[t.para] ?: 0)} a receber" +
                        (if (par == null) ". Os dois não devem nada um ao outro direto: este pagamento junta dívidas com outras pessoas." else "."),
                )
            }
        }
    }
    confirmar?.let { t ->
        OdDialogo(
            "${d.quem(t.de, true)} pagou ${reais(t.centavos)} para ${d.quem(t.para)}?", "O pagamento entra" + (if (eventoId != null) " no evento" else " na conta geral") + " e abate a dívida.",
            "Marcar como pago",
            {
                confirmar = null
                registrar(listOf(t), "Pagamento registrado.")
            },
            { confirmar = null },
            conteudo = {
                OdBotao("Pagou outro valor", { confirmar = null; nav.abrir(Tela.FormPagamento(null, eventoId, Sugestao(t.de, t.para, t.centavos))) }, Modifier.fillMaxWidth(), navega = true)
            },
        )
    }
}

@Composable
fun FormEvento(d: Dados, nav: Nav, id: Long?) {
    val original = id?.let { d.eventoPorId[it] }
    var nome by rememberSaveable { mutableStateOf(original?.nome ?: "") }
    var dataEv by rememberSaveable { mutableStateOf(original?.data) }
    val escolhidos = rememberSaveable(saver = listSaver<MutableState<Set<Long>>, Long>({ it.value.toList() }, { mutableStateOf(it.toSet()) })) {
        mutableStateOf(d.participantes[id].orEmpty())
    }
    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    val candidatos = d.ativas.map { it.id }
    OdTelaApp(if (original == null) "Novo evento" else "Editar evento", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            CampoTexto(nome, { nome = it }, "Nome do evento", dica = "Ex.: Rolê do shopping")
            CampoDataHora(dataEv, { dataEv = it }, comHora = false, rotuloVazio = "Hoje")
            if (original == null) {
                RotuloCampo("Quem vai?", if (escolhidos.value.isEmpty()) "Ninguém ainda" else "${escolhidos.value.size} pessoas")
                Chips {
                    if (candidatos.size > 1) Chip("Todos", candidatos.all { it in escolhidos.value }, {
                        escolhidos.value = if (candidatos.all { it in escolhidos.value }) emptySet() else candidatos.toSet()
                    })
                    for (pid in candidatos) Chip(d.nome(pid), pid in escolhidos.value, {
                        escolhidos.value = if (pid in escolhidos.value) escolhidos.value - pid else escolhidos.value + pid
                    })
                }
                Nota("Dá para adicionar mais gente depois, inclusive pessoas novas, na tela do evento.")
            }
            OdBotao("Salvar", {
                if (nome.isBlank()) { nav.toasts.mostrar("Dê um nome ao evento.", OdTipoToast.Erro); return@OdBotao }
                if (salvo) return@OdBotao
                salvo = true
                val ev = (original ?: EventoEnt(nome = "", data = 0)).copy(nome = nome.trim(), data = dataEv ?: System.currentTimeMillis())
                if (original == null) nav.vm.salvarEvento(ev, escolhidos.value) { novo -> nav.trocar(Tela.Evento(novo)) }
                else { nav.vm.salvarEvento(ev, emptySet()); nav.voltar() }
            }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, habilitado = nome.isNotBlank())
        }
    }
}
