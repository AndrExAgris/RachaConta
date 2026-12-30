package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.rachaconta.logica.SaldoPar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.dados.Lembrete
import io.github.andrexagris.rachaconta.dados.diasDeDivida
import io.github.andrexagris.rachaconta.dados.idade
import androidx.compose.ui.platform.LocalContext

@Composable
fun TelaInicio(d: Dados, nav: Nav, barra: @Composable () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val eu = d.euId
    val meus = d.paresGeral.filter { it.devedor == eu || it.credor == eu }
    val devo = meus.filter { it.devedor == eu }.sumOf { it.centavos }
    val meDevem = meus.filter { it.credor == eu }.sumOf { it.centavos }
    val abertos = d.eventosAbertos
    val pendentesAvulsos = d.lancamentos.filter { it.eventoId == null && it.pendente }.sortedByDescending { it.dataHora }
    val soEu = d.ativas.size <= 1

    OdTelaApp("Racha Conta", toasts = nav.toasts, barraInferior = barra) { p ->
        Box(Modifier.fillMaxSize()) {
            OdColuna(p) {
                // 1. Topo: o que eu devo e o que me devem, só na conta geral.
                OdPainel(if (devo + meDevem > 0) Modifier.odClicavel({ nav.abrir(Tela.Pessoa(eu)) }, navega = true, rotulo = "Ver de onde vem") else Modifier) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Você deve", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                            ValorGrande(reais(devo), if (devo > 0) corPagar() else OdTema.cores.texto3)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Te devem", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                            ValorGrande(reais(meDevem), if (meDevem > 0) corReceber() else OdTema.cores.texto3)
                        }
                    }
                    if (devo + meDevem > 0) BarraProporcao(devo, meDevem, corPagar(), corReceber())
                }

                // 2. Eventos abertos, fixados.
                if (abertos.isNotEmpty()) {
                    val pend = abertos.sumOf { d.pendenteEvento(it.id) }
                    Nota(
                        (if (abertos.size == 1) "1 evento aberto" else "${abertos.size} eventos abertos") +
                            (if (pend > 0) " (${reais(pend)} pendentes)" else "") + if (abertos.size == 1) ". Só entra na conta geral quando for fechado." else ". Só entram na conta geral quando forem fechados.",
                    )
                    for (e in abertos) CartaoEvento(d, e) { nav.abrir(Tela.Evento(e.id)) }
                }

                // Gastos avulsos em aberto (sem pagador ou sem divisão).
                if (pendentesAvulsos.isNotEmpty()) {
                    OdTituloSecao("Em aberto")
                    PainelLista {
                        for (l in pendentesAvulsos) LinhaValor(
                            l.titulo, d.resumo(l), reais(l.total), icone = iconeTipo(l.tipo), etiqueta = etiquetaPendente(l),
                        ) { nav.editar(d, l.id) }
                    }
                }

                // 3. Pessoas com saldo em relação a mim.
                when {
                    soEu -> OdVazio(
                        OdIcones.Usuarios, "Adicione um amigo para começar",
                        "Com pelo menos uma pessoa, dá para lançar gastos, dívidas e pagamentos.",
                        acao = "Adicionar pessoa",
                    ) { nav.abrir(Tela.FormPessoa(null)) }
                    meus.isEmpty() -> OdAjuda("Tudo acertado com você na conta geral. Toque em + para lançar um gasto.")
                    else -> {
                        val guarda = LocalContext.current.getSharedPreferences("telas", android.content.Context.MODE_PRIVATE)
                        var porNome by remember { mutableStateOf(guarda.getBoolean("saldosPorNome", false)) }
                        OdTituloSecao("Saldos com você")
                        // Só com lista comprida: com pouca gente, a escolha só empurraria os saldos para baixo.
                        val longa = meus.size > MUITOS_SALDOS
                        if (longa) OdSegmentado(listOf(false to "Maior valor", true to "Nome"), porNome, { porNome = it; guarda.edit().putBoolean("saldosPorNome", it).apply() })
                        val prazo = Lembrete.prazo(LocalContext.current)
                        PainelLista {
                            for (s in if (longa && porNome) meus.sortedWith(compareBy(d.ordem) { if (it.devedor == eu) it.credor else it.devedor }) else meus.sortedByDescending { it.centavos }) {
                                val outro = if (s.devedor == eu) s.credor else s.devedor
                                val meDeve = s.credor == eu
                                LinhaValor(
                                    d.nome(outro),
                                    (if (meDeve) "te deve" else "você deve") + porQue(s),
                                    reais(s.centavos), if (meDeve) corReceber() else corPagar(),
                                    // Com o lembrete ligado, a idade das dívidas que passaram do prazo.
                                    etiqueta = prazo?.let { p -> s.diasDeDivida().takeIf { it >= p }?.let { "Dívida antiga: ${idade(it)}" } },
                                ) { nav.abrir(Tela.Pessoa(outro)) }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d.paresGeral.isNotEmpty()) OdBotao("Acertar contas", { nav.abrir(Tela.AcertoGeral) }, tipo = OdTipoBotao.Secundario, navega = true)
                    // 5. Histórico.
                    OdBotao("Histórico", { nav.abrir(Tela.Historico()) }, tipo = OdTipoBotao.Terciario, navega = true)
                }
                Spacer(Modifier.height(72.dp))
            }
            // 4. Botão + com as quatro opções.
            FloatingActionButton(
                onClick = { menu = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(p).padding(16.dp),
                containerColor = OdTema.cores.primaria.cor, contentColor = OdTema.cores.primaria.sobre,
            ) { Icon(OdIcones.Somar, "Novo lançamento") }
        }
    }
    if (menu) MenuNovo(nav, eventoId = null) { menu = false }
}

