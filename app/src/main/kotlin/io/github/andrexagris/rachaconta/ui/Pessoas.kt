package io.github.andrexagris.rachaconta.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
    var verArquivadas by remember { mutableStateOf(false) }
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
            OdPainel {
                for (pe in d.ativas) LinhaPessoa(d, pe) { nav.abrir(Tela.Pessoa(pe.id)) }
            }
            if (d.ativas.size > 1) OdBotao("Adicionar pessoa", { nav.abrir(Tela.FormPessoa(null)) }, icone = OdIcones.Somar, navega = true)
            if (arquivadas.isNotEmpty()) {
                OdBotao(if (verArquivadas) "Esconder arquivadas" else "Arquivadas (${arquivadas.size})", { verArquivadas = !verArquivadas }, tipo = OdTipoBotao.Terciario)
                if (verArquivadas) OdPainel { for (pe in arquivadas) LinhaPessoa(d, pe) { nav.abrir(Tela.Pessoa(pe.id)) } }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LinhaPessoa(d: Dados, pe: PessoaEnt, aoTocar: () -> Unit) {
    val s = d.liqGeral[pe.id] ?: 0L
    LinhaValor(
        pe.nome + (if (pe.eu) " (você)" else ""),
        when { s > 0 -> "tem a receber"; s < 0 -> "tem a pagar"; else -> "sem saldo na conta geral" } + (pe.apelido?.let { " · $it" } ?: ""),
        if (s != 0L) reais(s) else null, if (s > 0) corReceber() else corPagar(), aoTocar = aoTocar,
    )
}

@Composable
fun TelaPessoa(d: Dados, nav: Nav, id: Long) {
    val pe = d.porId[id] ?: run { nav.voltar(); return }
    val contexto = LocalContext.current
    val deve = d.paresGeral.filter { it.devedor == id }
    val devem = d.paresGeral.filter { it.credor == id }
    val saldo = d.liqGeral[id] ?: 0L
    var dialogo by remember { mutableStateOf<String?>(null) }
    var cobrar by remember { mutableStateOf(false) }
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
                Text(if (pe.eu) "Seu saldo na conta geral" else "Saldo na conta geral", style = OdTema.tipografia.uiPequeno, color = OdTema.cores.texto2)
                ValorGrande(
                    when { saldo > 0 -> "Recebe ${reais(saldo)}"; saldo < 0 -> "Paga ${reais(saldo)}"; else -> "Tudo acertado" },
                    when { saldo > 0 -> corReceber(); saldo < 0 -> corPagar(); else -> OdTema.cores.texto2 },
                )
            }
            if (meDeve != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OdBotao("Cobrar ${reais(meDeve.centavos)}", { if (pe.telefone.isNullOrBlank()) compartilhar(contexto, mensagemCobranca(d, pe, meDeve)) else cobrar = true }, tipo = OdTipoBotao.Primario)
            }
            if (deve.isEmpty() && devem.isEmpty()) OdAjuda("Nenhum saldo com ninguém na conta geral. Eventos abertos só entram aqui quando forem fechados.")
            if (deve.isNotEmpty()) {
                OdTituloSecao(if (pe.eu) "Você deve" else "${pe.nome} deve")
                for (s in deve) PainelPar(d, s, d.nome(s.credor), corPagar(), nav)
            }
            if (devem.isNotEmpty()) {
                OdTituloSecao(if (pe.eu) "Devem a você" else "Devem a ${pe.nome}")
                for (s in devem) PainelPar(d, s, d.nome(s.devedor), corReceber(), nav)
            }
            if (pe.eu) {
                OdTituloSecao("Cobranças")
                LinhaValor("Minha chave Pix", pe.pix ?: "Não cadastrada · opcional", null, icone = OdIcones.Notificacoes) { nav.abrir(Tela.ChavePix()) }
            }
            if (!pe.eu) {
                OdTituloSecao("Pessoa")
                if (pe.telefone != null) LinhaValor("Cobrar por", nomeCanal(pe.canal) ?: "Perguntar a cada vez", null, icone = OdIcones.Notificacoes) { dialogo = "canal" }
                if (pe.arquivada) OdBotao("Desarquivar", { nav.vm.salvarPessoa(pe.copy(arquivada = false)); nav.toasts.mostrar("${pe.nome} voltou para a lista.") })
                else OdBotao("Arquivar", { dialogo = "arquivar" }, tipo = OdTipoBotao.Contornado)
                OdBotao("Apagar", {
                    dialogo = when {
                        saldo != 0L || deve.isNotEmpty() || devem.isNotEmpty() -> "naoApaga"
                        d.temHistorico(id) -> "historico"
                        else -> "apagar"
                    }
                }, tipo = OdTipoBotao.Destrutivo)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    when (dialogo) {
        "arquivar" -> OdDialogo(
            "Arquivar ${pe.nome}?", "Some das listas e dos formulários, mas os saldos e o histórico continuam. Dá para desarquivar depois.",
            "Arquivar", { nav.vm.salvarPessoa(pe.copy(arquivada = true)); dialogo = null; nav.voltar(); nav.toasts.mostrar("${pe.nome} arquivada.") }, { dialogo = null },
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
            "Apagar ${pe.nome}?", "Ela não tem saldo nem lançamentos. Isso não se desfaz.",
            "Apagar", { nav.vm.apagarPessoa(id); dialogo = null; nav.voltar(); nav.toasts.mostrar("${pe.nome} apagada.") }, { dialogo = null },
            destrutivo = true,
        )
        "canal" -> MenuFlutuante({ dialogo = null }, titulo = "Cobrar ${pe.nome} por") {
            for ((idc, nome) in CANAIS + (null to "Perguntar a cada vez")) OdItemFolha(nome + if (pe.canal == idc) " ✓" else "") {
                nav.vm.salvarPessoa(pe.copy(canal = idc)); dialogo = null
            }
        }
    }
    if (cobrar && meDeve != null) {
        val msg = mensagemCobranca(d, pe, meDeve)
        if (pe.canal != null) { cobrar = false; enviar(contexto, pe.canal, pe.telefone!!, msg) }
        else FolhaCobrar(pe, { cobrar = false }) { canal, lembrar ->
            cobrar = false
            if (lembrar) nav.vm.salvarPessoa(pe.copy(canal = canal))
            enviar(contexto, canal, pe.telefone!!, msg)
        }
    }
}

/** Saldo de um par com os motivos: os lançamentos e eventos que o formam, com data e valor. */
@Composable
private fun PainelPar(d: Dados, s: SaldoPar, outro: String, cor: androidx.compose.ui.graphics.Color, nav: Nav) {
    OdPainel {
        LinhaValor(outro, "${d.quem(s.devedor, true)} deve a ${d.quem(s.credor)}", reais(s.centavos), cor)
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

val CANAIS = listOf("whatsapp" to "WhatsApp", "telegram" to "Telegram", "sms" to "Mensagem (SMS)", "outro" to "Outro aplicativo")
fun nomeCanal(c: String?) = CANAIS.firstOrNull { it.first == c }?.second

@Composable
private fun FolhaCobrar(pe: PessoaEnt, aoFechar: () -> Unit, aoEscolher: (String, Boolean) -> Unit) {
    var lembrar by remember { mutableStateOf(true) }
    MenuFlutuante(aoFechar, titulo = "Cobrar ${pe.nome} por") {
        for ((id, nome) in CANAIS) OdItemFolha(nome) { aoEscolher(id, lembrar) }
        OdLinhaInterruptor("Lembrar para ${pe.nome}", lembrar, { lembrar = it }, descricao = "Dá para trocar depois na tela da pessoa.")
    }
}

/** "Oi, B! Pelo Rolê do shopping e pelo Uber, ficou R$ 23,50." */
fun mensagemCobranca(d: Dados, pe: PessoaEnt, s: SaldoPar): String {
    val titulos = s.motivos.filter { it.centavos > 0 }.map { m ->
        when (val o = m.origem) { is Origem.DeEvento -> o.titulo; is Origem.DeLancamento -> o.titulo }
    }.distinct()
    val motivos = when {
        titulos.isEmpty() -> ""
        titulos.size == 1 -> "Pelo ${titulos[0]}, "
        titulos.size <= 4 -> "Pelo " + titulos.dropLast(1).joinToString(", pelo ") + " e pelo ${titulos.last()}, "
        else -> "Pelo " + titulos.take(3).joinToString(", pelo ") + " e outros, "
    }
    val nome = pe.apelido?.takeIf { it.isNotBlank() } ?: pe.nome
    return "Oi, $nome! ${motivos}ficou ${reais(s.centavos)}."
}

private fun soDigitos(tel: String): String {
    val d = tel.filter { it.isDigit() }
    return if (d.length in 10..11 && !tel.trim().startsWith("+")) "55$d" else d
}

fun enviar(contexto: Context, canal: String, telefone: String, msg: String) {
    val intent = when (canal) {
        "whatsapp" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${soDigitos(telefone)}?text=${Uri.encode(msg)}"))
        "telegram" -> Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg).setPackage("org.telegram.messenger")
        "sms" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + telefone.filter { it.isDigit() || it == '+' })).putExtra("sms_body", msg)
        else -> null
    }
    if (intent == null) { compartilhar(contexto, msg); return }
    try { contexto.startActivity(intent) } catch (e: ActivityNotFoundException) { compartilhar(contexto, msg) }
}

