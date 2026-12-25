# Progresso: 15 ciclos de crítica e melhoria

Início: 25/12/2026 13:33 UTC. Ponto de volta: tag `pre-melhorias`. Versão de partida: 0.4.0 (versionCode 5).

Como retomar: ler esta tabela, `git log`, e seguir no próximo ciclo. Fotos de cada tela sem emulador:
`./gradlew testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta`. Um Gradle por vez no servidor.

| Ciclo | Área | O que mudou |
|---|---|---|
| base | testes | Testes de tela com Robolectric e Roborazzi: abrem o app inteiro com o banco de verdade |
| 1 | início e navegação | Formulário e telas abertas sobrevivem a girar a tela e a o sistema encerrar o app; voltar mantém rolagem, aba e filtros; transição curta entre telas; evento novo não volta mais sozinho ao início |
| 2 | dados e fluidez | Banco lido numa transação só e saldos calculados fora da linha da interface (3.000 lançamentos: 300 ms que travavam a tela); gasto pago não pisca mais como não pago; dois toques em Salvar gravam um só |

## Decisões conservadoras (para o André rever)

## Tentado e desfeito

## Sugestões grandes (não implementadas)

## Próxima área

Ciclo 3: lançar gasto (Salvar sempre à vista, busca de pessoas mais enxuta).
