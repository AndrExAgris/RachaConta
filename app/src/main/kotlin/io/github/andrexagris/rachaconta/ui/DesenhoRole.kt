package io.github.andrexagris.rachaconta.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.andrexagris.rachaconta.logica.PessoaRelatorio
import io.github.andrexagris.rachaconta.logica.Relatorio
import io.github.andrexagris.rachaconta.logica.Valor
import java.io.OutputStream

/**
 * Desenha o resumo de um rolê em PDF (folhas A4) ou numa imagem comprida. Fundo claro, para ler e imprimir em qualquer
 * lugar. As medidas estão em pontos de uma folha A4; a imagem usa as mesmas, ampliadas.
 */
class DesenhoRole(private val r: Relatorio, private val largura: Float = 595f, private val margem: Float = 40f) {
    /** Um pedaço que não se parte entre duas folhas. [junto]: não fica sozinho no pé da folha (títulos). */
    private class Bloco(val altura: Float, val junto: Boolean = false, val desenhar: (Canvas, Float) -> Unit)

    private val util = largura - 2 * margem
    private val texto = Color.rgb(0x1C, 0x1C, 0x1C); private val fraco = Color.rgb(0x5C, 0x5C, 0x5C); private val linha = Color.rgb(0xD8, 0xD8, 0xD8)
    private val verde = Color.rgb(0x1B, 0x6E, 0x3C); private val laranja = Color.rgb(0xA8, 0x4A, 0x00)

    private fun pincel(tamanho: Float, cor: Int = texto, forte: Boolean = false, direita: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tamanho; color = cor; typeface = if (forte) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        if (direita) textAlign = Paint.Align.RIGHT
    }

