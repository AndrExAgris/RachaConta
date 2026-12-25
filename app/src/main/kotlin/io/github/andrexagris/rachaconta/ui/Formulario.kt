package io.github.andrexagris.rachaconta.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OdDialogo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdMedidas
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao

/**
 * Tela de formulário: os campos rolam e o Salvar fica sempre à vista, logo acima do teclado, com uma linha dizendo o que
 * vai ser salvo ([resumo]). A área que rola termina na barra, para o campo em foco nunca ficar atrás dela.
 */
@Composable
fun TelaFormulario(
    titulo: String, nav: Nav, aoSalvar: (() -> Unit)?, habilitado: Boolean, resumo: String? = null,
    /** Tudo o que está preenchido, como texto: se mudou desde que a tela abriu, voltar pergunta antes de descartar. */
    preenchido: Any, acoes: @Composable RowScope.() -> Unit = {}, conteudo: @Composable ColumnScope.() -> Unit,
) {
    val agora = preenchido.toString()
    val aoAbrir = rememberSaveable { agora }
    var descartar by remember { mutableStateOf(false) }
    val mudou = aoSalvar != null && agora != aoAbrir
    BackHandler(enabled = mudou) { descartar = true }
    if (descartar) OdDialogo("Descartar o que foi preenchido?", null, "Descartar", { descartar = false; nav.voltar() }, { descartar = false }, cancelar = "Continuar preenchendo", destrutivo = true)
    OdTelaApp(
        titulo, aoVoltar = { if (mudou) descartar = true else nav.voltar() }, toasts = nav.toasts, acoes = acoes,
        barraInferior = {
            if (aoSalvar != null) Column(Modifier.fillMaxWidth().background(OdTema.cores.superficie).navigationBarsPadding()) {
                HorizontalDivider(thickness = OdMedidas.divisor, color = OdTema.cores.borda)
                Column(Modifier.padding(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e2), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                    if (resumo != null) Nota(resumo)
                    OdBotao("Salvar", aoSalvar, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, habilitado = habilitado)
                }
            }
        },
    ) { p -> Box(Modifier.padding(p)) { OdColuna(PaddingValues(0.dp), conteudo = conteudo) } }
}
