package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.rachaconta.dados.Pedido
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.andrexagris.opendesign.OdBarraInferior
import io.github.andrexagris.opendesign.OdDestino
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdMovimento
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.opendesign.rememberOdToasts
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EstadoApp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** As telas que abrem por cima das abas. Serializáveis: a pilha sobrevive a girar a tela e a o sistema encerrar o app. */
@Serializable
sealed interface Tela {
    @Serializable data class Pessoa(val id: Long) : Tela
    @Serializable data class FormPessoa(val id: Long?) : Tela
    @Serializable data class FormGasto(val id: Long?, val eventoId: Long?) : Tela
    @Serializable data class FormPagamento(val id: Long?, val eventoId: Long?, val sugestao: Sugestao? = null) : Tela
    @Serializable data class FormDivida(val id: Long?, val eventoId: Long?) : Tela
    @Serializable data class FormEvento(val id: Long?) : Tela
    @Serializable data class Evento(val id: Long) : Tela
    @Serializable data object AcertoGeral : Tela
    @Serializable data class Historico(val pessoa: Long? = null) : Tela
    @Serializable data object Recorrentes : Tela
    @Serializable data class FormRecorrencia(val id: Long) : Tela
    /** A prévia de um rolê que chegou por arquivo. */
    @Serializable data object ImportarRole : Tela
    /** Campo "Minha chave Pix". [voltarCobrando]: ao salvar, reabre o Cobrar desta pessoa. */
    @Serializable data class ChavePix(val voltarCobrando: Long? = null) : Tela
}

/** Pagamento já preenchido (dá para mudar antes de salvar): [de] pagou [centavos] para [para]. */
@Serializable data class Sugestao(val de: Long, val para: Long, val centavos: Long)

private val salvarPilha = listSaver<SnapshotStateList<Tela>, String>(
    save = { p -> p.map { Json.encodeToString(Tela.serializer(), it) } },
    restore = { l -> mutableStateListOf<Tela>().apply { l.forEach { add(Json.decodeFromString(Tela.serializer(), it)) } } },
)

/** O que as telas precisam para navegar e avisar. */
class Nav(val pilha: MutableList<Tela>, val toasts: OdToasts, val vm: EstadoApp) {
    /** Chamado quando uma tela sai da pilha: o que ela guardava (texto digitado, rolagem) é esquecido. */
    var aoSair: (chave: String) -> Unit = {}
    fun abrir(t: Tela) { pilha.add(t) }
    fun voltar() {
        if (pilha.isEmpty()) return
        val chave = chaveDaTela(pilha.lastIndex, pilha.last())
        pilha.removeAt(pilha.lastIndex)
        aoSair(chave)
    }
    /** Volta só se [t] ainda é a tela da frente (dois toques rápidos, ou a tela que já está saindo, não voltam em dobro). */
    fun voltarDe(t: Tela) { if (pilha.lastOrNull() == t) voltar() }
    /** Troca a tela atual por outra (ex.: criar evento e já abrir o evento). */
    fun trocar(t: Tela) { voltar(); abrir(t) }
    /** Fecha todas as telas abertas (os dados delas foram trocados por outros). */
    fun voltarAoInicio() { while (pilha.isNotEmpty()) voltar() }
    /** Pessoa cuja folha de Cobrar deve reabrir ao voltar (depois de cadastrar a chave Pix). */
    var reabrirCobrar: Long? = null
}

private fun chaveDaTela(posicao: Int, t: Tela) = "$posicao:$t"

/** O que está na frente: uma tela da pilha ou, com ela vazia, uma aba. */
private data class NaFrente(val chave: String, val profundidade: Int, val tela: Tela?, val aba: String)

/** A tela mostra algo que não existe mais (pessoa ou evento apagado): sai dela, se ainda for a da frente. */
@Composable
fun SairDaTela(nav: Nav, t: Tela) { LaunchedEffect(t) { nav.voltarDe(t) } }

