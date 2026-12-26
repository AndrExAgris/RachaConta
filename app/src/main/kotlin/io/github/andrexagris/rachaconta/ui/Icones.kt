package io.github.andrexagris.rachaconta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdMedidas

/** Ícones que o Open Design ainda não tem, desenhados para o app com o mesmo traço (ver PENDENCIAS.md). */
object Icones {
    private fun traco(nome: String, vararg caminhos: String) = ImageVector.Builder(name = nome, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        for (c in caminhos) addPath(
            pathData = addPathNodes(c), stroke = SolidColor(Color.Black), strokeLineWidth = OdMedidas.espessuraIcone, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    val Compartilhar by lazy { traco("compartilhar", "M4 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0", "M15 6a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0", "M15 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0", "M8.8 10.9l6.4 -3.8", "M8.8 13.1l6.4 3.8") }
    val Camera by lazy { traco("camera", "M5 7h2.5l1.5 -2.5h6l1.5 2.5h2.5a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2z", "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0") }
    val Imagem by lazy { traco("imagem", "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z", "M14.5 9h.01", "M4 16l5 -5l9 9", "M14 16l2 -2l4 4") }
    val Salvar by lazy { traco("salvar", "M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-3", "M12 4v12", "M7 11l5 5l5 -5") }
    val Abrir by lazy { traco("abrir", "M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-3", "M12 16v-12", "M7 9l5 -5l5 5") }
}
