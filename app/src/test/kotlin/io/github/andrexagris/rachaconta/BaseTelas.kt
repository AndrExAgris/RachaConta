package io.github.andrexagris.rachaconta

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.Banco
import io.github.andrexagris.rachaconta.ui.App
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tamanho do Galaxy A24 (o menor dos aparelhos-alvo), com densidade menor para as imagens ficarem leves. */
const val TELA_A24 = "w384dp-h832dp-xhdpi"

/** Base dos testes de tela: abre o app inteiro, com o banco Room de verdade (novo a cada teste), sem emulador. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TELA_A24, application = Application::class)
abstract class BaseTelas {
    @get:Rule val tela = createAndroidComposeRule<ComponentActivity>()

    private fun limparInstancia() {
        val campo = Banco::class.java.getDeclaredField("instancia").apply { isAccessible = true }
        // Sem fechar: a tela do teste ainda pode estar lendo. Cada teste usa uma pasta de dados só dele.
        campo.set(null, null)
        // O FileProvider também guarda, para o processo todo, a pasta do primeiro teste.
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        // E a fábrica de ViewModel, a primeira Application.
        androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory::class.java.getDeclaredField("_instance").apply { isAccessible = true }.set(null, null)
        RuntimeEnvironment.getApplication().deleteDatabase("rachaconta.db")
    }

    /** Abre já o banco deste teste. */
    @Before fun bancoNovo() { limparInstancia(); dao }
    @After fun fecharBanco() = limparInstancia()

    val dao get() = Banco.de(RuntimeEnvironment.getApplication()).dao()

    fun abrir(b: Backup? = null) {
        if (b != null) runBlocking { dao.restaurar(b) }
        tela.setContent {
            var prefs by androidx.compose.runtime.remember { mutableStateOf(OdPreferencias()) }
            OpenDesignTema(prefs) { App(prefs, aoMudarPrefs = { prefs = it }) }
        }
        esperar { existe("Início") }
    }

    private fun textosNaTela() = tela.onAllNodes(SemanticsMatcher("texto") { SemanticsProperties.Text in it.config }).fetchSemanticsNodes(false)
        .joinToString(" | ") { n -> n.config[SemanticsProperties.Text].joinToString("/") { it.text } }

    /** O Room responde em outra linha de execução: espera até a condição valer (até 10 s). */
    fun esperar(oQue: String = "condição", condicao: () -> Boolean) {
        val fim = System.currentTimeMillis() + 10_000
        while (true) {
            tela.waitForIdle()
            if (condicao()) return
            check(System.currentTimeMillis() < fim) { "Tempo esgotado esperando: $oQue. Na tela: ${textosNaTela()}" }
            Thread.sleep(20)
        }
    }

    /** Na tela, o "R$" vem com espaço inquebrável. */
    private fun comTexto(texto: String, parte: Boolean = false) = hasText(texto.replace("R$ ", "R$\u00A0"), substring = parte)

    fun contar(texto: String, parte: Boolean = false) = tela.onAllNodes(comTexto(texto, parte)).fetchSemanticsNodes(false).size
    fun existe(texto: String, parte: Boolean = false) = contar(texto, parte) > 0

    /** Toca no primeiro elemento tocável com este texto ou descrição, rolando a tela até ele se for preciso. */
    fun tocar(texto: String, parte: Boolean = false, indice: Int = 0) {
        val m = (comTexto(texto, parte) or hasContentDescription(texto, substring = parte)) and hasClickAction() and !hasSetTextAction()
        esperar("tocável \"$texto\"") { tela.onAllNodes(m).fetchSemanticsNodes(false).size > indice }
        val n: SemanticsNodeInteraction = tela.onAllNodes(m)[indice]
        // Leva à vista e aciona pela semântica: um toque por posição poderia cair na barra inferior.
        try { n.performScrollTo() } catch (_: AssertionError) {} catch (_: IllegalStateException) {}
        n.performSemanticsAction(SemanticsActions.OnClick)
        tela.waitForIdle()
        tela.mainClock.advanceTimeBy(500)
        tela.waitForIdle()
    }

    fun contarTocaveis(texto: String) = tela.onAllNodes((comTexto(texto) or hasContentDescription(texto)) and hasClickAction()).fetchSemanticsNodes(false).size

    fun digitar(rotulo: String, texto: String) {
        tela.onAllNodes(hasSetTextAction() and hasText(rotulo, substring = true)).onFirst().performTextInput(texto)
        tela.waitForIdle()
    }

    private val campoDeValor = SemanticsMatcher("campo de valor") {
            SemanticsActions.SetText in it.config && it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.any { d -> d.startsWith("Valor") }
        }

    /** O campo de valor em dinheiro; [indice] quando há vários na tela. */
    fun digitarValor(digitos: String, indice: Int = 0) { tela.onAllNodes(campoDeValor)[indice].performTextInput(digitos); tela.waitForIdle() }
    fun trocarValor(digitos: String) { tela.onAllNodes(campoDeValor)[0].performTextReplacement(digitos); tela.waitForIdle() }

    /** Textos cortados e alvos de toque menores que 48 dp na tela como está agora. */
    fun problemasDeLayout(): List<String> {
        val d = tela.density.density; val r = mutableListOf<String>()
        fun nome(n: androidx.compose.ui.semantics.SemanticsNode) = (n.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } + n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text }).joinToString("/").take(40)
        tela.waitForIdle()
        val textos = tela.onAllNodes(SemanticsMatcher("texto") { SemanticsActions.GetTextLayoutResult in it.config && SemanticsActions.SetText !in it.config && SemanticsProperties.Heading !in it.config }, useUnmergedTree = true).fetchSemanticsNodes(false)
        val alvos = tela.onAllNodes(hasClickAction() and !hasSetTextAction()).fetchSemanticsNodes(false)
        tela.runOnUiThread {
            for (n in textos) {
                val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(l)
                val t = l.firstOrNull() ?: continue; val p = t.multiParagraph
                if (p.didExceedMaxLines || (0 until p.lineCount).any { t.isLineEllipsized(it) || p.getLineRight(it) - p.getLineLeft(it) > t.size.width + 2 }) r += "texto cortado: ${nome(n)}"
            }
            val h = tela.activity.window.decorView.height
            for (n in alvos) {
                val b = n.touchBoundsInRoot
                if (b.top > 80 * d && b.bottom < h - 90 * d && (b.width / d < 47f || b.height / d < 47f)) r += "alvo ${(b.width / d).toInt()}x${(b.height / d).toInt()}: ${nome(n)}"
            }
        }
        return r.distinct()
    }

    /** Grava a tela em -Pfotos=<pasta>; sem a opção, só confere que a tela desenha. */
    @OptIn(ExperimentalRoborazziApi::class)
    fun foto(nome: String) {
        tela.waitForIdle()
        val pasta = System.getProperty("fotos").orEmpty()
        if (pasta.isEmpty()) return
        captureScreenRoboImage(File(pasta, "$nome.png").path)
    }
}
