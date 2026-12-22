package io.github.andrexagris.rachaconta

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.opendesign.rememberOdPreferencias
import io.github.andrexagris.rachaconta.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Fundo padrão: cinza neutro (OdFundo.Cinza); Ardósia e OLED ficam em Mais > Aparência.
            var prefs by rememberOdPreferencias()
            OpenDesignTema(prefs) { App(prefs, aoMudarPrefs = { prefs = it }) }
        }
        // O app não tem login nem senha: nenhum campo deve acionar o preenchimento automático (gerenciador de senhas).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }
}
