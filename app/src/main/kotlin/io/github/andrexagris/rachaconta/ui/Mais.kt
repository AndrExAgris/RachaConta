package io.github.andrexagris.rachaconta.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.andrexagris.opendesign.OdLinhaContador
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.rachaconta.dados.Lembrete
import io.github.andrexagris.rachaconta.dados.fotosUsadas
import io.github.andrexagris.rachaconta.dados.repeticao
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Mais: gastos recorrentes, lembrete, cobranças, arquivos, Aparência (do Open Design) e Sobre. */
@Composable
fun TelaMais(d: Dados, prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, nav: Nav, barra: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val guarda = remember { contexto.getSharedPreferences("backup", android.content.Context.MODE_PRIVATE) }
    var ultimo by remember { mutableStateOf(guarda.getLong("ultimo", 0L)) }

    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            try {
                nav.vm.exportar(uri)
                ultimo = System.currentTimeMillis(); guarda.edit().putLong("ultimo", ultimo).apply()
                nav.toasts.mostrar("Backup salvo.")
            } catch (e: Exception) {
                nav.toasts.mostrar("Não deu para salvar o backup nesse lugar.", OdTipoToast.Erro)
            }
        }
    }
    // Qualquer tipo de arquivo: cada app guarda o .rachaconta com um tipo diferente. O conteúdo é conferido ao abrir.
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) nav.vm.abrirArquivo(uri) }

    OdTelaConfiguracoes(prefs, aoMudarPrefs, toasts = nav.toasts, barraInferior = barra) {
        OdGrupoConfig("Gastos") {
            val n = d.recorrencias.values.count { !it.r.pausada && it.r.repeticao().proxima(it.r.feitas) != null }
            OdLinhaAcao("Gastos recorrentes", { nav.abrir(Tela.Recorrentes) }, icone = OdIcones.Refazer, descricao = if (d.recorrencias.isEmpty()) "Aluguel, internet, assinaturas: entram sozinhos na data." else plural(n, "ativo", "ativos"))
        }
        OdGrupoConfig("Cobranças") {
            OdLinhaAcao("Minha chave Pix", { nav.abrir(Tela.ChavePix()) }, descricao = d.eu?.pix ?: "Não cadastrada. Vai no fim das mensagens de cobrança.")
            LembreteDeDivida(nav)
        }
        OdGrupoConfig("Arquivos") {
            OdLinhaAcao("Importar rolê recebido", { abrir.launch(arrayOf("*/*")) }, icone = OdIcones.Usuarios, descricao = "Abre um arquivo .rachaconta que alguém te mandou. Você vê uma prévia antes.")
            OdLinhaAcao("Exportar dados", {
                exportar.launch("racha-conta-" + SimpleDateFormat("dd-MM-yyyy", Locale.forLanguageTag("pt-BR")).format(Date()) + ".zip")
            }, icone = OdIcones.Copiar, descricao = "Salva tudo num arquivo, com as fotos, para guardar ou levar a outro celular. " + if (ultimo == 0L) "Nenhum backup feito ainda." else "Último: ${quando(ultimo)}.")
            OdLinhaAcao("Importar dados", { abrir.launch(arrayOf("*/*")) },
                icone = OdIcones.Restaurar, descricao = "Substitui todos os dados pelos de um backup.")
        }
        OdGrupoConfig("Sobre") {
            OdLinhaConfig("Idealização e design", descricao = "André")
            OdLinhaConfig("Programação", descricao = "Claude Code")
            OdLinhaConfig("Versão") { Text(BuildConfig.VERSION_NAME, style = OdTema.tipografia.ui) }
            OdLinhaConfig("Licença", descricao = "GPL-3.0. Código aberto, sem anúncios e sem coleta de dados.")
        }
    }
}

/** Confirmação antes de trocar todos os dados pelos de um backup. */
@Composable
fun ConfirmarBackup(d: Dados, nav: Nav) {
    val lido by nav.vm.backup.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    var importando by remember { mutableStateOf(false) }
    val x = lido ?: return
    if (importando) return
    val b = x.b; val fotos = b.fotosUsadas().size
    OdDialogo(
        "Substituir todos os dados?",
        "O arquivo tem ${plural(b.pessoas.size, "pessoa", "pessoas")}, ${plural(b.eventos.size, "evento", "eventos")}, ${plural(b.lancamentos.size, "lançamento", "lançamentos")}" +
            (if (fotos > 0) " e ${plural(fotos, "foto", "fotos")}" else "") + ". Eles entram no lugar dos dados atuais (${plural(d.pessoas.size, "pessoa", "pessoas")} e ${plural(d.lancamentos.size, "lançamento", "lançamentos")}). Dá para desfazer logo depois.",
        "Substituir",
        {
            importando = true
            escopo.launch {
                try {
                    val (antes, faltaram) = nav.vm.importar(x)
                    nav.voltarAoInicio()
                    nav.toasts.mostrar(
                        "Dados importados." + if (faltaram > 0) " ${plural(faltaram, "foto não pôde", "fotos não puderam")} ser lida${if (faltaram > 1) "s" else ""}." else "",
                        acao = "Desfazer", aoAgir = { escopo.launch { nav.vm.desfazerImportacao(antes) } }, duracaoMs = 30_000,
                    )
                } catch (e: Exception) {
                    nav.vm.descartarBackup()
                    nav.toasts.mostrar("O backup está danificado e não foi importado. Seus dados continuam como estavam.", OdTipoToast.Erro)
                } finally { importando = false }
            }
        },
        { nav.vm.descartarBackup() }, destrutivo = true,
    )
}

/** Liga o lembrete de dívida antiga e escolhe o prazo. Pede para notificar só ao ligar. */
@Composable
private fun LembreteDeDivida(nav: Nav) {
    val contexto = LocalContext.current
    var prazo by remember { mutableStateOf(Lembrete.prazo(contexto)) }
    var pode by remember { mutableStateOf(Lembrete.podeNotificar(contexto)) }
    LifecycleResumeEffect(Unit) { pode = Lembrete.podeNotificar(contexto); onPauseOrDispose {} }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { pode = Lembrete.podeNotificar(contexto) }
    fun mudar(dias: Int?) { prazo = dias; Lembrete.mudar(contexto, dias) }
    OdLinhaInterruptor("Lembrar de dívida antiga", prazo != null, { ligar ->
        mudar(if (ligar) 30 else null)
        if (ligar && !pode && Build.VERSION.SDK_INT >= 33) pedir.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }, descricao = "Avisa quando uma dívida entre você e alguém, na conta geral, passa do prazo. Vale para o que te devem e o que você deve.", icone = OdIcones.Notificacoes)
    prazo?.let { p ->
        OdLinhaContador("Prazo", p, { mudar(it) }, descricao = "dias; segure para mudar de 10 em 10", min = 1, max = Lembrete.MAX_DIAS)
        if (!pode) OdLinhaAcao("As notificações estão desligadas", {
            try { contexto.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName)) }
            catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Ligue em Configurações do Android, Apps, Racha Conta.", OdTipoToast.Info) }
        }, icone = OdIcones.Aviso, descricao = "Toque para ligar. Sem elas, a idade da dívida aparece só no Início.")
    }
}