    private fun quebrar(t: String, p: TextPaint, larguraTexto: Float, maxLinhas: Int = 40): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, larguraTexto.toInt().coerceAtLeast(1)).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setLineSpacing(0f, 1.1f).setMaxLines(maxLinhas).setEllipsize(TextUtils.TruncateAt.END).build()

    private fun Canvas.texto(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }
    private fun Canvas.base(p: Paint, t: String, x: Float, y: Float) = drawText(t, x, y - p.ascent(), p)

    private fun titulo(t: String) = Bloco(38f, junto = true) { c, y -> c.base(pincel(14f, forte = true), t, margem, y + 16f) }
    private fun nota(t: String): Bloco { val l = quebrar(t, pincel(10f, fraco), util); return Bloco(l.height + 8f) { c, y -> c.texto(l, margem, y) } }

    /** Texto à esquerda (com linhas menores embaixo) e um valor à direita, com um fio no fim. */
    private fun linha(principal: String, menores: List<String>, valor: String, corValor: Int = texto): Bloco {
        val pv = pincel(11.5f, corValor, forte = true, direita = true)
        val espaco = util - pv.measureText(valor) - 16f
        val a = quebrar(principal, pincel(11.5f), espaco, 6); val bs = menores.map { quebrar(it, pincel(9.5f, fraco), espaco, 20) }
        val alturaTexto = a.height + bs.sumOf { it.height + 2 }
        return Bloco(alturaTexto + 14f) { c, y ->
            c.texto(a, margem, y + 6f)
            var yb = y + 6f + a.height; for (b in bs) { c.texto(b, margem, yb + 2f); yb += b.height + 2f }
            c.base(pv, valor, largura - margem, y + 6f)
            c.drawLine(margem, y + alturaTexto + 13f, largura - margem, y + alturaTexto + 13f, Paint().apply { color = linha; strokeWidth = 0.6f })
        }
    }

    private fun acertos(p: PessoaRelatorio) = when { p.acertou > 0 -> " · já acertou ${Valor.formatar(p.acertou)}"; p.acertou < 0 -> " · já recebeu ${Valor.formatar(p.acertou)}"; else -> "" }
    private fun saldo(p: PessoaRelatorio) = when { p.saldo > 0 -> "recebe ${Valor.formatar(p.saldo)}"; p.saldo < 0 -> "deve ${Valor.formatar(p.saldo)}"; else -> "em dia" }

    private val blocos: List<Bloco> = buildList {
        val nome = quebrar(r.nome, pincel(22f, forte = true), util, 4); val total = "Total gasto: ${Valor.formatar(r.total)}"
        add(Bloco(nome.height + 48f) { c, y ->
            c.texto(nome, margem, y); c.base(pincel(11f, fraco), r.subtitulo, margem, y + nome.height + 5f); c.base(pincel(13f, forte = true), total, margem, y + nome.height + 22f)
        })
        if (r.pendentes > 0) add(nota((if (r.pendentes == 1) "1 gasto ainda em aberto" else "${r.pendentes} gastos ainda em aberto") + " (${Valor.formatar(r.totalPendente)}): fora da parte de cada um e do acerto."))
        add(titulo("Para acertar"))
        if (r.acerto.isEmpty()) add(nota("Tudo acertado: ninguém deve nada a ninguém.")) else for ((quem, v) in r.acerto) add(linha(quem, emptyList(), Valor.formatar(v)))
        add(titulo("Cada pessoa"))
        for (p in r.pessoas) add(linha(p.nome, listOf("Gastos: pagou ${Valor.formatar(p.pagou)} · parte de ${Valor.formatar(p.parte)}" + acertos(p)), saldo(p), when { p.saldo > 0 -> verde; p.saldo < 0 -> laranja; else -> fraco }))
        add(titulo("Lançamentos"))
        if (r.lancamentos.isEmpty()) add(nota("Nenhum lançamento."))
        for (l in r.lancamentos) add(linha(l.titulo, listOfNotNull(l.detalhe, l.observacao), Valor.formatar(l.valor)))
    }

    private val rodape = "Feito com o Racha Conta"

    /** Divide os blocos em folhas de altura útil [alturaUtil]; um título nunca fica sozinho no fim de uma folha. */
    private fun dividir(alturaUtil: Float): List<List<Bloco>> {
        val saida = mutableListOf<MutableList<Bloco>>(mutableListOf()); var y = 0f
        for ((i, b) in blocos.withIndex()) {
            val precisa = b.altura + if (b.junto) blocos.getOrNull(i + 1)?.altura ?: 0f else 0f
            if (y + precisa > alturaUtil && saida.last().isNotEmpty()) { saida += mutableListOf<Bloco>(); y = 0f }
            saida.last() += b; y += b.altura
        }
        return saida
    }

    /** O que desenha cada folha A4 ([ALTURA_FOLHA] de altura), com o rodapé. */
    fun folhas(): List<(Canvas) -> Unit> {
        val folhas = dividir(ALTURA_FOLHA - 2 * margem - 20f)
        return folhas.mapIndexed { i, bs ->
            { c ->
                var y = margem; for (b in bs) { b.desenhar(c, y); y += b.altura }
                c.base(pincel(9f, fraco), rodape, margem, ALTURA_FOLHA - margem - 6f)
                if (folhas.size > 1) c.base(pincel(9f, fraco, direita = true), "${i + 1} de ${folhas.size}", largura - margem, ALTURA_FOLHA - margem - 6f)
            }
        }
    }

    fun pdf(saida: OutputStream) {
        val doc = PdfDocument()
        try {
            folhas().forEachIndexed { i, desenhar ->
                val folha = doc.startPage(PdfDocument.PageInfo.Builder(largura.toInt(), ALTURA_FOLHA.toInt(), i + 1).create())
                desenhar(folha.canvas); doc.finishPage(folha)
            }
            doc.writeTo(saida)
        } finally { doc.close() }
    }

    private val alturaImagem = blocos.sumOf { it.altura.toDouble() }.toFloat() + 2 * margem + 20f

    /** Se o rolê cabe numa imagem que dá para ler (e que a memória do celular aguenta). */
    val cabeEmImagem: Boolean get() = alturaImagem * ESCALA_MIN <= ALTURA_MAX

    /** Escreve o PNG. A largura é de 1080 pontos ou, num rolê comprido, a maior em que a imagem inteira cabe. */
    fun imagem(saida: OutputStream) {
        check(cabeEmImagem)
        val escala = minOf(ESCALA_MAX, ALTURA_MAX / alturaImagem)
        // 16 bits por ponto: metade da memória, e aqui só há texto sobre branco.
        val b = Bitmap.createBitmap((largura * escala).toInt(), kotlin.math.ceil(alturaImagem * escala).toInt(), Bitmap.Config.RGB_565)
        try {
            val c = Canvas(b); c.drawColor(Color.WHITE); c.scale(escala, escala)
            var y = margem; for (bloco in blocos) { bloco.desenhar(c, y); y += bloco.altura }
            c.base(pincel(9f, fraco), rodape, margem, y + 8f)
            check(b.compress(Bitmap.CompressFormat.PNG, 100, saida))
        } finally { b.recycle() }
    }

    companion object {
        /** Imagem de folha estreita (metade de uma A4), para o texto ficar grande na tela do celular. */
        const val LARGURA_IMAGEM = 360f
        const val ALTURA_FOLHA = 842f
        private const val ESCALA_MAX = 3f // 1080 pontos de largura
        private const val ESCALA_MIN = 2f
        private const val ALTURA_MAX = 14_000f
    }
}
