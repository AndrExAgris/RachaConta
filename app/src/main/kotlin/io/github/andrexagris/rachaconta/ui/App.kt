package io.github.andrexagris.rachaconta.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OdBarraInferior
import io.github.andrexagris.opendesign.OdDestino
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.rememberOdToasts

@Composable
fun App(prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit) {
    var aba by rememberSaveable { mutableStateOf("inicio") }
    val toasts = rememberOdToasts()
    val barra = @Composable {
        OdBarraInferior(
            listOf(
                OdDestino("pessoas", "Pessoas", OdIcones.Usuarios),
                OdDestino("inicio", "Início", OdIcones.Inicio, OdIcones.InicioCheio),
                OdDestino("mais", "Mais", OdIcones.Mais, OdIcones.MaisCheio),
            ),
            aba, { aba = it },
        )
    }
    when (aba) {
        "mais" -> TelaMais(prefs, aoMudarPrefs, toasts, barra)
        else -> OdTelaApp(if (aba == "inicio") "Racha Conta" else "Pessoas", toasts = toasts, barraInferior = barra) { p ->
            OdColuna(p) { OdVazio(OdIcones.Usuarios, "Nada por aqui ainda", "Adicione um amigo para começar.") }
        }
    }
}
