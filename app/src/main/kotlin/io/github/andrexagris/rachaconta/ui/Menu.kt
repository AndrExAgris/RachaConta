package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.odSombra

/**
 * Menu flutuante: as mesmas escolhas de uma folha inferior do Open Design, mas num cartão um pouco abaixo do meio da
 * tela, longe do fundo, para o dedo não tampar o que se está lendo. Superfície elevada, raio flutuante, sombra de
 * menu e o véu do modal; fecha tocando fora ou com Voltar. Aceita OdItemFolha, OdLinhaOpcao e outras linhas.
 * Candidato a entrar no Open Design (ver PENDENCIAS.md).
 */
@Composable
fun MenuFlutuante(aoFechar: () -> Unit, titulo: String? = null, descricao: String? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.flutuante)
    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(c.sobreposicaoModal)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = aoFechar),
        ) {
            val alturaMax = maxHeight * 0.7f
            Column(
                Modifier
                    // Um pouco abaixo do meio da tela.
                    .align(BiasAlignment(0f, 0.2f))
                    .padding(horizontal = OdEspacos.e4)
                    .widthIn(max = 560.dp).fillMaxWidth().heightIn(max = alturaMax)
                    .odSombra(OdTema.sombras.menu, forma)
                    .background(c.superficieElevada, forma)
                    // Toques dentro do cartão não fecham o menu.
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .verticalScroll(rememberScrollState())
                    .padding(OdEspacos.e4),
            ) {
                if (titulo != null) Text(titulo, style = OdTema.tipografia.uiTitulo, color = c.texto, modifier = Modifier.semantics { heading() })
                if (descricao != null) Text(descricao, style = OdTema.tipografia.ui, color = c.texto2, modifier = Modifier.padding(top = OdEspacos.e1))
                if (titulo != null || descricao != null) Box(Modifier.size(OdEspacos.e3))
                conteudo()
            }
        }
    }
}
