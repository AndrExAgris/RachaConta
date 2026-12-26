package io.github.andrexagris.rachaconta.dados

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * As fotos dos gastos: arquivos JPEG na pasta particular do app, com nome único que nunca é reaproveitado. O banco guarda
 * só o nome. Apagar um gasto não apaga a foto na hora (dá para desfazer): [limpar] tira as que sobraram ao abrir o app.
 */
object Fotos {
    /** Lado maior da foto guardada: dá para ler um cupom fiscal ampliando. */
    const val LADO = 1600
    /** Tamanho que a compressão procura não passar. */
    const val ALVO = 450_000
    /** Maior foto aceita num arquivo recebido. */
    const val MAX_ARQUIVO = 5_000_000
    /** Maior imagem de origem, em pixels (uma câmera de 200 MP passa). */
    private const val MAX_PIXELS = 220_000_000L
    private const val UM_DIA = 86_400_000L
    private val NOME = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.jpg")

    fun nomeValido(nome: String) = NOME.matches(nome)
    fun nomeNovo() = "${UUID.randomUUID()}.jpg"
    fun pasta(contexto: Context) = File(contexto.filesDir, "fotos").apply { mkdirs() }
    fun arquivo(contexto: Context, nome: String) = File(pasta(contexto), nome)

    /** Reduz, endireita e comprime a imagem, e guarda. Sai sem os metadados (local onde foi tirada). Devolve o nome. */
    fun guardar(contexto: Context, abrir: () -> InputStream?): String {
        val jpeg = comprimir(abrir) ?: throw IllegalArgumentException("Não deu para ler essa imagem.")
        return gravar(contexto, jpeg)
    }

    fun gravar(contexto: Context, jpeg: ByteArray): String {
        val nome = nomeNovo()
        val meio = File(pasta(contexto), "$nome.tmp")
        try { meio.writeBytes(jpeg); if (!meio.renameTo(arquivo(contexto, nome))) throw SemEspaco() } catch (e: IOException) { throw SemEspaco() } finally { meio.delete() }
        return nome
    }

    /** A imagem reduzida em JPEG, ou null se não for uma imagem que o Android abre. */
    fun comprimir(abrir: () -> InputStream?): ByteArray? = try {
        val reduzida = reduzir(abrir, LADO)
        if (reduzida == null) null else {
            var saida = ByteArray(0)
            for (qualidade in listOf(80, 65, 50)) {
                saida = ByteArrayOutputStream().also { reduzida.compress(Bitmap.CompressFormat.JPEG, qualidade, it) }.toByteArray()
                if (saida.size <= ALVO) break
            }
            reduzida.recycle()
            saida
        }
    } catch (e: OutOfMemoryError) { null } catch (e: Exception) { null }

    private fun reduzir(abrir: () -> InputStream?, lado: Int): Bitmap? {
        val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        abrir()?.use { BitmapFactory.decodeStream(it, null, medida) } ?: medida
        val (w, h) = medida.outWidth to medida.outHeight
        if (w <= 0 || h <= 0 || w.toLong() * h > MAX_PIXELS) return null
        val opcoes = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(w, h) / (inSampleSize * 2) >= lado) inSampleSize *= 2 }
        val lida = abrir()?.use { BitmapFactory.decodeStream(it, null, opcoes) } ?: return null
        val giro = try { abrir()?.use { orientacao(ExifInterface(it)) } } catch (e: Exception) { null } ?: Matrix()
        val escala = minOf(1f, lado.toFloat() / maxOf(lida.width, lida.height))
        giro.postScale(escala, escala)
        // Fundo branco: uma imagem transparente (recorte, print) ficaria preta no JPEG.
        val area = android.graphics.RectF(0f, 0f, lida.width.toFloat(), lida.height.toFloat()).also { giro.mapRect(it) }
        giro.postTranslate(-area.left, -area.top)
        val saida = Bitmap.createBitmap(maxOf(1, Math.round(area.width())), maxOf(1, Math.round(area.height())), Bitmap.Config.ARGB_8888)
        Canvas(saida).apply { drawColor(Color.WHITE); drawBitmap(lida, giro, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
        lida.recycle()
        return saida
    }

    private fun orientacao(e: ExifInterface): Matrix = Matrix().apply {
        when (e.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }

    /** Lê uma foto guardada para mostrar, reduzida para caber em [lado]. */
    fun ler(contexto: Context, nome: String, lado: Int): Bitmap? = try {
        val arq = arquivo(contexto, nome).path
        val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(arq, it) }
        BitmapFactory.decodeFile(arq, BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(medida.outWidth, medida.outHeight) / (inSampleSize * 2) >= lado) inSampleSize *= 2 })
    } catch (e: OutOfMemoryError) { null }

    /** Apaga as fotos que nenhum gasto usa e que têm mais de um dia (uma mais nova pode ser de um gasto ainda não salvo). */
    fun limpar(contexto: Context, usadas: Set<String>, agora: Long = System.currentTimeMillis()) {
        pasta(contexto).listFiles().orEmpty().filter { it.name !in usadas && agora - it.lastModified() > UM_DIA }.forEach { it.delete() }
    }
}

/** Não deu para gravar uma foto: o que estava sendo feito para, em vez de seguir sem ela. */
class SemEspaco : IllegalArgumentException("Falta espaço no celular para guardar as fotos.")

/** Os nomes de todas as fotos em uso. */
fun Backup.fotosUsadas(): Set<String> = (lancamentos.mapNotNull { it.foto } + recorrencias.mapNotNull { it.foto }).toSet()
