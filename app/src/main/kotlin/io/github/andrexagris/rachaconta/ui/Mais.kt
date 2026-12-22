package io.github.andrexagris.rachaconta.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdGrupoConfig
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaAcao
import io.github.andrexagris.opendesign.OdLinhaConfig
import io.github.andrexagris.opendesign.OdPreferencias
import io.github.andrexagris.opendesign.OdTelaConfiguracoes
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.BuildConfig
import io.github.andrexagris.rachaconta.dados.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Mais: Aparência (do Open Design), Backup e Sobre. */
@Composable
fun TelaMais(d: Dados, prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, nav: Nav, barra: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var paraImportar by remember { mutableStateOf<Backup?>(null) }

    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            try {
                val texto = nav.vm.exportar()
                withContext(Dispatchers.IO) { contexto.contentResolver.openOutputStream(uri)?.use { it.write(texto.toByteArray()) } ?: error("sem arquivo") }
                nav.toasts.mostrar("Backup salvo.")
            } catch (e: Exception) {
                nav.toasts.mostrar("Não deu para salvar o backup nesse lugar.", OdTipoToast.Erro)
            }
        }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            try {
                val texto = withContext(Dispatchers.IO) { contexto.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } } ?: error("vazio")
                paraImportar = nav.vm.lerBackup(texto)
            } catch (e: IllegalArgumentException) {
                nav.toasts.mostrar(e.message ?: "Arquivo inválido.", OdTipoToast.Erro)
            } catch (e: Exception) {
                nav.toasts.mostrar("Não deu para abrir esse arquivo.", OdTipoToast.Erro)
            }
        }
    }

    OdTelaConfiguracoes(prefs, aoMudarPrefs, toasts = nav.toasts, barraInferior = barra) {
        OdGrupoConfig("Cobranças") {
            OdLinhaAcao("Minha chave Pix", { nav.abrir(Tela.ChavePix()) }, descricao = d.eu?.pix ?: "Não cadastrada. Vai no fim das mensagens de cobrança.")
        }
        OdGrupoConfig("Backup") {
            OdLinhaAcao("Exportar dados", {
                exportar.launch("racha-conta-" + SimpleDateFormat("dd-MM-yyyy", Locale.forLanguageTag("pt-BR")).format(Date()) + ".json")
            }, icone = OdIcones.Copiar, descricao = "Salva pessoas, eventos e lançamentos num arquivo JSON.")
            OdLinhaAcao("Importar dados", { importar.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                icone = OdIcones.Refazer, descricao = "Substitui todos os dados pelos do arquivo.")
        }
        OdGrupoConfig("Sobre") {
            OdLinhaConfig("Idealização e design", descricao = "André")
            OdLinhaConfig("Programação", descricao = "Claude Code")
            OdLinhaConfig("Versão") { Text(BuildConfig.VERSION_NAME, style = OdTema.tipografia.ui) }
            OdLinhaConfig("Licença", descricao = "GPL-3.0. Código aberto, sem anúncios e sem coleta de dados.")
        }
    }
    paraImportar?.let { b ->
        OdDialogo(
            "Substituir todos os dados?",
            "O arquivo tem ${plural(b.pessoas.size, "pessoa", "pessoas")}, ${plural(b.eventos.size, "evento", "eventos")} e ${plural(b.lancamentos.size, "lançamento", "lançamentos")}. Os dados atuais serão apagados. Exporte antes, se quiser guardá-los.",
            "Substituir",
            {
                paraImportar = null
                escopo.launch {
                    try { nav.vm.importar(b); nav.toasts.mostrar("Dados importados.") } catch (e: Exception) { nav.toasts.mostrar("O backup tem dados inconsistentes e não foi importado.", OdTipoToast.Erro) }
                }
            },
            { paraImportar = null }, destrutivo = true,
        )
    }
}
