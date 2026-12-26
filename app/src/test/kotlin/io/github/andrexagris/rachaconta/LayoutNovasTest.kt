package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Arquivos
import io.github.andrexagris.rachaconta.dados.EstadoApp
import io.github.andrexagris.rachaconta.dados.Lembrete
import io.github.andrexagris.rachaconta.dados.Fotos
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.paraArquivo
import io.github.andrexagris.rachaconta.dados.paraDados
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** As telas de gastos recorrentes, foto, exportar, importar e lembrete: nada cortado e todo alvo com pelo menos 48 dp. */
abstract class LayoutNovas(private val prefixo: String) : BaseTelas() {
    private val app get() = RuntimeEnvironment.getApplication()
    private val achados = mutableListOf<String>()
    private fun ver(nome: String) { achados += problemasDeLayout().map { "$nome: $it" }; foto("$prefixo-$nome") }
    private fun conferir() = assertEquals("", achados.joinToString("\n"))

    @Test fun opcionaisDoGasto() {
        val nome = Fotos.guardar(app) { imagemDeTeste(900, 1200).inputStream() }
        abrir(Exemplo.cheio.let { b -> b.copy(lancamentos = b.lancamentos.map { if (it.id == 2L) it.copy(foto = nome, observacao = "Faltou a gorjeta, que o Bruno pagou em dinheiro na saída do restaurante") else it }) })
        tocar("Histórico"); tocar("Açaí"); tocar("Repetir"); tocar("Outro"); tocar("Sem fim", true, indice = 0); tocar("Cancelar")
        esperar("miniatura") { contarTocaveis("Foto do gasto") > 0 }; ver("opcionais"); tocar("Foto do gasto"); esperar { existe("Fechar") }; ver("foto"); conferir()
    }

    @Test fun recorrentes() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(3))); tocar("Mais"); tocar("Gastos recorrentes"); ver("recorrentes-vazio"); tocar("Novo gasto")
        digitar("Título", "Internet da casa da praia"); digitarValor("9000"); tocar("Eu"); tocar("Todos"); tocar("Repetir"); tocar("Salvar"); esperar { existe("próximo em", true) }; ver("recorrentes")
        tocar("Internet da casa da praia"); esperar { existe("Próximo lançamento") }; ver("recorrente"); conferir()
    }

    @Test fun exportarELembrete() {
        abrir(Exemplo.cheio); tocar("Mais"); tocar("Lembrar de dívida antiga"); esperar { existe("Prazo em dias") }; ver("lembrete"); Lembrete.mudar(app, null)
        tocar("Início"); tocar("Churrasco", true); tocar("Exportar ou mandar o rolê"); tocar("Arquivo"); ver("exportar"); conferir()
    }

    @Test fun importar() {
        abrir(Exemplo.backup(Exemplo.pessoas.take(4)))
        val r = Exemplo.cheio.comSobrasGravadas().paraDados().paraArquivo(2, "c", "André"); val f = File(app.cacheDir, "chegou"); f.outputStream().use { Arquivos.escreverRole(app, r, it) }
        val vm = androidx.lifecycle.ViewModelProvider(tela.activity)[EstadoApp::class.java]; tela.runOnUiThread { vm.abrirArquivo(android.net.Uri.fromFile(f)) }
        esperar { existe("Importar rolê") }; ver("importar"); tocar("Diego Albuquerque", indice = 1); esperar { existe("Pessoa nova") }; ver("importar-quem"); conferir()
    }
}

/** Tela estreita com a fonte do sistema grande. */
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f)
class LayoutNovasGrandeTest : LayoutNovas("grande")

/** Celular deitado. */
@Config(sdk = [35], qualifiers = "w832dp-h384dp-land-xhdpi")
class LayoutNovasDeitadoTest : LayoutNovas("deitado")
