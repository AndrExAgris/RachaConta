package io.github.andrexagris.rachaconta.ui

import io.github.andrexagris.opendesign.OdPainel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import io.github.andrexagris.rachaconta.logica.Valor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.odClicavel
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.logica.Lancamento
import io.github.andrexagris.rachaconta.logica.Tipo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private val BR = Locale.forLanguageTag("pt-BR")

/** R$ 1.234,56 (sempre o valor absoluto; o sentido vai no texto). */
fun reais(centavos: Long): String = Valor.formatar(centavos).replace(' ', '\u00A0') // o símbolo não se separa do número na quebra de linha

fun data(ms: Long): String = SimpleDateFormat("dd/MM/yyyy", BR).format(Date(ms))
fun dataHora(ms: Long): String = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", BR).format(Date(ms))

/** Data para listas: "hoje, 14:40", "ontem, 14:40" ou "09/12/2026" (a hora exata fica na tela do lançamento). */
fun quando(ms: Long, agora: Long = System.currentTimeMillis()): String {
    val zona = java.time.ZoneId.systemDefault()
    val dia = java.time.Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()
    val hoje = java.time.Instant.ofEpochMilli(agora).atZone(zona).toLocalDate()
    val hora = SimpleDateFormat("HH:mm", BR).format(Date(ms))
    return when (dia) { hoje -> "hoje, $hora"; hoje.minusDays(1) -> "ontem, $hora"; else -> data(ms) }
}

/** Lê "1234" (só dígitos, centavos) como 1234 centavos. */
fun digitosParaCentavos(d: String): Long = Valor.centavos(d)

/** Cores do sentido do saldo, conforme o Open Design: verde para quem tem a receber, laranja para quem tem a pagar. */
@Composable fun corReceber(): Color = OdTema.cores.sucesso.texto
@Composable fun corPagar(): Color = OdTema.cores.familias[io.github.andrexagris.opendesign.OdCor.Laranja.ordinal].texto

/**
 * Valor em dinheiro. Guarda só os dígitos dos centavos e mostra "R$ 1.234,56"; o cursor pode ir para qualquer ponto
 * do número para apagar ou inserir um dígito ali. Vazio mostra "R$ 0,00" apagado, sem parecer preenchido.
 * [grande] = o valor do topo do formulário.
 */
@Composable
fun CampoCentavos(
    digitos: String,
    aoMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    grande: Boolean = false,
    focar: Boolean = false,
    rotulo: String? = null,
    foco: FocusRequester = remember { FocusRequester() },
) {
    val c = OdTema.cores
    val focoAtual = androidx.compose.ui.platform.LocalFocusManager.current
    if (focar) LaunchedEffect(Unit) { foco.requestFocus() }
    var campo by remember { mutableStateOf(TextFieldValue(digitos, TextRange(digitos.length))) }
    // Mudança vinda de fora (ex.: trocar o modo da divisão limpa o valor): leva o cursor para o fim.
    if (campo.text != digitos) campo = TextFieldValue(digitos, TextRange(digitos.length))
    val estilo = (if (grande) OdTema.tipografia.displayMd.copy(fontWeight = FontWeight.SemiBold) else OdTema.tipografia.titleMd)
        .copy(fontFeatureSettings = "tnum")
    BasicTextField(
        value = campo,
        onValueChange = { novo ->
            if (novo.text.filter { it.isDigit() }.trimStart('0').length > Valor.MAX_DIGITOS) return@BasicTextField
            val (texto, cursor) = Valor.limpar(novo.text, novo.selection.end)
            campo = TextFieldValue(texto, TextRange(cursor))
            if (texto != digitos) aoMudar(texto)
        },
        modifier = modifier.focusRequester(foco).areaDeCampo().semantics { contentDescription = rotulo?.let { "Valor: $it" } ?: "Valor" },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (grande) ImeAction.Done else ImeAction.Next),
        // No valor do topo, Enter fecha o teclado e deixa as pessoas à vista.
        keyboardActions = KeyboardActions(onDone = { focoAtual.clearFocus() }),
        textStyle = estilo.copy(color = c.texto),
        cursorBrush = SolidColor(c.primaria.cor),
        visualTransformation = TransformacaoValor,
        decorationBox = { interno ->
            Column {
                if (rotulo != null) Text(rotulo, style = OdTema.tipografia.uiPequeno, color = c.texto2)
                Box(
                    Modifier.then(if (grande) Modifier else Modifier.background(c.superficieAlta, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp)),
                ) {
                    if (digitos.isEmpty()) Text("R$ 0,00", style = estilo, color = c.texto3)
                    interno()
                }
            }
        },
    )
}

