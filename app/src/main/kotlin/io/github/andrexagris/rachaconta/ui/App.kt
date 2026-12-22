package io.github.andrexagris.rachaconta.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.andrexagris.opendesign.OdBarraInferior
import io.github.andrexagris.opendesign.OdDestino
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.rememberOdToasts
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EstadoApp

/** As telas que abrem por cima das abas. */
sealed interface Tela {
    data class Pessoa(val id: Long) : Tela
    data class FormPessoa(val id: Long?) : Tela
    data class FormGasto(val id: Long?, val eventoId: Long?) : Tela
    data class FormPagamento(val id: Long?, val eventoId: Long?) : Tela
    data class FormDivida(val id: Long?, val eventoId: Long?) : Tela
    data class FormEvento(val id: Long?) : Tela
    data class Evento(val id: Long) : Tela
    data object AcertoGeral : Tela
    data object Historico : Tela
    /** Campo "Minha chave Pix". [voltarCobrando]: ao salvar, reabre o Cobrar desta pessoa. */
    data class ChavePix(val voltarCobrando: Long? = null) : Tela
}

/** O que as telas precisam para navegar e avisar. */
class Nav(val pilha: MutableList<Tela>, val toasts: OdToasts, val vm: EstadoApp) {
    fun abrir(t: Tela) { pilha.add(t) }
    fun voltar() { if (pilha.isNotEmpty()) pilha.removeAt(pilha.lastIndex) }
    /** Troca a tela atual por outra (ex.: criar evento e já abrir o evento). */
    fun trocar(t: Tela) { voltar(); abrir(t) }
    /** Pessoa cuja folha de Cobrar deve reabrir ao voltar (depois de cadastrar a chave Pix). */
    var reabrirCobrar: Long? = null
}

@Composable
fun App(prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit) {
    val vm: EstadoApp = viewModel()
    val dados by vm.dados.collectAsStateWithLifecycle()
    var aba by rememberSaveable { mutableStateOf("inicio") }
    val toasts = rememberOdToasts()
    val pilha = remember { mutableStateListOf<Tela>() }
    val nav = remember { Nav(pilha, toasts, vm) }
    BackHandler(enabled = pilha.isNotEmpty()) { nav.voltar() }
    BackHandler(enabled = pilha.isEmpty() && aba != "inicio") { aba = "inicio" }
    val areasDeCampo = remember { AreasDeCampo() }
    val foco = LocalFocusManager.current
    val teclado = LocalSoftwareKeyboardController.current
    Box(Modifier.fillMaxSize().imePadding().fecharTecladoAoTocarFora(areasDeCampo) { foco.clearFocus(); teclado?.hide() }) {
        CompositionLocalProvider(LocalAreasDeCampo provides areasDeCampo) { Conteudo(prefs, aoMudarPrefs, vm, dados, aba, { aba = it }, pilha, nav) }
    }
}

@Composable
private fun Conteudo(
    prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, vm: EstadoApp, dados: Dados?,
    aba: String, mudarAba: (String) -> Unit, pilha: List<Tela>, nav: Nav,
) {

    val d = dados
    if (d == null || d.eu == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = OdTema.cores.primaria.cor) }
        return
    }
    val barra = @Composable {
        OdBarraInferior(
            listOf(
                OdDestino("pessoas", "Pessoas", OdIcones.Usuarios),
                OdDestino("inicio", "Início", OdIcones.Inicio, OdIcones.InicioCheio),
                OdDestino("mais", "Mais", OdIcones.Mais, OdIcones.MaisCheio),
            ),
            aba, mudarAba,
        )
    }
    when (val t = pilha.lastOrNull()) {
        null -> when (aba) {
            "mais" -> TelaMais(d, prefs, aoMudarPrefs, nav, barra)
            "pessoas" -> TelaPessoas(d, nav, barra)
            else -> TelaInicio(d, nav, barra)
        }
        is Tela.Pessoa -> TelaPessoa(d, nav, t.id)
        is Tela.FormPessoa -> FormPessoa(d, nav, t.id)
        is Tela.ChavePix -> TelaChavePix(d, nav, t.voltarCobrando)
        is Tela.FormGasto -> FormGasto(d, nav, t.id, t.eventoId)
        is Tela.FormPagamento -> FormPagamentoOuDivida(d, nav, t.id, t.eventoId, divida = false)
        is Tela.FormDivida -> FormPagamentoOuDivida(d, nav, t.id, t.eventoId, divida = true)
        is Tela.FormEvento -> FormEvento(d, nav, t.id)
        is Tela.Evento -> TelaEvento(d, nav, t.id)
        Tela.AcertoGeral -> TelaAcertoGeral(d, nav)
        Tela.Historico -> TelaHistorico(d, nav)
    }
}

/** Abre o formulário certo para editar um lançamento. */
fun Nav.editar(d: Dados, id: Long) {
    val l = d.completos[id]?.l ?: return
    abrir(
        when (l.tipo) {
            "PAGAMENTO" -> Tela.FormPagamento(id, l.eventoId)
            "DIVIDA" -> Tela.FormDivida(id, l.eventoId)
            else -> Tela.FormGasto(id, l.eventoId)
        },
    )
}