fun compartilhar(contexto: Context, msg: String) {
    contexto.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), "Cobrar por"))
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
    var nome by remember { mutableStateOf(original?.nome ?: "") }
    var apelido by remember { mutableStateOf(original?.apelido ?: "") }
    var telefone by remember { mutableStateOf(original?.telefone ?: "") }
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
    fun salvar() {
        val repetido = nome.isNotBlank() && (nav.vm.dados.value ?: d).pessoas.any { it.id != id && it.nome.trim().equals(nome.trim(), ignoreCase = true) }
        when {
            nome.isBlank() -> nav.toasts.mostrar("Digite o nome.", OdTipoToast.Erro)
            repetido -> nav.toasts.mostrar("Já existe alguém com esse nome. Use um sobrenome ou apelido no nome.", OdTipoToast.Erro)
            else -> {
                val p = (original ?: PessoaEnt(nome = "")).copy(
                    nome = nome.trim(), apelido = apelido.trim().ifEmpty { null }, telefone = telefone.trim().ifEmpty { null },
                )
                nav.vm.salvarPessoa(p)
                nav.toasts.mostrar(if (original == null) "${p.nome} adicionada." else "Dados de ${p.nome} salvos.")
                nav.voltar()
            }
        }
    }
    OdTelaApp(if (original == null) "Adicionar pessoa" else "Editar ${original.nome}", aoVoltar = { nav.voltar() }, toasts = nav.toasts) { p ->
        OdColuna(p) {
            if (original == null) OdBotao("Importar dos contatos", {
                try { contato.launch(Unit) } catch (e: ActivityNotFoundException) { nav.toasts.mostrar("Este celular não tem um app de contatos.", OdTipoToast.Erro) }
            }, Modifier.fillMaxWidth(), icone = OdIcones.Usuarios)
            CampoTexto(nome, { nome = it }, "Nome", erro = if (repetido) "Já existe alguém com esse nome" else null)
            CampoTexto(apelido, { apelido = it }, "Apelido (opcional)")
            CampoTexto(telefone, { telefone = it }, "Telefone (opcional)", dica = "(48) 99999-9999", teclado = KeyboardType.Phone)
            Nota("Com telefone, o botão Cobrar abre o WhatsApp, o Telegram ou o SMS com um resumo pronto.")
            OdBotao("Salvar", { salvar() }, Modifier.fillMaxWidth(), tipo = OdTipoBotao.Primario, habilitado = nome.isNotBlank() && !repetido)
        }
    }
}

/**
 * "Minha chave Pix": só guarda o texto da chave para pôr no fim das mensagens de cobrança. Sem integração com Pix ou
 * bancos. Vazio apaga.
 */
@Composable
fun TelaChavePix(d: Dados, nav: Nav, voltarCobrando: Long?) {
    val eu = d.eu ?: run { nav.voltar(); return }
    var chave by remember { mutableStateOf(eu.pix ?: "") }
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