/** Mostra os dígitos guardados como "R$ 1.234,56" e converte a posição do cursor nos dois sentidos. */
private object TransformacaoValor : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val d = text.text
        return TransformedText(
            AnnotatedString(Valor.mostrar(d)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = Valor.paraMostrado(d, offset)
                override fun transformedToOriginal(offset: Int) = Valor.paraGuardado(d, offset)
            },
        )
    }
}

@Composable
fun CampoTexto(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    modifier: Modifier = Modifier,
    dica: String? = null,
    teclado: KeyboardType = KeyboardType.Text,
    erro: String? = null,
    foco: FocusRequester = remember { FocusRequester() },
    focar: Boolean = false,
    /** Enter no teclado: em geral, passa o foco para o próximo campo. */
    aoEnter: (() -> Unit)? = null,
    /** Mais de uma: o campo cresce até este número de linhas, e Enter pula linha. */
    linhas: Int = 1,
) {
    if (focar) LaunchedEffect(Unit) { foco.requestFocus() }
    OutlinedTextField(
        value = valor, onValueChange = aoMudar, modifier = modifier.fillMaxWidth().focusRequester(foco).areaDeCampo(), singleLine = linhas == 1, maxLines = linhas,
        keyboardActions = KeyboardActions(onNext = { aoEnter?.invoke() }, onDone = { aoEnter?.invoke() }),
        label = { Text(rotulo) },
        placeholder = if (dica != null) ({ Text(dica, color = OdTema.cores.texto3) }) else null,
        isError = erro != null,
        supportingText = if (erro != null) ({ Text(erro) }) else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = teclado,
            capitalization = if (teclado == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            imeAction = if (linhas == 1) ImeAction.Next else ImeAction.Default,
        ),
    )
}

/** Fileira de chips que quebra linha. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(conteudo: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) { conteudo() }
}

@Composable
fun Chip(texto: String, marcado: Boolean, aoTocar: () -> Unit, icone: ImageVector? = null) {
    FilterChip(
        selected = marcado, onClick = aoTocar, label = { Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = when {
            marcado -> ({ Icon(OdIcones.Marca, null, Modifier.size(16.dp)) })
            icone != null -> ({ Icon(icone, null, Modifier.size(16.dp)) })
            else -> null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OdTema.cores.primaria.fundo,
            selectedLabelColor = OdTema.cores.primaria.fundoTexto,
            selectedLeadingIconColor = OdTema.cores.primaria.fundoTexto,
        ),
        border = FilterChipDefaults.filterChipBorder(true, marcado, borderColor = OdTema.cores.bordaControle),
    )
}

/** Rótulo de seção de formulário, com uma nota opcional à direita. */
@Composable
fun RotuloCampo(texto: String, nota: String? = null, corNota: Color = OdTema.cores.texto2) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, style = OdTema.tipografia.titleSm, color = OdTema.cores.texto, modifier = Modifier.weight(1f))
        if (nota != null) Text(nota, style = OdTema.tipografia.uiPequeno, color = corNota)
    }
}

