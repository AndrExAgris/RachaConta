package io.github.andrexagris.rachaconta

import android.graphics.BitmapFactory
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.dados.comSobrasGravadas
import io.github.andrexagris.rachaconta.dados.paraDados
import io.github.andrexagris.rachaconta.logica.LancamentoRelatorio
import io.github.andrexagris.rachaconta.ui.DesenhoRole
import io.github.andrexagris.rachaconta.ui.relatorio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class RelatorioTest {
    private val d = Exemplo.cheio.copy(lancamentos = Exemplo.cheio.lancamentos.map { if (it.id == 7L) it.copy(observacao = "2 kg de picanha e o resto de frango") else it }).comSobrasGravadas().paraDados()
    private val r = d.relatorio(d.eventoPorId.getValue(2), "André")

    @Test fun contasDoRelatorioFecham() {
        assertEquals(51500L, r.total); assertEquals(24000L, r.totalPendente); assertEquals(27500L, r.pessoas.sumOf { it.parte }); for (p in r.pessoas) assertEquals(p.nome, p.saldo, p.pagou - p.parte)
        assertEquals(27500L, r.pessoas.sumOf { it.pagou }) // o restaurante está em aberto
        assertEquals(0L, r.pessoas.sumOf { it.saldo }); assertEquals(r.pessoas.filter { it.saldo > 0 }.sumOf { it.saldo }, r.acerto.sumOf { it.second }); assertEquals(1, r.pendentes)
        assertTrue(r.pessoas.any { it.nome == "André" } && r.pessoas.none { it.nome == "Eu" }); assertTrue(r.lancamentos.first { it.titulo == "Carne" }.detalhe.endsWith("André pagou · dividido entre todos"))
        assertTrue(r.lancamentos.first { it.titulo == "Restaurante" }.detalhe.contains("Ainda não pago · dividido entre Ana, André e Bruno"))
    }

    /** Com um pagamento no meio do rolê, os números de cada pessoa ainda explicam o saldo dela. */
    @Test fun pagamentoApareceNaContaDeCadaPessoa() {
        val b = Exemplo.cheio
        val x = b.copy(
            lancamentos = b.lancamentos + LancamentoEnt(99, "PAGAMENTO", "Pagamento", 2000, Exemplo.base, 2), pagadores = b.pagadores + PagadorEnt(99, 3, 2000), participacoes = b.participacoes + ParticipacaoEnt(99, 1, 2000),
        ).comSobrasGravadas().paraDados()
        val r = x.relatorio(x.eventoPorId.getValue(2), "André").pessoas.associateBy { it.nome }
        assertEquals(2000L, r.getValue("Bruno").acertou); assertEquals(-2000L, r.getValue("André").acertou); assertEquals(0L, r.getValue("Ana").acertou)
    }

    private fun guardar(nome: String, b: ByteArray) { val pasta = System.getProperty("fotos").orEmpty(); if (pasta.isNotEmpty()) File(pasta, nome).writeBytes(b) }

    @Test fun imagemTemOTamanhoDaTelaENaoPassaDoLimite() {
        fun imagem(x: DesenhoRole) = ByteArrayOutputStream().also { x.imagem(it) }.toByteArray()
        val b = imagem(DesenhoRole(r, DesenhoRole.LARGURA_IMAGEM, 24f)); guardar("role.png", b); assertEquals(1080, BitmapFactory.decodeByteArray(b, 0, b.size).width)
        fun comprido(n: Int) = DesenhoRole(r.copy(lancamentos = List(n) { LancamentoRelatorio("Gasto $it", "10/12/2026 · Ana pagou · dividido entre todos", null, 1000) }), DesenhoRole.LARGURA_IMAGEM, 24f)
        val m = BitmapFactory.Options().apply { inJustDecodeBounds = true }; imagem(comprido(110)).let { BitmapFactory.decodeByteArray(it, 0, it.size, m) }
        assertTrue("${m.outWidth}x${m.outHeight}", m.outHeight in 10_000..14_000 && m.outWidth in 720..1080); assertFalse(comprido(2000).cabeEmImagem)
    }

    @Test fun pdfEmFolhas() {
        // O PdfDocument do Android não funciona fora de um aparelho: aqui as folhas são desenhadas em imagens.
        val folhas = DesenhoRole(r).folhas(); assertEquals(1, folhas.size)
        val muitas = DesenhoRole(r.copy(lancamentos = List(60) { r.lancamentos[it % 3] })).folhas(); assertTrue("${muitas.size}", muitas.size in 3..5)
        for ((nome, f) in listOf("folha-1" to folhas[0], "folha-de-varias" to muitas[1])) {
            val b = android.graphics.Bitmap.createBitmap(1190, 1684, android.graphics.Bitmap.Config.RGB_565); android.graphics.Canvas(b).apply { drawColor(android.graphics.Color.WHITE); scale(2f, 2f); f(this) }
            guardar("$nome.png", ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
        }
        assertTrue(DesenhoRole(r.copy(nome = "Um nome comprido demais ".repeat(12), lancamentos = List(300) { LancamentoRelatorio("Título muito comprido ".repeat(14), "detalhe ".repeat(60), "obs\n".repeat(200), 99_999_999_999) })).folhas().size > 100)
    }
}
