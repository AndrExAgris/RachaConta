package io.github.andrexagris.rachaconta.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.focus.FocusRequester
import io.github.andrexagris.rachaconta.logica.Selecao
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.opendesign.OdMovimento
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.github.andrexagris.opendesign.OdRaios
import io.github.andrexagris.opendesign.OdSegmentado
import io.github.andrexagris.rachaconta.logica.Cobranca
import io.github.andrexagris.rachaconta.logica.FormatoCobranca
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.andrexagris.opendesign.OdAjuda
import io.github.andrexagris.opendesign.OdBotao
import io.github.andrexagris.opendesign.OdBotaoIcone
import io.github.andrexagris.opendesign.OdColuna
import io.github.andrexagris.opendesign.OdDialogo
import io.github.andrexagris.opendesign.OdIcones
import io.github.andrexagris.opendesign.OdItemFolha
import io.github.andrexagris.opendesign.OdLinhaInterruptor
import io.github.andrexagris.opendesign.OdPainel
import io.github.andrexagris.opendesign.OdTelaApp
import io.github.andrexagris.opendesign.OdTema
import io.github.andrexagris.opendesign.OdTipoBotao
import io.github.andrexagris.opendesign.OdTipoToast
import io.github.andrexagris.opendesign.OdTituloSecao
import io.github.andrexagris.opendesign.OdVazio
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import io.github.andrexagris.rachaconta.logica.Origem
import io.github.andrexagris.rachaconta.logica.SaldoPar

