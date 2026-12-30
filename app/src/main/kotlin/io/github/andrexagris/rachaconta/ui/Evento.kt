package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import io.github.andrexagris.rachaconta.logica.Cobranca
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.andrexagris.rachaconta.logica.Selecao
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
    var dialogo by rememberSaveable { mutableStateOf<String?>(null) }
    var tirar by remember { mutableStateOf<Long?>(null) }
    val parts = d.ordenar(d.participantes[id].orEmpty())
    val lancs = d.lancamentosDoEvento(id)
    val pendentes = d.pendentesDoEvento(id)
    val aberto = !e.fechado

    OdTelaApp(
        e.nome, aoVoltar = { nav.voltar() }, toasts = nav.toasts,
        acoes = {
            if (aberto) OdBotaoIcone(OdIcones.Ajustes, "Editar evento", { nav.abrir(Tela.FormEvento(id)) }, navega = true)
            if (lancs.isNotEmpty()) OdBotaoIcone(Icones.Compartilhar, "Exportar ou mandar o rolê", { dialogo = "exportar" })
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
                    if (d.euId in parts && lancs.isNotEmpty()) {
                        val saldo = d.meuSaldoEvento(id)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                            Text("Sua parte: ${reais(d.minhaParteEvento(id))}", style = OdTema.tipografia.ui, color = OdTema.cores.texto2)
                            Text(
                                when { saldo > 0 -> "Você recebe ${reais(saldo)}"; saldo < 0 -> "Você deve ${reais(saldo)}"; else -> "Você está em dia" },
                                style = OdTema.tipografia.uiMedio, color = when { saldo > 0 -> corReceber(); saldo < 0 -> corPagar(); else -> OdTema.cores.texto2 },
                            )
                        }
                    }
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
                    else PainelLista {
                        for (l in lancs) LinhaValor(l.titulo, d.resumo(l), reais(l.total), icone = iconeTipo(l.tipo), etiqueta = etiquetaPendente(l)) { nav.editar(d, l.id) }
                    }
                } else {
                    AbaAcertoEvento(d, nav, e)
                    PorPessoa(d, id, parts, aberto)
                }

                if (aberto) OdBotao(
                    "Fechar evento",
                    { dialogo = if (pendentes.isNotEmpty()) "pendentes" else "fechar" }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Secundario,
                ) else {
                    val linhas = d.linhas.filter { it.eventoId == id }
                    OdTituloSecao("Na conta geral")
                    if (linhas.isEmpty()) OdAjuda("Todo mundo acertou dentro do evento: nada foi para a conta geral.")
                    else PainelLista { for (l in linhas) LinhaValor("${d.quem(l.devedor, true)} deve a ${d.quem(l.credor)}", e.nome, reais(l.centavos), corPagar()) }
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
                else "Vai para a conta geral o que ainda falta acertar. Os lançamentos continuam no histórico, e dá para reabrir.",
                "Fechar evento",
                {
                    dialogo = null
                    try {
                        nav.vm.fecharEvento(d, e)
                        nav.toasts.mostrar("${e.nome} fechado.", acao = "Desfazer", aoAgir = { nav.vm.reabrirEvento(e) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
                    } catch (ex: IllegalArgumentException) { nav.toasts.mostrar("Há gastos em aberto no evento.", OdTipoToast.Erro) }
                },
                { dialogo = null },
                conteudo = if (previa.isEmpty()) null else ({
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (l in previa) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${d.quem(l.devedor, true)} deve a ${d.quem(l.credor)}", style = OdTema.tipografia.ui, modifier = Modifier.weight(1f))
                            Text(reais(l.centavos), style = OdTema.tipografia.uiMedio)
                        }
                    }
                }),
            )
        }
        "reabrir" -> OdDialogo(
            "Reabrir ${e.nome}?", "A linha dele sai da conta geral e os lançamentos voltam a ser editáveis.",
            "Reabrir", { dialogo = null; nav.vm.reabrirEvento(e); nav.toasts.mostrar("${e.nome} reaberto.") }, { dialogo = null },
        )
        "apagar" -> OdDialogo(
            "Apagar ${e.nome}?", "Apaga o evento e " + (if (lancs.size == 1) "o lançamento dele" else "os ${lancs.size} lançamentos dele") + (if (e.fechado) ", e a linha na conta geral" else "") + ". Dá para desfazer logo depois.",
            "Apagar",
            {
                dialogo = null; nav.vm.apagarEvento(id); nav.voltarDe(Tela.Evento(id))
                nav.toasts.mostrar("${e.nome} apagado.", OdTipoToast.Info, acao = "Desfazer", aoAgir = { nav.vm.restaurarEvento(d, e) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
            },
            { dialogo = null },
        )
        "exportar" -> MenuExportar(d, nav, e) { dialogo = null }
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
 * Pessoas do evento. Evento aberto: em cima, quem falta entra com um toque cada (o menu continua aberto para marcar
 * vários) ou cria uma pessoa nova; embaixo, quem já está, e tocar oferece tirar.
 */
@Composable
private fun MenuParticipantes(d: Dados, nav: Nav, e: EventoEnt, aoTirar: (Long) -> Unit, aoFechar: () -> Unit) {
    var nova by remember { mutableStateOf("") }
    val dentro = d.ordenar(d.participantes[e.id].orEmpty())
    val fora = d.ativas.map { it.id }.filter { it !in dentro }
    val termo = Selecao.normalizar(nova)
    val mesmo = d.pessoas.firstOrNull { Selecao.normalizar(it.nome) == termo }
    fun adicionarNova() {
        val nome = nova.trim()
        when {
            nome.isEmpty() -> return
            mesmo == null -> nav.vm.salvarPessoa(PessoaEnt(nome = nome)) { id -> nav.vm.adicionarParticipante(e.id, id) }
            mesmo.id in fora -> nav.vm.adicionarParticipante(e.id, mesmo.id)
            else -> return
        }
        nova = ""
    }
    MenuFlutuante(aoFechar, titulo = "Participantes (${dentro.size})") {
        if (!e.fechado) {
            if (fora.isNotEmpty()) {
                RotuloCampo("Adicionar")
                Chips {
                    if (fora.size > 1) Chip("Todos (${fora.size})", false, { nav.vm.adicionarParticipante(e.id, *fora.toLongArray()) }, icone = OdIcones.Usuarios)
                    // Os mais recentes primeiro; digitando, só quem combina.
                    val mostrar = if (termo.isEmpty()) Selecao.faixa(fora, emptyList(), d.euId, d.recencia, d.ordem, 8)
                    else Selecao.buscar(nova, d.paraBusca, fora.toSet(), d.ordem).achados
                    for (pid in mostrar) Chip(d.nome(pid), false, { nav.vm.adicionarParticipante(e.id, pid); nova = "" }, icone = OdIcones.Somar)
                }
            }
            CampoTexto(
                nova, { nova = it }, if (fora.isEmpty()) "Pessoa nova" else "Buscar ou criar pessoa", aoEnter = { adicionarNova() },
                erro = when { mesmo == null || mesmo.id in fora -> null; mesmo.arquivada -> "Essa pessoa está arquivada"; else -> "Já está no evento" },
            )
            if (termo.isNotEmpty() && mesmo == null) OdBotao("Criar \"${nova.trim()}\" e adicionar", { adicionarNova() }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, icone = OdIcones.Somar)
            RotuloCampo("No evento", if (dentro.isEmpty()) null else "Toque para tirar")
        }
        if (dentro.isEmpty()) Nota("Ninguém no evento ainda.")
        for (pid in dentro) LinhaValor(
            d.nome(pid) + if (pid == d.euId) " (você)" else "", null, null, aoTocar = if (!e.fechado) ({ aoFechar(); aoTirar(pid) }) else null,
        )
        OdBotao("Pronto", aoFechar, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Secundario)
    }
}

/** De onde vem o saldo de cada um no evento: o que pagou, a parte dela nos gastos e o efeito dos pagamentos e dívidas lançados. */
@Composable
private fun PorPessoa(d: Dados, id: Long, parts: List<Long>, aberto: Boolean) {
    val linhas = remember(d, id) { Contas.porPessoa(d.lancamentosDoEvento(id), id, d.ordem) }
    if (linhas.isEmpty()) return
    OdTituloSecao("Conta de cada um")
    if (aberto) Contas.proximoAPagar(linhas, d.ordem)?.let { OdAjuda("Para equilibrar, quem paga a próxima: ${d.quem(it)}.") }
    PainelLista {
        for (pid in (parts + d.ordenar(linhas.keys)).distinct()) linhas[pid]?.let { c ->
            LinhaValor(
                d.nome(pid) + if (pid == d.euId) " (você)" else "",
                "pagou ${reais(c.pagou)} · parte ${reais(c.parte)}" + if (c.acertou == 0L) "" else " · pagamentos e dívidas ${if (c.acertou > 0) "+" else "−"}${reais(c.acertou)}",
                if (c.saldo == 0L) "em dia" else (if (c.saldo > 0) "+" else "−") + reais(c.saldo),
                when { c.saldo > 0 -> corReceber(); c.saldo < 0 -> corPagar(); else -> OdTema.cores.texto2 },
            )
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
                        Text(data(m.origem.data).take(5) + " · " + m.origem.titulo + if (m.centavos < 0) " (desconta)" else "", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2, modifier = Modifier.weight(1f))
                        Text((if (m.centavos < 0) "−" else "+") + reais(m.centavos), style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                    }
                } else Nota(
                    "Somando tudo, ${d.quem(t.de)} tem ${reais(liq[t.de] ?: 0)} a pagar e ${d.quem(t.para)} tem ${reais(liq[t.para] ?: 0)} a receber" +
                        (if (par == null) ". Os dois não devem nada um ao outro direto: este pagamento junta dívidas com outras pessoas." else "."),
                )
            }
        }
    }
    // O acerto do evento em texto, para mandar no grupo.
    val contexto = LocalContext.current
    if (eventoId != null) OdBotao(
        "Mandar o acerto no grupo",
        {
            // Vale a mesma escolha do Cobrar: incluir ou não a chave Pix.
            val incluirPix = contexto.getSharedPreferences("cobranca", android.content.Context.MODE_PRIVATE).getBoolean("incluirPix", true)
            val texto = Cobranca.resumoEvento(d.eventoPorId[eventoId]?.nome ?: "Evento", d.totalGastoEvento(eventoId), lista, d.euId, d::nome, d.eu?.pix?.takeIf { incluirPix })
            compartilhar(contexto, texto, "Mandar o acerto por")
        },
        Modifier.fillMaxWidth(), tipo = OdTipoBotao.Contornado,
    )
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
    val foco = androidx.compose.ui.platform.LocalFocusManager.current
    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    val candidatos = d.ativas.map { it.id }
    fun salvar() {
        if (nome.isBlank()) { nav.toasts.mostrar("Dê um nome ao evento.", OdTipoToast.Erro); return }
        if (salvo) return
        salvo = true
        val ev = (original ?: EventoEnt(nome = "", data = 0)).copy(nome = nome.trim(), data = dataEv ?: System.currentTimeMillis())
        if (original == null) nav.vm.salvarEvento(ev, escolhidos.value) { novo -> nav.trocar(Tela.Evento(novo)) }
        else { nav.vm.salvarEvento(ev, emptySet()); nav.voltar() }
    }
    TelaFormulario(if (original == null) "Novo evento" else "Editar evento", nav, { salvar() }, habilitado = nome.isNotBlank(), preenchido = listOf(nome, dataEv, escolhidos.value.sorted())) {
        CampoTexto(nome, { nome = it }, "Nome do evento", dica = "Ex.: Rolê do shopping", focar = original == null, aoEnter = { foco.clearFocus() })
        if (original == null) {
            RotuloCampo("Quem vai?", if (escolhidos.value.isEmpty()) "Ninguém ainda" else plural(escolhidos.value.size, "pessoa", "pessoas"))
            SeletorPessoas(
                d, nav, candidatos.toSet(), escolhidos.value, null,
                aoTocar = { pid -> escolhidos.value = if (pid in escolhidos.value) escolhidos.value - pid else escolhidos.value + pid },
                antes = {
                    val todos = candidatos.all { it in escolhidos.value }
                    if (candidatos.size > 1) Chip("Todos", todos, { escolhidos.value = if (todos) emptySet() else candidatos.toSet() })
                },
            )
            Nota("Dá para adicionar mais gente depois, na tela do evento.")
        }
        CampoDataHora(dataEv, { dataEv = it }, comHora = false, rotuloVazio = "Hoje")
    }
}
