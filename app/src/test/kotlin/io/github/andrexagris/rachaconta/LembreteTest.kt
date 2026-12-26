package io.github.andrexagris.rachaconta

import android.app.NotificationManager
import android.app.job.JobScheduler
import io.github.andrexagris.rachaconta.dados.Dados
import io.github.andrexagris.rachaconta.dados.Lembrete
import io.github.andrexagris.rachaconta.dados.dividasComigo
import io.github.andrexagris.rachaconta.dados.paraDados
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LembreteTest : BaseTelas() {
    private val app get() = RuntimeEnvironment.getApplication()
    private val base: LocalDate = Instant.ofEpochMilli(Exemplo.base).atZone(ZoneId.systemDefault()).toLocalDate()
    private val d: Dados get() = Exemplo.cheio.paraDados()

    @Test fun soMinhasDividasDaContaGeral() {
        val x = d.dividasComigo(base); assertEquals(setOf(2L, 3L, 4L, 6L), x.map { it.pessoa }.toSet()); assertEquals(10, x.first { it.nome == "Carla" }.dias) // do evento fechado
        assertEquals("Ana te deve R$ 23,68, há 4 dias.", x.first { it.nome == "Ana" }.texto); assertTrue(x.first { it.nome == "Elisa" }.texto.startsWith("Você deve a Elisa:"))
    }

    @Test fun avisaUmaVezPorPrazo() {
        assertEquals(0, Lembrete.conferir(app, d, base).size); Lembrete.mudar(app, 5)
        assertEquals(1, app.getSystemService(JobScheduler::class.java).allPendingJobs.size)
        val primeiro = Lembrete.conferir(app, d, base); assertEquals(listOf("Carla"), primeiro.map { it.nome }); assertEquals(0, Lembrete.conferir(app, d, base).size)
        assertEquals(setOf("Ana", "Bruno", "Elisa"), Lembrete.conferir(app, d, base.plusDays(4)).map { it.nome }.toSet()); assertEquals(listOf("Carla"), Lembrete.conferir(app, d, base.plusDays(5)).map { it.nome })
        Lembrete.notificar(app, primeiro); val n = app.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        assertTrue(n.extras.getCharSequence("android.text").toString().startsWith("Você deve a Carla")); assertEquals(null, n.publicVersion.extras.getCharSequence("android.text"))
        Lembrete.mudar(app, null); assertEquals(0, app.getSystemService(JobScheduler::class.java).allPendingJobs.size); assertEquals(0, Lembrete.conferir(app, d, base.plusDays(90)).size)
    }

    @Test fun ligarPelaTelaEVerNoInicio() {
        val velho = Exemplo.cheio.copy(lancamentos = Exemplo.cheio.lancamentos.map { it.copy(dataHora = it.dataHora - 400 * Exemplo.DIA) }); abrir(velho)
        assertEquals(0, contar("Dívida antiga", true)); tocar("Mais"); tocar("Lembrar de dívida antiga"); esperar { existe("Prazo em dias") }; foto("lembrete"); assertEquals(30, Lembrete.prazo(app))
        tocar("Início"); esperar { existe("Dívida antiga: há", true) }; foto("inicio-lembrete"); Lembrete.mudar(app, null)
    }
}
