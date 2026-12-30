package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Pedido
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import io.github.andrexagris.opendesign.OpenDesignTema
import io.github.andrexagris.opendesign.rememberOdPreferencias
import io.github.andrexagris.rachaconta.dados.EstadoApp
import io.github.andrexagris.rachaconta.ui.App

/** As ações de res/xml/atalhos.xml. */
const val ATALHO_GASTO = "io.github.andrexagris.rachaconta.NOVO_GASTO"
const val ATALHO_PAGAMENTO = "io.github.andrexagris.rachaconta.NOVO_PAGAMENTO"

class MainActivity : ComponentActivity() {
    private val vm: EstadoApp by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Fundo padrão: cinza neutro (OdFundo.Cinza); Ardósia e OLED ficam em Mais > Aparência.
            var prefs by rememberOdPreferencias()
            OpenDesignTema(prefs) { App(prefs, aoMudarPrefs = { prefs = it }) }
        }
        // O app não tem login nem senha: nenhum campo deve acionar o preenchimento automático (gerenciador de senhas).
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        // Ao girar a tela, o mesmo pedido chega de novo: só vale o primeiro.
        if (savedInstanceState == null) receber(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); receber(intent) }

    /** Alguém tocou num rolê recebido, ou o compartilhou com o Racha Conta. */
    private fun receber(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        // Atalhos do ícone do app (segurar o ícone): direto no formulário.
        when (intent.action) { ATALHO_GASTO -> { vm.pedir(Pedido.GASTO); return }; ATALHO_PAGAMENTO -> { vm.pedir(Pedido.PAGAMENTO); return } }
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return
        // Só conteúdo entregue por outro app: um caminho de arquivo poderia apontar para dentro deste.
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) vm.abrirArquivo(uri)
    }

    override fun onResume() { super.onResume(); vm.lancarRecorrentes() }
}
