package io.github.andrexagris.rachaconta.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rachaconta.dados.Fotos
import io.github.andrexagris.rachaconta.dados.pastaTemporaria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Endereço que outro app pode abrir, só para o arquivo dado. */
fun enderecoDe(contexto: android.content.Context, arquivo: File): Uri = FileProvider.getUriForFile(contexto, contexto.packageName + ".arquivos", arquivo)

/** A foto guardada, lida fora da linha da interface. O par diz se já terminou de ler (a foto pode não existir mais). */
@Composable
private fun lerFoto(nome: String, lado: Int): Pair<Bitmap?, Boolean> {
    val contexto = LocalContext.current
    val estado by produceState<Pair<Bitmap?, Boolean>>(null to false, nome, lado) { value = withContext(Dispatchers.IO) { Fotos.ler(contexto, nome, lado) } to true }
    return estado
}

/** A foto no formulário: miniatura que abre a foto inteira, trocar e tirar. */
@Composable
fun FotoDoGasto(nav: Nav, nome: String, aoTrocar: () -> Unit, aoTirar: () -> Unit, editavel: Boolean) {
    var aberta by rememberSaveable { mutableStateOf(false) }
    val (foto, leu) = lerFoto(nome, 256)
    val c = OdTema.cores; val forma = RoundedCornerShape(OdRaios.controle)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RotuloCampo("Foto")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(96.dp).clip(forma).background(c.superficieAlta, forma).border(1.dp, c.borda, forma)
                    .then(if (foto != null) Modifier.odClicavel({ aberta = true }, rotulo = "Ver a foto") else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (foto != null) Image(foto.asImageBitmap(), "Foto do gasto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else if (leu) Nota("Foto não encontrada")
            }
            if (editavel) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OdBotao("Trocar foto", aoTrocar, tipo = OdTipoBotao.Contornado)
                OdBotao("Tirar foto do gasto", aoTirar, tipo = OdTipoBotao.Terciario)
            }
        }
    }
    if (aberta) VerFoto(nome) { aberta = false }
}

/** A foto na tela inteira; dois dedos ampliam e arrastam. */
@Composable
private fun VerFoto(nome: String, aoFechar: () -> Unit) {
    val (foto, leu) = lerFoto(nome, Fotos.LADO)
    var escala by remember { mutableFloatStateOf(1f) }; var lugar by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(OdTema.cores.fundo).safeDrawingPadding()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp)).pointerInput(nome) {
                    detectTransformGestures { _, arrasto, zoom, _ ->
                        escala = (escala * zoom).coerceIn(1f, 5f)
                        val x = size.width * (escala - 1) / 2; val y = size.height * (escala - 1) / 2
                        lugar = Offset((lugar.x + arrasto.x).coerceIn(-x, x), (lugar.y + arrasto.y).coerceIn(-y, y))
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                if (foto != null) Image(
                    foto.asImageBitmap(), "Foto do gasto. Afaste dois dedos para ampliar.",
                    Modifier.fillMaxSize().graphicsLayer { scaleX = escala; scaleY = escala; translationX = lugar.x; translationY = lugar.y }, contentScale = ContentScale.Fit,
                )
                else if (leu) Nota("Foto não encontrada") else CircularProgressIndicator(color = OdTema.cores.primaria.cor)
            }
            OdBotao("Fechar", aoFechar, Modifier.fillMaxWidth().padding(16.dp))
        }
    }
}

/**
 * Tirar uma foto ou escolher uma da galeria, pelos apps do Android (sem permissão de câmera nem de ler as fotos). A imagem
 * escolhida fica em [chegando] enquanto é comprimida; [aoPronta] recebe o nome guardado, ou null se não deu para ler.
 */
@Composable
fun EscolherFoto(nav: Nav, aberto: Boolean, aoFechar: () -> Unit, chegando: String?, aoChegar: (String) -> Unit, aoPronta: (String?) -> Unit) {
    val contexto = LocalContext.current
    var daCamera by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tirou ->
        val arq = daCamera?.let { File(it) }
        if (tirou && arq != null && arq.length() > 0) aoChegar(enderecoDe(contexto, arq).toString())
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) aoChegar(uri.toString()) }

    LaunchedEffect(chegando) {
        val uri = chegando ?: return@LaunchedEffect
        val nome = nav.vm.guardarFoto(Uri.parse(uri))
        daCamera?.let { File(it).delete() }; daCamera = null
        if (nome == null) nav.toasts.mostrar("Não deu para ler essa imagem.", OdTipoToast.Erro)
        aoPronta(nome)
    }

    if (aberto) MenuFlutuante(aoFechar, titulo = "Foto do gasto") {
        OdItemFolha("Tirar foto", OdIcones.Somar, navega = true) {
            aoFechar()
            val arq = File(pastaTemporaria(contexto, "camera"), "${UUID.randomUUID()}.jpg")
            daCamera = arq.path
            try { camera.launch(enderecoDe(contexto, arq)) } catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Este celular não tem um app de câmera.", OdTipoToast.Erro) }
        }
        OdItemFolha("Escolher da galeria", OdIcones.Copiar, navega = true) {
            aoFechar()
            try { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Este celular não tem um app de fotos.", OdTipoToast.Erro) }
        }
    }
}
