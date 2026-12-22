package io.github.andrexagris.rachaconta

import io.github.andrexagris.rachaconta.dados.Backup
import io.github.andrexagris.rachaconta.dados.EventoEnt
import io.github.andrexagris.rachaconta.dados.LancamentoEnt
import io.github.andrexagris.rachaconta.dados.LinhaEventoEnt
import io.github.andrexagris.rachaconta.dados.PagadorEnt
import io.github.andrexagris.rachaconta.dados.ParticipacaoEnt
import io.github.andrexagris.rachaconta.dados.ParticipanteEventoEnt
import io.github.andrexagris.rachaconta.dados.PessoaEnt
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTest {
    @Test fun idaEVoltaSemPerderNada() {
        val b = Backup(
            pessoas = listOf(PessoaEnt(1, "Eu", eu = true, pix = "eu@exemplo.com"), PessoaEnt(2, "Ana", "Aninha", "+55 48 99999-0000", canal = "whatsapp"), PessoaEnt(3, "João", arquivada = true)),
            eventos = listOf(EventoEnt(1, "Rolê do shopping", 1_700_000_000_000, fechado = true)),
            participantesEvento = listOf(ParticipanteEventoEnt(1, 1), ParticipanteEventoEnt(1, 2)),
            lancamentos = listOf(
                LancamentoEnt(1, "GASTO", "Açaí", 6000, 1_700_000_000_000, null, "PARTES"),
                LancamentoEnt(2, "GASTO", "Restaurante", 10000, 1_700_000_100_000, 1, "IGUAL"),
            ),
            pagadores = listOf(PagadorEnt(1, 2, 6000)),
            participacoes = listOf(ParticipacaoEnt(1, 1, 2), ParticipacaoEnt(1, 2, 1)),
            linhasEvento = listOf(LinhaEventoEnt(1, 1, 1, 2, 1800)),
        )
        val json = Json { prettyPrint = true; encodeDefaults = true }
        val texto = json.encodeToString(Backup.serializer(), b)
        val lido = Json { ignoreUnknownKeys = true }.decodeFromString(Backup.serializer(), texto)
        assertEquals(b, lido)
        assertEquals("eu@exemplo.com", lido.pessoas.first { it.eu }.pix)
    }

    @Test fun backupAntigoSemChavePixAindaAbre() {
        val antigo = """{"app":"RachaConta","versao":1,"pessoas":[{"id":1,"nome":"Eu","eu":true}],"eventos":[],"participantesEvento":[],
            "lancamentos":[],"pagadores":[],"participacoes":[],"linhasEvento":[]}"""
        val lido = Json { ignoreUnknownKeys = true }.decodeFromString(Backup.serializer(), antigo)
        assertEquals(null, lido.pessoas.single().pix)
    }
}
