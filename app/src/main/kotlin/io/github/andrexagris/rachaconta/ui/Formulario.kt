package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.background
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
    acoes: @Composable RowScope.() -> Unit = {}, conteudo: @Composable ColumnScope.() -> Unit,
) {
    OdTelaApp(
        titulo, aoVoltar = { nav.voltar() }, toasts = nav.toasts, acoes = acoes,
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