/** Dois botões lado a lado; com a fonte grande ou a tela estreita, um embaixo do outro, para nenhum texto ser cortado. */
@Composable
fun DoisBotoes(primeiro: @Composable (Modifier) -> Unit, segundo: @Composable (Modifier) -> Unit) {
    val apertado = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
    if (apertado) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { primeiro(Modifier.fillMaxWidth()); segundo(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { primeiro(Modifier.weight(1f)); segundo(Modifier.weight(1f)) }
}

@Composable
fun Nota(texto: String, cor: Color = OdTema.cores.texto2) {
    Text(texto, style = OdTema.tipografia.uiPequeno, color = cor)
}

/** Linha tocável com título, subtítulo e um valor à direita. */
@Composable
fun LinhaValor(
    titulo: String,
    subtitulo: String?,
    valor: String?,
    corValor: Color = OdTema.cores.texto,
    icone: ImageVector? = null,
    etiqueta: String? = null,
    aoTocar: (() -> Unit)? = null,
) {
    val c = OdTema.cores
    Row(
        Modifier.fillMaxWidth().then(if (aoTocar != null) Modifier.odClicavel(aoTocar, navega = true) else Modifier)
            .heightIn(min = 48.dp).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) {
            Icon(icone, null, Modifier.size(20.dp), tint = c.texto2)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titulo, style = OdTema.tipografia.ui, color = c.texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitulo != null) Text(subtitulo, style = OdTema.tipografia.uiPequeno, color = c.texto2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (etiqueta != null) Text(etiqueta, style = OdTema.tipografia.uiPequeno.copy(fontWeight = FontWeight.SemiBold), color = c.aviso.texto)
        }
        if (valor != null) {
            Spacer(Modifier.width(8.dp))
            Text(valor, style = OdTema.tipografia.uiMedio.copy(fontFeatureSettings = "tnum"), color = corValor)
        }
    }
}

/** Painel com linhas uma embaixo da outra, sem folga extra: cada linha já tem a altura de um toque. */
@Composable
fun PainelLista(titulo: String? = null, linhas: @Composable () -> Unit) = OdPainel(titulo = titulo) { Column { linhas() } }

/** Descrição curta de um lançamento para listas: "Bruno pagou · entre 6 · hoje, 14:40". */
fun Dados.resumo(l: Lancamento): String {
    val quando = quando(l.dataHora)
    return when (l.tipo) {
        Tipo.PAGAMENTO -> "${quem(l.pagadores.keys.firstOrNull() ?: -1, true)} pagou para ${quem(l.participantes.keys.firstOrNull() ?: -1)} · $quando"
        Tipo.DIVIDA -> "${quem(l.participantes.keys.firstOrNull() ?: -1, true)} deve a ${quem(l.pagadores.keys.firstOrNull() ?: -1)} · $quando"
        Tipo.GASTO -> {
            val quem = when (l.pagadores.size) { 0 -> null; 1 -> "${quem(l.pagadores.keys.first(), true)} pagou"; else -> "${l.pagadores.size} pessoas pagaram" }
            val entre = if (l.participantes.isEmpty()) null else (if (quem == null) "Dividido entre " else "entre ") + l.participantes.size
            listOfNotNull(quem, entre, quando).joinToString(" · ")
        }
    }
}

fun etiquetaPendente(l: Lancamento): String? = when {
    l.tipo != Tipo.GASTO -> null
    l.pagadores.isEmpty() && l.participantes.isEmpty() -> "Ainda não pago · divisão em aberto"
    l.pagadores.isEmpty() -> "Ainda não pago"
    l.participantes.isEmpty() -> "Divisão em aberto"
    else -> null
}

fun iconeTipo(t: Tipo): ImageVector = when (t) {
    Tipo.GASTO -> OdIcones.Copiar
    Tipo.PAGAMENTO -> OdIcones.Sucesso
    Tipo.DIVIDA -> OdIcones.Seta
}

/**
 * Linha de data e hora: "Agora · toque para mudar" enquanto ninguém escolheu (vale o momento de salvar),
 * ou a data escolhida. Abre o calendário e depois o relógio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoDataHora(
    valor: Long?, aoMudar: (Long?) -> Unit, comHora: Boolean = true, rotuloVazio: String = "Agora",
    titulo: String = if (comHora) "Data e hora" else "Data",
    /** Falso: sempre tem uma data, sem o botão de voltar para [rotuloVazio]. */
    podeLimpar: Boolean = true,
) {
    var passo by remember { mutableStateOf(0) } // 0 fechado, 1 data, 2 hora
    var dia by remember { mutableStateOf(0L) }
    val c = OdTema.cores
    Row(
        Modifier.fillMaxWidth().odClicavel({ passo = 1 }).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = OdTema.tipografia.titleSm, color = c.texto)
            Text(
                if (valor == null) "$rotuloVazio · toque para mudar" else if (comHora) dataHora(valor) else data(valor),
                style = OdTema.tipografia.uiPequeno, color = c.texto2,
            )
        }
        if (valor != null && podeLimpar) TextButton(onClick = { aoMudar(null) }) { Text(rotuloVazio) }
    }
    val base = valor ?: System.currentTimeMillis()
    if (passo == 1) {
        // O DatePicker trabalha em UTC: converte o dia local para meia-noite UTC e volta.
        val local = Calendar.getInstance().apply { timeInMillis = base }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        val estado = rememberDatePickerState(initialSelectedDateMillis = utc.timeInMillis)
        DatePickerDialog(
            onDismissRequest = { passo = 0 },
            confirmButton = {
                TextButton(onClick = {
                    dia = estado.selectedDateMillis ?: utc.timeInMillis
                    if (comHora) passo = 2 else { aoMudar(combinar(dia, 12, 0)); passo = 0 }
                }) { Text(if (comHora) "Próximo" else "OK") }
            },
            dismissButton = { TextButton(onClick = { passo = 0 }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }
    if (passo == 2) {
        val cal = Calendar.getInstance().apply { timeInMillis = base }
        val estado = rememberTimePickerState(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), is24Hour = true)
        AlertDialog(
            onDismissRequest = { passo = 0 },
            confirmButton = { TextButton(onClick = { aoMudar(combinar(dia, estado.hour, estado.minute)); passo = 0 }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { passo = 0 }) { Text("Cancelar") } },
            text = { TimePicker(estado) },
        )
    }
}

private fun combinar(diaUtc: Long, hora: Int, minuto: Int): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = diaUtc }
    return Calendar.getInstance().apply {
        clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), hora, minuto)
    }.timeInMillis
}

