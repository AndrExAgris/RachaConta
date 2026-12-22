package io.github.andrexagris.rachaconta.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdLinhaConfig
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaConfiguracoes
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdToasts
import io.github.andrexagris.rachaconta.BuildConfig

@Composable
fun TelaMais(prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, toasts: OdToasts, barra: @Composable () -> Unit) {
    OdTelaConfiguracoes(prefs, aoMudarPrefs, toasts = toasts, barraInferior = barra) {
        OdGrupoConfig("Sobre") {
            OdLinhaConfig("Idealização e design", descricao = "André")
            OdLinhaConfig("Programação", descricao = "Claude Code")
            OdLinhaConfig("Versão") { Text(BuildConfig.VERSION_NAME, style = OdTema.tipografia.ui) }
            OdLinhaConfig("Licença", descricao = "GPL-3.0: código aberto, sem anúncios e sem coleta de dados")
        }
    }
}