/** A partir de quantos saldos a lista oferece a ordem por nome. */
private const val MUITOS_SALDOS = 5

/** " · Uber de volta, Açaí e mais 2": os lançamentos que formam o saldo, do mais novo para o mais antigo. */
fun porQue(s: SaldoPar): String {
    val titulos = s.motivos.filter { it.centavos > 0 }.map { it.origem.titulo }.distinct()
    return if (titulos.isEmpty()) "" else " · " + titulos.take(2).joinToString(", ") + if (titulos.size > 2) " e mais ${titulos.size - 2}" else ""
}

@Composable
fun MenuNovo(nav: Nav, eventoId: Long?, aoFechar: () -> Unit) {
    MenuFlutuante(aoFechar = aoFechar, titulo = "Novo") {
        OdItemFolha("Gasto", OdIcones.Copiar, navega = true) { aoFechar(); nav.abrir(Tela.FormGasto(null, eventoId)) }
        OdItemFolha("Pagamento", OdIcones.Sucesso, navega = true) { aoFechar(); nav.abrir(Tela.FormPagamento(null, eventoId)) }
        OdItemFolha("Dívida", OdIcones.Seta, navega = true) { aoFechar(); nav.abrir(Tela.FormDivida(null, eventoId)) }
        if (eventoId == null) OdItemFolha("Novo evento", OdIcones.Estrela, navega = true) { aoFechar(); nav.abrir(Tela.FormEvento(null)) }
    }
}

@Composable
fun CartaoEvento(d: Dados, e: EventoEnt, aoTocar: () -> Unit) {
    val c = OdTema.cores
    val parts = d.ordenar(d.participantes[e.id].orEmpty()).map { d.nome(it) }
    val naoPagos = d.pendentesDoEvento(e.id)
    OdPainel(Modifier.odClicavel(aoTocar, navega = true)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(OdIcones.Estrela, null, Modifier.size(18.dp), tint = c.primaria.texto)
            Spacer(Modifier.size(8.dp))
            Text(e.nome, style = OdTema.tipografia.titleMd, color = c.texto, modifier = Modifier.weight(1f))
            Text(reais(d.totalGastoEvento(e.id)), style = OdTema.tipografia.uiMedio, color = c.texto)
        }
        Text(
            (if (e.fechado) "Fechado · " else "") + data(e.data) + (if (parts.isNotEmpty()) " · " + parts.joinToString(", ") else ""),
            style = OdTema.tipografia.uiPequeno, color = c.texto2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        val saldo = d.meuSaldoEvento(e.id)
        if (!e.fechado && saldo != 0L) Text(
            if (saldo > 0) "Você recebe ${reais(saldo)}" else "Você deve ${reais(saldo)}",
            style = OdTema.tipografia.uiMedio, color = if (saldo > 0) corReceber() else corPagar(),
        )
        if (naoPagos.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Icon(OdIcones.Aviso, null, Modifier.size(16.dp), tint = c.aviso.texto)
            Spacer(Modifier.size(6.dp))
            Text(
                if (naoPagos.size == 1) "1 gasto ainda em aberto" else "${naoPagos.size} gastos ainda em aberto",
                style = OdTema.tipografia.uiPequeno, color = c.aviso.texto,
            )
        }
    }
}
