package io.github.andrexagris.rachaconta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdEspacos
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdLinhaOpcao
import io.github.andrexagris.opendesign.OdMedidas
import io.github.andrexagris.opendesign.OdMovimento
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.nomesNovos
import io.github.andrexagris.rachaconta.dados.sugerirLigacoes
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Tipo

private const val MOSTRAR = 12

/**
 * Prévia de um rolê recebido: o que vem nele, quem é quem e o aviso se ele já está no app. Nada é gravado antes do
 * Importar, e o evento entra aberto: a conta geral só muda quando a pessoa o fechar.
 */
@Composable
fun TelaImportarRole(d: Dados, nav: Nav) {
    val recebido by nav.vm.recebido.collectAsStateWithLifecycle()
    val x = recebido
    if (x == null) {
        // O sistema encerrou o app com a prévia aberta: o arquivo precisa ser aberto de novo.
        SairDaTela(nav, Tela.ImportarRole); return
    }
    val r = x.role
    // Pessoa do arquivo (posição) → pessoa daqui. Quem não está aqui é criada.
    val ligadas = rememberSaveable(x.arquivo.name, saver = salvarMapa) {
        mutableStateMapOf<Long, String>().apply { d.sugerirLigacoes(r).forEach { (i, id) -> put(i.toLong(), id.toString()) } }
    }
    var naoEstou by rememberSaveable(x.arquivo.name) { mutableStateOf(false) }
    var ligando by rememberSaveable { mutableStateOf<Int?>(null) }
    var importando by remember { mutableStateOf(false) }

    val mapa = ligadas.entries.associate { it.key.toInt() to it.value.toLong() }.filterValues { it in d.porId }
    val eu = mapa.entries.firstOrNull { it.value == d.euId }?.key
    val novos = d.nomesNovos(r, mapa)
    val iguais = d.eventos.filter { r.codigo.isNotEmpty() && it.codigo == r.codigo }
    val gente = r.envolvidos().sorted()

    /** Liga a pessoa [i] do arquivo a [id] (null: pessoa nova). Uma pessoa daqui só pode ser uma do arquivo. */
    fun ligar(i: Int, id: Long?) {
        ligadas.entries.filter { it.value == id?.toString() }.map { it.key }.forEach { ligadas.remove(it) }
        if (id == null) ligadas.remove(i.toLong()) else ligadas[i.toLong()] = id.toString()
        if (id == d.euId) naoEstou = false
    }
    fun sair() { nav.vm.descartarRecebido(); nav.voltarDe(Tela.ImportarRole) }
    fun importar() {
        if (importando) return
        importando = true
        nav.vm.importarRole(x, mapa) { feito, fotosFaltando ->
            importando = false
            if (feito == null) { nav.toasts.mostrar("Não deu para importar este rolê. Nada mudou no app.", OdTipoToast.Erro); return@importarRole }
            nav.trocar(Tela.Evento(feito.eventoId))
            nav.toasts.mostrar(
                "Rolê importado." + when (fotosFaltando) { 0 -> ""; 1 -> " 1 foto não pôde ser lida."; else -> " $fotosFaltando fotos não puderam ser lidas." },
                acao = "Desfazer", aoAgir = { nav.vm.desfazerRole(feito) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong(),
            )
        }
    }

    androidx.activity.compose.BackHandler { sair() }
    OdTelaApp(
        "Importar rolê", aoVoltar = { sair() }, toasts = nav.toasts,
        barraInferior = {
            Column(Modifier.fillMaxWidth().background(OdTema.cores.superficie).navigationBarsPadding()) {
                HorizontalDivider(thickness = OdMedidas.divisor, color = OdTema.cores.borda)
                Column(Modifier.padding(horizontal = OdMedidas.gradeMargemCompacta, vertical = OdEspacos.e2), verticalArrangement = Arrangement.spacedBy(OdEspacos.e2)) {
                    val respondeu = eu != null || naoEstou
                    Nota(if (respondeu) "Entra como evento aberto. A conta geral só muda quando você fechar o evento." else "Falta dizer qual das pessoas é você.")
                    OdBotao(
                        if (iguais.isEmpty()) "Importar" else "Importar outra cópia", { importar() }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario,
                        habilitado = respondeu && !importando, carregando = importando,
                    )
                }
            }
        },
    ) { p ->
        Box(Modifier.padding(p)) {
            OdColuna(PaddingValues(0.dp)) {
                iguais.firstOrNull()?.let { e ->
                    OdPainel(titulo = "Este rolê já está no app") {
                        Nota("É o mesmo rolê de \"${e.nome}\", de ${data(e.data)}. Importar de novo cria outra cópia, sem mudar a que você já tem.", OdTema.cores.aviso.texto)
                        OdBotao("Abrir o que já tenho", { nav.vm.descartarRecebido(); nav.trocar(Tela.Evento(e.id)) }, Modifier.fillMaxWidth(), navega = true)
                    }
                }
                OdPainel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.nome, style = OdTema.tipografia.titleMd, color = OdTema.cores.texto)
                            Nota(listOfNotNull(data(r.data), plural(r.lancamentos.size, "lançamento", "lançamentos"), if (r.fotos.isEmpty()) null else plural(r.fotos.size, "foto", "fotos")).joinToString(" · "))
                        }
                        ValorGrande(reais(r.total), OdTema.cores.texto)
                    }
                }

                RotuloCampo("Qual destas pessoas é você?", if (eu == null && !naoEstou) "Escolha uma" else null, OdTema.cores.aviso.texto)
                Chips {
                    for (i in gente) Chip(r.pessoas[i], eu == i, { if (eu == i) ligar(i, null) else ligar(i, d.euId) })
                    Chip("Nenhuma, não estou nele", naoEstou && eu == null, { eu?.let { ligar(it, null) }; naoEstou = !naoEstou })
                }

                OdTituloSecao("Quem é quem")
                Nota("Confira se cada pessoa do arquivo é a mesma do seu app. Toque para mudar.")
                PainelLista {
                    for (i in gente) if (i != eu) {
                        val id = mapa[i]
                        LinhaValor(
                            r.pessoas[i],
                            if (id != null) "é ${d.nome(id)}, que já está no app" + (if (d.porId[id]?.arquivada == true) " (arquivada)" else "")
                            else "pessoa nova" + (novos[i]?.takeIf { it != r.pessoas[i] }?.let { ", com o nome $it" } ?: ""),
                            null, icone = if (id != null) OdIcones.Usuarios else OdIcones.Somar,
                        ) { ligando = i }
                    }
                }

                OdTituloSecao("Lançamentos")
                if (r.lancamentos.isEmpty()) Nota("Nenhum lançamento.")
                else PainelLista {
                    for (l in r.lancamentos.take(MOSTRAR)) {
                        val tipo = Tipo.valueOf(l.tipo)
                        val pagou = l.pagadores.map { r.pessoas[it.pessoa] }; val partes = l.partes.map { r.pessoas[it.pessoa] }
                        LinhaValor(
                            l.titulo,
                            when (tipo) {
                                Tipo.PAGAMENTO -> "${pagou.first()} pagou para ${partes.first()}"
                                Tipo.DIVIDA -> "${partes.first()} deve a ${pagou.first()}"
                                Tipo.GASTO -> (when (pagou.size) { 0 -> "Ainda não pago"; 1 -> "${pagou.first()} pagou"; else -> "${pagou.size} pessoas pagaram" }) + if (partes.isEmpty()) "" else " · entre ${partes.size}"
                            },
                            reais(l.total), icone = iconeTipo(tipo),
                        )
                    }
                }
                if (r.lancamentos.size > MOSTRAR) Nota("e mais ${r.lancamentos.size - MOSTRAR}.")
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    ligando?.let { i ->
        if (i !in r.pessoas.indices) { LaunchedEffect(Unit) { ligando = null }; return@let }
        EscolherPessoa(d, r.pessoas[i], mapa[i], { ligar(i, it); ligando = null }) { ligando = null }
    }
}

/** Quem é, no meu app, a pessoa [nome] do arquivo. */
@Composable
private fun EscolherPessoa(d: Dados, nome: String, atual: Long?, aoEscolher: (Long?) -> Unit, aoFechar: () -> Unit) {
    var termo by rememberSaveable { mutableStateOf("") }
    val outras = d.pessoas.filter { !it.eu }.map { it.id }.toSet()
    MenuFlutuante(aoFechar, titulo = "Quem é $nome?") {
        OdLinhaOpcao("Pessoa nova", atual == null, { aoEscolher(null) }, descricao = "Cria alguém no app com esse nome")
        if (outras.size > 8) CampoTexto(termo, { termo = it }, "Buscar pessoa", dica = "Nome ou apelido")
        val lista = if (termo.isBlank()) d.ordenar(outras) else Selecao.buscar(termo, d.paraBusca, outras, d.ordem, limite = 50).achados
        for (id in lista) OdLinhaOpcao(d.nome(id), atual == id, { aoEscolher(id) }, descricao = listOfNotNull(d.porId[id]?.apelido, if (d.porId[id]?.arquivada == true) "arquivada" else null).joinToString(" · ").ifEmpty { null })
    }
}