/** Barra simples de proporção entre duas quantidades (o que eu devo × o que me devem). */
@Composable
fun BarraProporcao(esquerda: Long, direita: Long, corEsquerda: Color, corDireita: Color) {
    val total = (esquerda + direita).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(8.dp).background(OdTema.cores.superficieAlta, RoundedCornerShape(4.dp))) {
        if (esquerda > 0) Box(Modifier.weight(esquerda.toFloat() / total).height(8.dp).background(corEsquerda, RoundedCornerShape(4.dp)))
        if (esquerda > 0 && direita > 0) Spacer(Modifier.width(3.dp))
        if (direita > 0) Box(Modifier.weight(direita.toFloat() / total).height(8.dp).background(corDireita, RoundedCornerShape(4.dp)))
    }
}

/** Guarda um mapa pessoa → texto (o que foi digitado num formulário) quando a tela gira ou o sistema encerra o app. */
val salvarMapa = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateMap<Long, String>, String>(
    save = { m -> m.flatMap { listOf(it.key.toString(), it.value) } },
    restore = { l -> androidx.compose.runtime.mutableStateMapOf<Long, String>().apply { l.chunked(2).forEach { (k, v) -> put(k.toLong(), v) } } },
)

@Composable
fun Espaco() = Spacer(Modifier.height(OdEspacos.e2))

/** Texto de valor grande. */
@Composable
fun ValorGrande(texto: String, cor: Color) {
    Text(texto, style = OdTema.tipografia.headlineMd.copy(fontFeatureSettings = "tnum"), color = cor, fontSize = 26.sp)
}

/** Nome para frases: "você" no lugar de "Eu" ("Você deve R$ 15,00 a Ana", "Bruno deve a você"). [inicio]: com maiúscula. */
fun Dados.quem(id: Long, inicio: Boolean = false): String =
    if (id == euId) (if (inicio) "Você" else "você") else nome(id)

/** "1 pessoa", "3 pessoas". */
fun plural(n: Int, um: String, varios: String) = "$n ${if (n == 1) um else varios}"

/** Áreas (na janela) dos campos de texto visíveis, para saber se um toque caiu fora de todos eles. */
class AreasDeCampo { val areas = mutableMapOf<Any, androidx.compose.ui.geometry.Rect>() }

val LocalAreasDeCampo = androidx.compose.runtime.staticCompositionLocalOf<AreasDeCampo?> { null }

/** Registra a área deste campo: tocar nele não fecha o teclado. */
@Composable
fun Modifier.areaDeCampo(): Modifier {
    val registro = LocalAreasDeCampo.current ?: return this
    val chave = remember { Any() }
    androidx.compose.runtime.DisposableEffect(chave) { onDispose { registro.areas.remove(chave) } }
    return this.then(Modifier.onGloballyPositioned { registro.areas[chave] = it.boundsInWindow() })
}

/**
 * Na raiz do app: um toque (sem arrastar) fora de todos os campos tira o foco e fecha o teclado, normal ou numérico.
 * Observa o toque antes dos filhos e não o consome, então botões e chips continuam funcionando.
 */
fun Modifier.fecharTecladoAoTocarFora(registro: AreasDeCampo, aoFechar: () -> Unit): Modifier = pointerInput(registro) {
    awaitEachGesture {
        val baixo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val cima = waitForUpOrCancellation(pass = PointerEventPass.Initial) ?: return@awaitEachGesture
        if ((cima.position - baixo.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
        if (registro.areas.values.none { it.contains(baixo.position) }) aoFechar()
    }
}