@Composable
fun TelaPessoas(d: Dados, nav: Nav, barra: @Composable () -> Unit) {
    var verArquivadas by rememberSaveable { mutableStateOf(false) }
    var termo by rememberSaveable { mutableStateOf("") }
    val arquivadas = d.pessoas.filter { it.arquivada }.sortedWith { a, b -> d.ordem.compare(a.id, b.id) }
    OdTelaApp(
        "Pessoas", toasts = nav.toasts, barraInferior = barra,
        acoes = { OdBotaoIcone(OdIcones.Somar, "Adicionar pessoa", { nav.abrir(Tela.FormPessoa(null)) }, navega = true) },
    ) { p ->
        OdColuna(p) {
            if (d.ativas.size <= 1) OdVazio(
                OdIcones.Usuarios, "Adicione um amigo para começar",
                "Só o nome é obrigatório. Dá também para importar dos contatos.", acao = "Adicionar pessoa",
            ) { nav.abrir(Tela.FormPessoa(null)) }
            // Com muita gente, a busca evita rolar a lista (sem acento, por nome ou apelido).
            if (d.ativas.size > 8) CampoTexto(termo, { termo = it }, "Buscar pessoa", dica = "Nome ou apelido")
            val lista = if (termo.isBlank()) d.ativas else Selecao.buscar(termo, d.paraBusca, d.ativas.map { it.id }.toSet(), d.ordem, limite = 50).achados.mapNotNull { d.porId[it] }
            if (lista.isEmpty()) Nota("Ninguém com esse nome.")
            else PainelLista {
                for (pe in lista) LinhaPessoa(d, pe) { nav.abrir(Tela.Pessoa(pe.id)) }
            }
            if (d.ativas.size > 1) OdBotao("Adicionar pessoa", { nav.abrir(Tela.FormPessoa(null)) }, icone = OdIcones.Somar, navega = true)
            if (arquivadas.isNotEmpty()) {
                OdBotao(if (verArquivadas) "Esconder arquivadas" else "Arquivadas (${arquivadas.size})", { verArquivadas = !verArquivadas }, tipo = OdTipoBotao.Terciario)
                if (verArquivadas) PainelLista { for (pe in arquivadas) LinhaPessoa(d, pe) { nav.abrir(Tela.Pessoa(pe.id)) } }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LinhaPessoa(d: Dados, pe: PessoaEnt, aoTocar: () -> Unit) {
    val s = d.liqGeral[pe.id] ?: 0L
    val par = if (pe.eu) 0L else Saldos.entre(d.movGeral, pe.id, d.euId)
    val comigo = when { par > 0 -> " · te deve ${reais(par)}"; par < 0 -> " · você deve ${reais(par)}"; else -> "" }
    LinhaValor(
        pe.nome + (if (pe.eu) " (você)" else ""),
        when { s > 0 -> "tem a receber"; s < 0 -> "tem a pagar"; else -> "sem saldo" } + comigo + (pe.apelido?.let { " · $it" } ?: ""),
        if (s != 0L) reais(s) else null, if (s > 0) corReceber() else corPagar(), aoTocar = aoTocar,
    )
}

@Composable
fun TelaPessoa(d: Dados, nav: Nav, id: Long) {
    val pe = d.porId[id] ?: run { SairDaTela(nav, Tela.Pessoa(id)); return }
    val contexto = LocalContext.current
    // O saldo comigo vem primeiro.
    val deve = d.paresGeral.filter { it.devedor == id }.sortedByDescending { it.credor == d.euId }
    val devem = d.paresGeral.filter { it.credor == id }.sortedByDescending { it.devedor == d.euId }
    val saldo = d.liqGeral[id] ?: 0L
    var dialogo by remember { mutableStateOf<String?>(null) }
    var cobrar by rememberSaveable { mutableStateOf(false) }
    // Eu cobro esta pessoa quando ela me deve.
    val meDeve = d.paresGeral.firstOrNull { it.devedor == id && it.credor == d.euId }

    OdTelaApp(
        pe.nome, aoVoltar = { nav.voltar() }, toasts = nav.toasts,
        acoes = { OdBotaoIcone(OdIcones.Ajustes, "Editar ${pe.nome}", { nav.abrir(Tela.FormPessoa(id)) }, navega = true) },
    ) { p ->
        OdColuna(p) {
            if (pe.apelido != null || pe.telefone != null) Nota(listOfNotNull(pe.apelido, pe.telefone).joinToString(" · "))
            if (pe.arquivada) Nota("Pessoa arquivada: não aparece para novos lançamentos.", OdTema.cores.aviso.texto)
            OdPainel {
                Text(if (pe.eu) "Seu saldo na conta geral" else "Somando todo mundo, na conta geral", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                ValorGrande(
                    when { saldo > 0 -> "Recebe ${reais(saldo)}"; saldo < 0 -> "Deve ${reais(saldo)}"; else -> "Tudo acertado" },
                    when { saldo > 0 -> corReceber(); saldo < 0 -> corPagar(); else -> OdTema.cores.texto2 },
                )
            }
            val euDevo = d.paresGeral.firstOrNull { it.devedor == d.euId && it.credor == id }
            if (meDeve != null) DoisBotoes(
                { m -> OdBotao("Cobrar ${reais(meDeve.centavos)}", { cobrar = true }, m, tipo = OdTipoBotao.Primario) },
                { m -> OdBotao("Já me pagou", { nav.abrir(Tela.FormPagamento(null, null, Sugestao(id, d.euId, meDeve.centavos))) }, m, navega = true) },
            )
            if (euDevo != null) OdBotao(
                "Paguei ${reais(euDevo.centavos)}", { nav.abrir(Tela.FormPagamento(null, null, Sugestao(d.euId, id, euDevo.centavos))) },
                Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, navega = true,
            )
            val cobrada = remember(cobrar) { ultimaCobranca(contexto, id) }
            if (meDeve != null && cobrada > 0) Nota("Última cobrança: ${quando(cobrada)}")
            if (deve.isEmpty() && devem.isEmpty()) OdAjuda("Nenhum saldo com ninguém na conta geral. Eventos abertos só entram aqui quando forem fechados.")
            if (deve.isNotEmpty()) {
                OdTituloSecao(if (pe.eu) "Você deve" else "${pe.nome} deve")
                for (s in deve) PainelPar(d, s, corPagar(), nav)
            }
            if (devem.isNotEmpty()) {
                OdTituloSecao(if (pe.eu) "Devem a você" else "Devem a ${pe.nome}")
                for (s in devem) PainelPar(d, s, corReceber(), nav)
            }
            if (pe.eu) {
                OdTituloSecao("Cobranças")
                LinhaValor("Minha chave Pix", pe.pix ?: "Não cadastrada · opcional", null, icone = OdIcones.Notificacoes) { nav.abrir(Tela.ChavePix()) }
            }
            if (!pe.eu) {
                OdBotao("Histórico com ${pe.nome}", { nav.abrir(Tela.Historico(id)) }, tipo = OdTipoBotao.Terciario, navega = true)
                OdTituloSecao("Pessoa")
                DoisBotoes({ m ->
                    if (pe.arquivada) OdBotao("Desarquivar", { nav.vm.salvarPessoa(pe.copy(arquivada = false)); nav.toasts.mostrar("${pe.nome} voltou para a lista.") }, m)
                    else OdBotao("Arquivar", { dialogo = "arquivar" }, m, tipo = OdTipoBotao.Contornado)
                }, { m ->
                    OdBotao("Apagar", {
                        dialogo = when {
                            saldo != 0L || deve.isNotEmpty() || devem.isNotEmpty() -> "naoApaga"
                            d.temHistorico(id) -> "historico"
                            else -> "apagar"
                        }
                    }, m, tipo = OdTipoBotao.Destrutivo)
                })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    when (dialogo) {
        "arquivar" -> OdDialogo(
            "Arquivar ${pe.nome}?", "Some das listas e dos formulários, mas os saldos e o histórico continuam. Dá para desarquivar depois.",
            "Arquivar",
            {
                dialogo = null; nav.vm.salvarPessoa(pe.copy(arquivada = true)); nav.voltarDe(Tela.Pessoa(id))
                nav.toasts.mostrar("${pe.nome} foi para as arquivadas.", acao = "Desfazer", aoAgir = { nav.vm.salvarPessoa(pe) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
            },
            { dialogo = null },
        )
        "naoApaga" -> OdDialogo(
            "${pe.nome} ainda tem saldo", "Uma pessoa com saldo diferente de zero não pode ser apagada, só arquivada.",
            "Arquivar", { dialogo = "arquivar" }, { dialogo = null },
        )
        "historico" -> OdDialogo(
            "${pe.nome} aparece no histórico", "Apagar mudaria lançamentos antigos. Arquive para tirar das listas sem perder nada.",
            "Arquivar", { dialogo = "arquivar" }, { dialogo = null },
        )
        "apagar" -> OdDialogo(
            "Apagar ${pe.nome}?", "Não tem saldo nem lançamentos. Dá para desfazer logo depois.",
            "Apagar",
            {
                dialogo = null; nav.vm.apagarPessoa(id); nav.voltarDe(Tela.Pessoa(id))
                nav.toasts.mostrar("${pe.nome} saiu da lista.", OdTipoToast.Info, acao = "Desfazer", aoAgir = { nav.vm.salvarPessoa(pe) }, duracaoMs = OdMovimento.duracaoToastComAcao.toLong())
            },
            { dialogo = null },
        )
    }
    // Voltando do cadastro da chave Pix: reabre a folha de cobrança.
    LaunchedEffect(Unit) { if (nav.reabrirCobrar == id) { nav.reabrirCobrar = null; cobrar = true } }
    if (cobrar && meDeve != null) FolhaCobrar(d, nav, pe, meDeve) { cobrar = false }
}

/** Saldo de um par com os motivos: os lançamentos e eventos que o formam, com data e valor. */
@Composable
private fun PainelPar(d: Dados, s: SaldoPar, cor: androidx.compose.ui.graphics.Color, nav: Nav) {
    PainelLista {
        LinhaValor("${d.quem(s.devedor, true)} deve a ${d.quem(s.credor)}", null, reais(s.centavos), cor)
        for (m in s.motivos) {
            val o = m.origem
            LinhaValor(
                when (o) { is Origem.DeEvento -> "Evento: ${o.titulo}"; is Origem.DeLancamento -> o.titulo },
                data(o.data) + if (m.centavos < 0) " · desconta" else "",
                (if (m.centavos < 0) "−" else "+") + reais(m.centavos),
                if (m.centavos < 0) OdTema.cores.texto2 else OdTema.cores.texto,
            ) {
                when (o) { is Origem.DeEvento -> nav.abrir(Tela.Evento(o.eventoId)); is Origem.DeLancamento -> nav.editar(d, o.id) }
            }
        }
    }
}

/**
 * Folha do Cobrar: formato (Curta | Detalhada), incluir a chave Pix (ou cadastrá-la), prévia ao vivo e os botões de
 * enviar: WhatsApp e Telegram se a pessoa tiver telefone, e a folha de compartilhar do Android sempre. O formato e a
 * escolha do Pix ficam guardados para a próxima vez.
 */
@Composable
private fun FolhaCobrar(d: Dados, nav: Nav, pe: PessoaEnt, s: SaldoPar, aoFechar: () -> Unit) {
    val contexto = LocalContext.current
    val prefs = remember { contexto.getSharedPreferences("cobranca", Context.MODE_PRIVATE) }
    var formato by remember {
        mutableStateOf(runCatching { FormatoCobranca.valueOf(prefs.getString("formato", null)!!) }.getOrDefault(FormatoCobranca.CURTA))
    }
    var incluirPix by remember { mutableStateOf(prefs.getBoolean("incluirPix", true)) }
    val pix = d.eu?.pix?.takeIf { it.isNotBlank() }
    val nome = pe.apelido?.takeIf { it.isNotBlank() } ?: pe.nome
    val msg = Cobranca.mensagem(formato, nome, s.motivos, s.centavos, if (incluirPix) pix else null)
    val whatsapp = pe.telefone?.let { Cobranca.numeroWhatsApp(it) } != null
    val temTelefone = !pe.telefone.isNullOrBlank()
    val copiar = LocalClipboardManager.current

    fun cobrou() = prefs.edit().putLong("ultima-${pe.id}", System.currentTimeMillis()).apply()
    MenuFlutuante(aoFechar, titulo = "Cobrar ${pe.nome}") {
        OdSegmentado(listOf(FormatoCobranca.CURTA to "Curta", FormatoCobranca.DETALHADA to "Detalhada"), formato, {
            formato = it; prefs.edit().putString("formato", it.name).apply()
        })
        Spacer(Modifier.height(8.dp))
        if (pix != null) OdLinhaInterruptor("Incluir minha chave Pix", incluirPix, {
            incluirPix = it; prefs.edit().putBoolean("incluirPix", it).apply()
        }, descricao = pix)
        else OdItemFolha("Cadastrar chave Pix", OdIcones.Somar, navega = true) { aoFechar(); nav.abrir(Tela.ChavePix(voltarCobrando = pe.id)) }
        Spacer(Modifier.height(8.dp))
        RotuloCampo("Prévia")
        PreviaMensagem(msg)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (temTelefone) DoisBotoes(
                { m -> OdBotao("WhatsApp", { cobrou(); aoFechar(); enviar(contexto, "whatsapp", pe.telefone.orEmpty(), msg) }, m, tipo = OdTipoBotao.Primario, habilitado = whatsapp) },
                { m -> OdBotao("Telegram", { cobrou(); aoFechar(); enviar(contexto, "telegram", pe.telefone.orEmpty(), msg) }, m, tipo = OdTipoBotao.Secundario) },
            )
            if (temTelefone && !whatsapp) Nota("Falta o DDD no telefone de ${pe.nome} para abrir a conversa no WhatsApp.", OdTema.cores.aviso.texto)
            DoisBotoes({ m ->
                OdBotao("Copiar", { copiar.setText(AnnotatedString(msg)); cobrou(); aoFechar(); nav.toasts.mostrar("Mensagem copiada.") }, m, tipo = OdTipoBotao.Contornado)
            }, { m ->
                OdBotao(
                    "Compartilhar…", { cobrou(); aoFechar(); compartilhar(contexto, msg) }, m,
                    tipo = if (temTelefone) OdTipoBotao.Contornado else OdTipoBotao.Primario,
                )
            })
        }
    }
}

/** A mensagem como vai chegar: o que está entre ``` aparece em fonte monoespaçada, como no WhatsApp e no Telegram. */
@Composable
private fun PreviaMensagem(msg: String) {
    val c = OdTema.cores
    val forma = RoundedCornerShape(OdRaios.controle)
    Column(Modifier.fillMaxWidth().background(c.superficieAlta, forma).padding(12.dp)) {
        msg.split("```").forEachIndexed { i, parte ->
            // Espaço inquebrável depois do R$, para o valor não se separar do símbolo na quebra de linha.
            val texto = parte.trim('\n').replace("R$ ", "R$\u00A0")
            if (texto.isEmpty()) return@forEachIndexed
            if (i % 2 == 1) Text(
                texto, style = OdTema.tipografia.uiPequeno.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp),
                color = c.texto, softWrap = false, modifier = Modifier.padding(vertical = 4.dp).horizontalScroll(rememberScrollState()),
            )
            else Text(texto, style = OdTema.tipografia.ui, color = c.texto)
        }
    }
}

/** Quando esta pessoa foi cobrada pela última vez neste celular (0: nunca), para não cobrar em dobro. */
fun ultimaCobranca(c: Context, pessoa: Long): Long = c.getSharedPreferences("cobranca", Context.MODE_PRIVATE).getLong("ultima-$pessoa", 0L)
/** Os dados foram trocados por outros: as cobranças anotadas eram de outras pessoas. */
fun esquecerCobrancas(c: Context) = c.getSharedPreferences("cobranca", Context.MODE_PRIVATE).let { p -> p.edit().apply { p.all.keys.filter { it.startsWith("ultima-") }.forEach { remove(it) } }.apply() }

fun enviar(contexto: Context, app: String, telefone: String, msg: String) {
    val intent = when (app) {
        "whatsapp" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${Cobranca.numeroWhatsApp(telefone)}?text=${Uri.encode(msg)}"))
        "telegram" -> Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg).setPackage("org.telegram.messenger")
        else -> null
    }
    if (intent == null) { compartilhar(contexto, msg); return }
    try { contexto.startActivity(intent) } catch (e: ActivityNotFoundException) { compartilhar(contexto, msg) }
}

fun compartilhar(contexto: Context, msg: String, titulo: String = "Cobrar por") {
    contexto.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), titulo))
}

/** Seletor de contatos do Android que devolve um telefone escolhido (sem permissão de ler a agenda). */
private class EscolherContato : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data
}

@Composable
fun FormPessoa(d: Dados, nav: Nav, id: Long?) {
    val original = id?.let { d.porId[it] }
    val contexto = LocalContext.current
    var nome by rememberSaveable { mutableStateOf(original?.nome ?: "") }
    var apelido by rememberSaveable { mutableStateOf(original?.apelido ?: "") }
    var telefone by rememberSaveable { mutableStateOf(original?.telefone ?: "") }
    val repetido = nome.isNotBlank() && d.pessoas.any { it.id != id && it.nome.trim().equals(nome.trim(), ignoreCase = true) }
    val contato = rememberLauncherForActivityResult(EscolherContato()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            contexto.contentResolver.query(
                uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { nome = it }
                    c.getString(1)?.let { telefone = it }
                }
            }
        } catch (e: Exception) {
            nav.toasts.mostrar("Não deu para ler esse contato.", OdTipoToast.Erro)
        }
    }
    var salvo by remember { mutableStateOf(false) } // um segundo toque em Salvar não grava de novo
    val focoNome = remember { FocusRequester() }; val focoApelido = remember { FocusRequester() }; val focoTelefone = remember { FocusRequester() }
    fun salvar(outra: Boolean = false) {
        if (salvo) return
        val repetido = nome.isNotBlank() && (nav.vm.dados.value ?: d).pessoas.any { it.id != id && it.nome.trim().equals(nome.trim(), ignoreCase = true) }
        when {
            nome.isBlank() -> nav.toasts.mostrar("Digite o nome.", OdTipoToast.Erro)
            repetido -> nav.toasts.mostrar("Já existe alguém com esse nome. Use um sobrenome ou apelido no nome.", OdTipoToast.Erro)
            else -> {
                salvo = true
                val p = (original ?: PessoaEnt(nome = "")).copy(
                    nome = nome.trim(), apelido = apelido.trim().ifEmpty { null }, telefone = telefone.trim().ifEmpty { null },
                )
                nav.toasts.mostrar(if (original == null) "${p.nome} entrou na lista." else "Dados de ${p.nome} salvos.")
                if (outra) {
                    nome = ""; apelido = ""; telefone = ""; focoNome.requestFocus()
                    nav.vm.salvarPessoa(p) { salvo = false }
                } else { nav.vm.salvarPessoa(p); nav.voltar() }
            }
        }
    }
    TelaFormulario(if (original == null) "Adicionar pessoa" else "Editar ${original.nome}", nav, { salvar() }, habilitado = nome.isNotBlank() && !repetido, preenchido = listOf(nome, apelido, telefone)) {
        CampoTexto(nome, { nome = it }, "Nome", erro = if (repetido) "Já existe alguém com esse nome" else null, focar = original == null, foco = focoNome, aoEnter = { focoApelido.requestFocus() })
        if (original == null) DoisBotoes({ m ->
            OdBotao("Importar contato", {
                try { contato.launch(Unit) } catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Este celular não tem um app de contatos.", OdTipoToast.Erro) }
            }, m)
        }, { m -> OdBotao("Salvar e pôr outra", { salvar(outra = true) }, m, habilitado = nome.isNotBlank() && !repetido) })
        CampoTexto(apelido, { apelido = it }, "Apelido (opcional)", foco = focoApelido, aoEnter = { focoTelefone.requestFocus() })
        CampoTexto(telefone, { telefone = it }, "Telefone (opcional)", dica = "(48) 99999-9999", teclado = KeyboardType.Phone, foco = focoTelefone)
        Nota("Com telefone, o botão Cobrar abre a conversa no WhatsApp com a mensagem pronta.")
    }
}

/**
 * "Minha chave Pix": só guarda o texto da chave para pôr no fim das mensagens de cobrança. Sem integração com Pix ou
 * bancos. Vazio apaga.
 */
@Composable
fun TelaChavePix(d: Dados, nav: Nav, voltarCobrando: Long?) {
    val eu = d.eu ?: return
    var chave by rememberSaveable { mutableStateOf(eu.pix ?: "") }
    fun salvar() {
        val nova = chave.trim().ifEmpty { null }
        nav.vm.salvarPessoa(eu.copy(pix = nova))
        nav.toasts.mostrar(if (nova == null) "Chave Pix apagada." else "Chave Pix salva.")
        if (voltarCobrando != null) nav.reabrirCobrar = voltarCobrando
        nav.voltar()
    }
    OdTelaApp("Minha chave Pix", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            CampoTexto(chave, { chave = it }, "Chave Pix (opcional)", dica = "CPF, celular, e-mail ou chave aleatória", focar = true, aoEnter = { salvar() })
            Nota("Fica só neste celular (e no backup). O app não se conecta ao Pix nem a bancos: a chave só vai no fim das mensagens de cobrança, se você escolher.")
            OdBotao("Salvar", { salvar() }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario)
        }
    }
}
