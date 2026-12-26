package io.github.andrexagris.rachaconta.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.dados.arquivoParaMandar
import io.github.andrexagris.rachaconta.logica.Relatorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext

enum class FormatoRole(val nome: String, val extensao: String, val mime: String, val explica: String) {
    PDF("PDF", ".pdf", "application/pdf", "Resumo com quem pagou, a parte de cada um e o acerto, em folhas para ler ou imprimir."),
    IMAGEM("Imagem", ".png", "image/png", "O mesmo resumo numa imagem só, boa para mandar no grupo."),
    ARQUIVO("Arquivo", ".rachaconta", "application/octet-stream", "Para outra pessoa que usa o Racha Conta importar uma cópia do rolê, com as fotos. Depois disso, o que mudar em um celular não muda no outro. Telefones e a chave Pix não vão."),
}

/** O resumo do rolê para o PDF e a imagem. [meuNome]: como eu apareço (quem lê não sabe quem é "Eu"). */
fun Dados.relatorio(e: EventoEnt, meuNome: String) = Relatorio.de(
    eventosInfo.getValue(e.id), participantes[e.id].orEmpty(), lancamentosDoEvento(e.id),
    completos.values.mapNotNull { c -> c.l.observacao?.let { c.l.id to it } }.toMap(), ordem, { if (it == euId) meuNome else nome(it) }, ::data,
)

private suspend fun gerar(contexto: Context, nav: Nav, d: Dados, e: EventoEnt, formato: FormatoRole, meuNome: String): File {
    if (formato == FormatoRole.ARQUIVO) return nav.vm.gerarRole(e.id, meuNome)
    return withContext(Dispatchers.Default) {
        val r = d.relatorio(e, meuNome); val arq = arquivoParaMandar(contexto, e.nome, formato.extensao)
        arq.outputStream().buffered().use { saida ->
            if (formato == FormatoRole.PDF) DesenhoRole(r).pdf(saida)
            else DesenhoRole(r, DesenhoRole.LARGURA_IMAGEM, 24f).let { require(it.cabeEmImagem) { "Este rolê é comprido demais para uma imagem. Use o PDF." }; it.imagem(saida) }
        }
        arq
    }
}

private fun mandar(contexto: Context, arq: File, mime: String) {
    val uri = enderecoDe(contexto, arq)
    contexto.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri(arq.name, uri) },
            "Mandar o rolê por",
        ),
    )
}

/** Mandar ou salvar o rolê em PDF, imagem ou arquivo para outro celular. */
@Composable
fun MenuExportar(d: Dados, nav: Nav, e: EventoEnt, aoFechar: () -> Unit) {
    val contexto = LocalContext.current; val escopo = rememberCoroutineScope()
    val guarda = remember { contexto.getSharedPreferences("exportar", Context.MODE_PRIVATE) }
    var formato by rememberSaveable { mutableStateOf(FormatoRole.PDF) }
    // Quem deixou o próprio nome como "Eu" precisa dizer como aparece para os outros. Fica guardado.
    val pedirNome = d.eu?.nome.equals("Eu", ignoreCase = true)
    var nome by rememberSaveable { mutableStateOf(if (pedirNome) guarda.getString("nome", "").orEmpty() else d.eu?.nome.orEmpty()) }
    var gerando by remember { mutableStateOf(false) }
    val nomeRepetido = nome.isNotBlank() && d.pessoas.any { !it.eu && it.nome.trim().equals(nome.trim(), ignoreCase = true) }
    val pronto = nome.isNotBlank() && !nome.trim().equals("Eu", ignoreCase = true) && !nomeRepetido

    fun fazer(ateOFim: Boolean = false, depois: suspend (File) -> Unit) {
        if (gerando) return
        gerando = true
        if (pedirNome) guarda.edit().putString("nome", nome.trim()).apply()
        escopo.launch(if (ateOFim) NonCancellable else EmptyCoroutineContext) {
            try { depois(gerar(contexto, nav, d, e, formato, nome.trim())); aoFechar() }
            catch (x: CancellationException) { throw x }
            catch (x: IllegalArgumentException) { nav.toasts.mostrar(x.message ?: "Não deu para gerar o arquivo.", OdTipoToast.Erro); aoFechar() }
            catch (x: Exception) { nav.toasts.mostrar("Não deu para gerar o arquivo. Confira se há espaço no celular.", OdTipoToast.Erro); aoFechar() }
            catch (x: OutOfMemoryError) { nav.toasts.mostrar("Faltou memória para gerar o arquivo. Tente o PDF.", OdTipoToast.Erro); aoFechar() }
            finally { gerando = false }
        }
    }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(formato.mime)) { uri ->
        // Girar a tela no meio não deixa o arquivo salvo pela metade.
        if (uri != null) fazer(ateOFim = true) { arq ->
            withContext(Dispatchers.IO) { (contexto.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).use { s -> arq.inputStream().use { it.copyTo(s) } } }
            nav.vm.avisar("Arquivo salvo.")
        }
    }

    MenuFlutuante(aoFechar, titulo = "Exportar ${e.nome}") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OdSegmentado(FormatoRole.entries.map { it to it.nome }, formato, { if (!gerando) formato = it })
            Nota(formato.explica)
            if (pedirNome) CampoTexto(
                nome, { nome = it.take(60) }, "Seu nome no arquivo", dica = "Como seus amigos te chamam",
                erro = if (nomeRepetido) "Já existe alguém com esse nome no app" else if (nome.trim().equals("Eu", ignoreCase = true)) "Quem receber não vai saber quem é \"Eu\"" else null,
            )
            DoisBotoes(
                { m -> OdBotao("Compartilhar", { fazer { mandar(contexto, it, formato.mime) } }, m, tipo = OdTipoBotao.Primario, habilitado = pronto && !gerando, carregando = gerando) },
                { m -> OdBotao("Salvar no celular", { salvar.launch(arquivoParaMandar(contexto, e.nome, formato.extensao).name) }, m, tipo = OdTipoBotao.Contornado, habilitado = pronto && !gerando) },
            )
            if (d.pendentesDoEvento(e.id).isNotEmpty()) Nota("Há gastos em aberto: eles aparecem na lista, mas não entram nas contas de cada um.", OdTema.cores.aviso.texto)
        }
    }
}
