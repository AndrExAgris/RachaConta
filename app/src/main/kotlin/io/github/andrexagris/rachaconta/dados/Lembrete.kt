package io.github.andrexagris.rachaconta.dados

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.andrexagris.rachaconta.MainActivity
import io.github.andrexagris.rachaconta.R
import io.github.andrexagris.rachaconta.logica.DividaAntiga
import io.github.andrexagris.rachaconta.logica.SaldoPar
import io.github.andrexagris.rachaconta.logica.Saldos
import io.github.andrexagris.rachaconta.logica.Valor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Uma dívida entre mim e [pessoa] na conta geral, com a idade dela em dias. */
data class DividaComigo(val pessoa: Long, val nome: String, val meDeve: Boolean, val centavos: Long, val desde: LocalDate, val dias: Int) {
    val texto: String get() = (if (meDeve) "$nome te deve" else "Você deve a $nome:") + " ${Valor.formatar(centavos)}, " + idade(dias) + "."
}

/** "há 45 dias", "há 1 dia", "desde hoje". */
fun idade(dias: Int) = when (dias) { 0 -> "desde hoje"; 1 -> "há 1 dia"; else -> "há $dias dias" }

fun SaldoPar.diasDeDivida(hoje: LocalDate = LocalDate.now()) = DividaAntiga.dias(LocalDate.ofEpochDay(diaDe(Saldos.desde(this))), hoje)

/** Minhas dívidas da conta geral, nos dois sentidos, da mais antiga à mais nova. */
fun Dados.dividasComigo(hoje: LocalDate = LocalDate.now()): List<DividaComigo> = paresGeral.filter { it.devedor == euId || it.credor == euId }.map { s ->
    val outro = if (s.devedor == euId) s.credor else s.devedor
    val desde = LocalDate.ofEpochDay(diaDe(Saldos.desde(s)))
    DividaComigo(outro, nome(outro), s.credor == euId, s.centavos, desde, DividaAntiga.dias(desde, hoje))
}.sortedByDescending { it.dias }

/**
 * Lembrete de dívida antiga: desligado até a pessoa escolher um prazo. Uma vez por dia o Android acorda o app por um
 * instante, sem internet, e sai uma notificação se alguma dívida completou o prazo.
 */
object Lembrete {
    private const val CANAL = "dividas"; private const val TAREFA = 1; private const val AVISO = 1
    const val MAX_DIAS = 999
    private fun prefs(c: Context) = c.getSharedPreferences("lembrete", Context.MODE_PRIVATE)

    /** Prazo em dias, ou null com o lembrete desligado. */
    fun prazo(c: Context): Int? = prefs(c).getInt("prazo", 0).takeIf { it in 1..MAX_DIAS }

    fun mudar(c: Context, dias: Int?) {
        // Um prazo novo começa do zero: as dívidas que já passaram dele são avisadas de novo.
        prefs(c).edit().clear().putInt("prazo", dias ?: 0).apply()
        agendar(c)
    }

    /** Os dados foram trocados por outros: os avisos já dados eram de outras pessoas. */
    fun esquecerAvisos(c: Context) = prefs(c).edit().apply { prefs(c).all.keys.filter { it.startsWith("aviso-") }.forEach { remove(it) } }.apply()

    /** Agenda (ou cancela) a conferência diária. Chamar de novo não reinicia a contagem de uma já agendada. */
    fun agendar(c: Context) {
        val agenda = c.getSystemService(JobScheduler::class.java)
        if (prazo(c) == null) { agenda.cancel(TAREFA); return }
        if (agenda.getPendingJob(TAREFA) != null) return
        agenda.schedule(JobInfo.Builder(TAREFA, ComponentName(c, ServicoLembrete::class.java)).setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(6)).setPersisted(true).build())
    }

    /** Dívidas a avisar hoje. Marca como avisadas as que devolve. */
    fun conferir(c: Context, d: Dados, hoje: LocalDate = LocalDate.now()): List<DividaComigo> {
        val prazo = prazo(c) ?: return emptyList(); val p = prefs(c)
        val avisar = d.dividasComigo(hoje).filter { x ->
            DividaAntiga.avisar(x.desde, p.getLong("aviso-${x.pessoa}", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { LocalDate.ofEpochDay(it) }, prazo, hoje)
        }
        if (avisar.isNotEmpty()) p.edit().apply { avisar.forEach { putLong("aviso-${it.pessoa}", hoje.toEpochDay()) } }.apply()
        return avisar
    }

    fun podeNotificar(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun notificar(c: Context, dividas: List<DividaComigo>) {
        if (dividas.isEmpty()) return
        val gerente = c.getSystemService(NotificationManager::class.java)
        gerente.createNotificationChannel(NotificationChannel(CANAL, "Dívidas antigas", NotificationManager.IMPORTANCE_DEFAULT))
        val titulo = if (dividas.size == 1) "Dívida antiga" else "${dividas.size} dívidas antigas"
        val abrir = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(c, CANAL).setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(dividas.first().texto)
            .setStyle(Notification.BigTextStyle().bigText(dividas.take(8).joinToString("\n") { it.texto } + if (dividas.size > 8) "\ne mais ${dividas.size - 8}." else ""))
            // Com a tela bloqueada, só o título: nomes e valores não aparecem.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(c, CANAL).setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).build())
            .setContentIntent(abrir).setAutoCancel(true).build()
        gerente.notify(AVISO, n)
    }
}

/** A conferência diária do [Lembrete]. */
class ServicoLembrete : JobService() {
    private var tarefa: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        tarefa = CoroutineScope(Dispatchers.IO).launch {
            try { if (Lembrete.podeNotificar(this@ServicoLembrete)) Lembrete.notificar(this@ServicoLembrete, Lembrete.conferir(this@ServicoLembrete, Banco.de(this@ServicoLembrete).dao().tudo().paraDados())) }
            catch (e: Exception) { /* Tenta de novo no dia seguinte. */ }
            finally { jobFinished(params, false) }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { tarefa?.cancel(); return false }
}
