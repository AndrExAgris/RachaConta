package io.github.andrexagris.rachaconta

import android.app.Application
import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import io.github.andrexagris.rachaconta.dados.EstadoApp
import io.github.andrexagris.rachaconta.dados.Pedido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.xmlpull.v1.XmlPullParser

/** Os atalhos do ícone (segurar o ícone do app). */
class AtalhosTest : BaseTelas() {
    @Test fun atalhoAbreOFormulario() {
        abrir(Exemplo.cheio)
        val vm = ViewModelProvider(tela.activity)[EstadoApp::class.java]
        tela.runOnUiThread { vm.pedir(Pedido.GASTO) }; esperar { existe("Novo gasto") }
        tela.runOnUiThread { vm.pedir(Pedido.PAGAMENTO) }; esperar { existe("Novo pagamento") }
        assertEquals(null, vm.pedido.value)
    }

    /** O arquivo de atalhos precisa das mesmas ações que o app entende, e apontar para a tela que existe. */
    @Test fun acoesDoArquivoSaoAsDoApp() {
        val app: Application = RuntimeEnvironment.getApplication()
        val x = app.resources.getXml(R.xml.atalhos); val acoes = mutableListOf<String>(); val android = "http://schemas.android.com/apk/res/android"
        while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG && x.name == "intent") {
            acoes += x.getAttributeValue(android, "action")
            assertEquals(MainActivity::class.java.name, x.getAttributeValue(android, "targetClass"))
            assertEquals(app.packageName, x.getAttributeValue(android, "targetPackage"))
        }
        assertEquals(listOf(ATALHO_GASTO, ATALHO_PAGAMENTO), acoes)
        assertTrue(Intent(ATALHO_GASTO).action!!.startsWith(app.packageName))
    }
}