@Composable
fun App(prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit) {
    val vm: EstadoApp = viewModel()
    val dados by vm.dados.collectAsStateWithLifecycle()
    var aba by rememberSaveable { mutableStateOf("inicio") }
    val toasts = rememberOdToasts()
    val pilha = rememberSaveable(saver = salvarPilha) { mutableStateListOf() }
    // Guarda o estado de cada tela coberta por outra: ao voltar, a rolagem, a aba e os filtros continuam onde estavam.
    val guardado = rememberSaveableStateHolder()
    val nav = remember { Nav(pilha, toasts, vm) }
    nav.aoSair = guardado::removeState
    BackHandler(enabled = pilha.isNotEmpty()) { nav.voltar() }
    BackHandler(enabled = pilha.isEmpty() && aba != "inicio") { aba = "inicio" }
    LaunchedEffect(vm) { vm.avisos.collect { toasts.mostrar(it.texto, if (it.erro) OdTipoToast.Erro else OdTipoToast.Info) } }
    // Um rolê chegou (pelo seletor ou de outro app): a prévia abre por cima do que estiver na tela.
    val recebido by vm.recebido.collectAsStateWithLifecycle()
    LaunchedEffect(recebido) { if (recebido != null && Tela.ImportarRole !in pilha) nav.abrir(Tela.ImportarRole) }
    // Um atalho do ícone: o formulário abre por cima do que estiver na tela (o que estava sendo preenchido continua embaixo).
    val pedido by vm.pedido.collectAsStateWithLifecycle()
    LaunchedEffect(pedido) {
        val nova = when (pedido) { Pedido.GASTO -> Tela.FormGasto(null, null); Pedido.PAGAMENTO -> Tela.FormPagamento(null, null); null -> return@LaunchedEffect }
        if (pilha.lastOrNull() != nova) nav.abrir(nova)
        vm.pedir(null)
    }
    val areasDeCampo = remember { AreasDeCampo() }
    val foco = LocalFocusManager.current
    val teclado = LocalSoftwareKeyboardController.current
    Box(
        Modifier.fillMaxSize().background(OdTema.cores.fundo).imePadding()
            .fecharTecladoAoTocarFora(areasDeCampo) { foco.clearFocus(); teclado?.hide() },
    ) {
        CompositionLocalProvider(LocalAreasDeCampo provides areasDeCampo) {
            val d = dados
            if (d == null || d.eu == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = OdTema.cores.primaria.cor) }
                return@CompositionLocalProvider
            }
            ConfirmarBackup(d, nav)
            val t = pilha.lastOrNull()
            val frente = NaFrente(if (t == null) "aba:$aba" else chaveDaTela(pilha.lastIndex, t), pilha.size, t, aba)
            val ms = OdTema.duracao(OdMovimento.duracao)
            AnimatedContent(
                frente, Modifier.fillMaxSize(), contentKey = { it.chave }, label = "tela",
                transitionSpec = {
                    // Entrar vem da direita, voltar vem da esquerda; entre abas, só o esmaecer.
                    val lado = targetState.profundidade.compareTo(initialState.profundidade)
                    (fadeIn(tween(ms)) + slideInHorizontally(tween(ms)) { lado * it / 12 }) togetherWith
                        (fadeOut(tween(ms / 2)) + slideOutHorizontally(tween(ms)) { -lado * it / 12 })
                },
            ) { f ->
                Box(Modifier.fillMaxSize()) {
                    guardado.SaveableStateProvider(f.chave) { Conteudo(prefs, aoMudarPrefs, d, f.tela, f.aba, { aba = it }, nav) }
                    // A tela que está saindo não recebe mais toques (um segundo toque em Salvar gravaria em dobro).
                    if (f.chave != frente.chave) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, indication = null) {})
                }
            }
        }
    }
}

@Composable
private fun Conteudo(
    prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, d: Dados, tela: Tela?, aba: String, mudarAba: (String) -> Unit, nav: Nav,
) {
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
    when (tela) {
        null -> when (aba) {
            "mais" -> TelaMais(d, prefs, aoMudarPrefs, nav, barra)
            "pessoas" -> TelaPessoas(d, nav, barra)
            else -> TelaInicio(d, nav, barra)
        }
        is Tela.Pessoa -> TelaPessoa(d, nav, tela.id)
        is Tela.FormPessoa -> FormPessoa(d, nav, tela.id)
        is Tela.ChavePix -> TelaChavePix(d, nav, tela.voltarCobrando)
        is Tela.FormGasto -> FormGasto(d, nav, tela.id, tela.eventoId)
        is Tela.FormPagamento -> FormPagamentoOuDivida(d, nav, tela.id, tela.eventoId, divida = false, tela.sugestao)
        is Tela.FormDivida -> FormPagamentoOuDivida(d, nav, tela.id, tela.eventoId, divida = true)
        is Tela.FormEvento -> FormEvento(d, nav, tela.id)
        is Tela.Evento -> TelaEvento(d, nav, tela.id)
        Tela.AcertoGeral -> TelaAcertoGeral(d, nav)
        is Tela.Historico -> TelaHistorico(d, nav, tela.pessoa)
        Tela.Recorrentes -> TelaRecorrentes(d, nav)
        is Tela.FormRecorrencia -> FormGasto(d, nav, null, null, tela.id)
        Tela.ImportarRole -> TelaImportarRole(d, nav)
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
