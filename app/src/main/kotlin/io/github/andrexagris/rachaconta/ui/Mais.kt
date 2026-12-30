package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.opendesign.OdEspacos
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Mais: gastos recorrentes, lembrete, cobranças, arquivos, Aparência (do Open Design) e Sobre. */
@Composable
fun TelaMais(d: Dados, prefs: OdPreferencias, aoMudarPrefs: (OdPreferencias) -> Unit, nav: Nav, barra: @Composable () -> Unit) {
    val ultimo by nav.vm.ultimoBackup.collectAsStateWithLifecycle()

    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) nav.vm.exportar(uri) }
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
            OdLinhaAcao("Importar rolê recebido", { abrir.launch(arrayOf("*/*")) }, icone = Icones.Abrir, descricao = "Abre um arquivo .rachaconta que alguém te mandou. Você vê uma prévia antes.")
            OdLinhaAcao("Exportar dados", {
                exportar.launch("racha-conta-" + SimpleDateFormat("dd-MM-yyyy", Locale.forLanguageTag("pt-BR")).format(Date()) + ".zip")
            }, icone = Icones.Salvar, descricao = "Salva tudo num arquivo, com as fotos, para guardar ou levar a outro celular. " + if (ultimo == 0L) "Nenhum backup feito ainda." else "Último: ${quando(ultimo)}." + novosDesde(d, ultimo))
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

/** Quantos lançamentos têm data depois do último backup: o que se perderia com o celular. */
fun novosDesde(d: Dados, ultimo: Long): String = d.lancamentos.count { it.dataHora > ultimo }.let { n -> if (n == 0) "" else " Depois dele, ${plural(n, "lançamento novo", "lançamentos novos")}." }

private const val TEMPO_DESFAZER = 30_000L

/** Confirmação antes de trocar todos os dados pelos de um backup. */
@Composable
fun ConfirmarBackup(d: Dados, nav: Nav) {
    val lido by nav.vm.backup.collectAsStateWithLifecycle()
    val importado by nav.vm.importado.collectAsStateWithLifecycle()
    LaunchedEffect(importado) {
        val feito = importado ?: return@LaunchedEffect
        nav.voltarAoInicio()
        nav.toasts.mostrar(
            "Dados importados." + when (feito.fotosFaltando) { 0 -> ""; 1 -> " 1 foto não pôde ser lida."; else -> " ${feito.fotosFaltando} fotos não puderam ser lidas." },
            acao = "Desfazer", aoAgir = { nav.vm.desfazerImportacao() }, duracaoMs = TEMPO_DESFAZER,
        )
        // Se a tela girar antes, o aviso volta com o Desfazer.
        delay(TEMPO_DESFAZER); nav.vm.esquecerImportacao()
    }
    val x = lido ?: return
    val b = x.b; val fotos = b.fotosUsadas().size
    OdDialogo(
        "Substituir todos os dados?",
        "O arquivo tem ${plural(b.pessoas.size, "pessoa", "pessoas")}, ${plural(b.eventos.size, "evento", "eventos")}, ${plural(b.lancamentos.size, "lançamento", "lançamentos")}" +
            (if (fotos > 0) " e ${plural(fotos, "foto", "fotos")}" else "") + ". Eles entram no lugar dos dados atuais (${plural(d.pessoas.size, "pessoa", "pessoas")} e ${plural(d.lancamentos.size, "lançamento", "lançamentos")}). Dá para desfazer logo depois.",
        "Substituir", { nav.vm.importar(x) },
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
        OdLinhaContador("Prazo em dias", p, { mudar(it) }, Modifier.padding(horizontal = OdEspacos.e4, vertical = OdEspacos.e2), descricao = "Segure para mudar de 10 em 10", min = 1, max = Lembrete.MAX_DIAS)
        if (!pode) OdLinhaAcao("As notificações estão desligadas", {
            try { contexto.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName)) }
            catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Ligue em Configurações do Android, Apps, Racha Conta.", OdTipoToast.Info) }
        }, icone = OdIcones.Aviso, descricao = "Toque para ligar. Sem elas, a idade da dívida aparece só no Início.")
    }
}
