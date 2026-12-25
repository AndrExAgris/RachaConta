package io.github.andrexagris.rachaconta

import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** Tela estreita com a fonte do sistema grande: nada cortado, e todo alvo de toque com pelo menos 48 dp. */
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f)
class LayoutTest : BaseTelas() {
    private val achados = mutableListOf<String>()
    private fun ver(nome: String) { achados += problemasDeLayout().map { "$nome: $it" }; foto("grande-$nome") }
    private fun conferir() = assertEquals("", achados.joinToString("\n"))

    @Test fun formularios() {
        abrir(Exemplo.cheio); ver("inicio"); tocar("Novo lançamento"); ver("menu"); tocar("Gasto"); ver("gasto-vazio"); digitar("Título", "Uber"); digitarValor("1234567")
        tocar("Eu"); tocar("Mesmos de", true); ver("gasto"); tocar("Partes"); tocar("Data e hora", true); tela.runOnUiThread { tela.activity.onBackPressedDispatcher.onBackPressed() }
        conferir()
    }

    @Test fun evento() {
        abrir(Exemplo.cheio); tocar("Churrasco", true); ver("evento"); tocar("Participantes"); ver("participantes"); tocar("Pronto"); tocar("Acerto"); ver("acerto")
        tocar("Já pagou"); ver("confirmar"); conferir()
    }

    @Test fun pessoasEMais() {
        abrir(Exemplo.cheio); tocar("Mais"); ver("mais"); tocar("Pessoas"); ver("pessoas"); tocar("Ana", true); ver("pessoa"); tocar("Cobrar", true); ver("cobrar"); conferir()
    }

    @Test fun acertoEHistorico() {
        abrir(Exemplo.cheio); tocar("Acertar contas"); ver("acerto-geral"); tocar("Voltar"); tocar("Histórico"); ver("historico"); tocar("Voltar")
        tocar("Novo lançamento"); tocar("Pagamento"); ver("pagamento"); tocar("Ana deve a você"); ver("pagamento-cheio"); conferir()
    }
}
