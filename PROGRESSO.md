# Progresso

## Rodada de dezembro de 2026 (versão 0.6.0)

Início: 26/12/2026. Ponto de volta: tag local `antes-rodada-dez-2026`. Versão de partida: 0.5.0 (versionCode 6, APK de 3.955.667 bytes).

Como retomar: ver a tabela e o `git log`. Testes: `./gradlew testDebugUnitTest`. Imagens das telas: `-Pfotos=/pasta` (a pasta precisa existir para o PDF e a imagem do rolê).

| Item | Situação |
|---|---|
| Observação no gasto | feito |
| Gastos recorrentes (intervalo, pausa, fim, sem repetir período) | feito |
| Lembrete de dívida antiga (prazo escolhido) | feito |
| Foto no gasto (comprimida, no backup) | feito |
| Exportar rolê em PDF ou imagem | feito |
| Mandar rolê por arquivo e importar cópia | feito |
| Rodízio do centavo, gravado no gasto | feito |
| Remover o campo "canal" (migração 2 para 3) | feito |
| Rodadas de autocrítica 1 a 5 | feito |
| Entrega 0.6.0 | tag `v0.6.0`, publicada pelo GitHub Actions |

### Como ficou por dentro

- **Banco versão 3.** Esquemas em `app/schemas`. A migração refaz a tabela `pessoa` sem `canal` e grava em `participacao.sobra` quem ficou com o centavo em cada gasto antigo, pela regra antiga: nenhum valor muda, nem se alguém trocar de nome depois. O teste usa um banco e um backup gravados pelo código da 0.5.0 (`app/src/test/resources/v0.5.0`), com o valor de cada parte e saldo que ela calculava.
- **Rodízio.** O centavo que sobra vai para quem recebeu um há mais tempo; se sobram vários, um para cada. Editar um gasto sem mexer na divisão mantém a escolha.
- **Recorrentes.** Lançados quando o app abre ou volta para a frente. Três travas contra repetir: contador de períodos, o último dia lançado e um índice único no banco.
- **Fotos.** Arquivos JPEG na pasta do app (até 1600 px e perto de 450 KB, sem metadados); o banco guarda o nome. Foto sem uso é apagada ao abrir o app, depois de um dia.
- **Arquivos.** O backup passou a ser `.zip` (dados.json e fotos); o `.json` antigo continua abrindo. O rolê vai em `.rachaconta` (mesmo formato), e tudo o que chega é conferido.

### Rodada 1: pedido e regras

Item por item da seção 3 contra o app, e as contas de cada tela nova.

- No PDF e na imagem, a parte de cada um somava também os gastos em aberto, mas o saldo não: "pagou 95, parte 125,85, recebe 49,15" não fechava. Agora o que está em aberto fica fora da conta de cada um, com o valor escrito no topo.
- Com pagamentos dentro do rolê, o saldo também não batia com "pagou menos parte". Entrou "já acertou" e "já recebeu".
- O rodízio podia deixar alguém dois ou mais centavos à frente dos outros, porque só olhava quando cada um recebeu pela última vez. Virou uma fila: num grupo que não muda, ninguém fica mais de um centavo à frente (teste com 400 gastos).
- Conferido sem achar problema: canal removido do banco, do backup e das telas; nada de Pix com valor ou QR Code; nenhum gasto da 0.5.0 muda de valor; o mesmo período não entra duas vezes; o rolê repetido avisa; sem travessão nos textos.

### Rodada 2: erros e dados

Arquivos inválidos, cortados e adulterados, falta de espaço, girar ou sair no meio, dados antigos.

- Girar o celular ou trocar de aba enquanto o backup era salvo podia deixar um arquivo pela metade, sem aviso. Salvar e importar agora rodam fora da tela, e um backup que falha é apagado do lugar.
- Girar durante a importação de um backup podia perder o Desfazer. Ele agora fica guardado fora da tela por 30 segundos.
- Sem espaço para as fotos, a importação seguia sem elas. Agora para e avisa, e os dados de antes ficam como estavam.
- Um rolê com muitas fotos passava do limite de quem recebe. O app avisa ao mandar.
- Um gasto com data antes de 1970 (o calendário aceita desde 1900) fazia o rolê ser recusado por quem recebe.
- Um gasto recorrente com defeito, vindo de um backup mexido à mão, poderia fechar o app toda vez que abrisse. Agora só avisa.
- Trocar os dados por um backup zera os avisos já dados do lembrete, que eram de outras pessoas.
- Conferido sem achar problema: 20 formas de rolê adulterado, arquivo vazio, cortado, que incha ao abrir e JSON muito aninhado são recusados com mensagem; foto falsa ou grande demais fica de fora; os rolês de um backup da 0.5.0 vão e voltam iguais.

### Rodada 3: uso e aparência

Imagens renderizadas (não de um celular) das telas novas e alteradas: Galaxy A24, tela de 360 dp com letra 1,3 e celular deitado. O corte de texto e os 48 dp também são conferidos por teste (`LayoutNovasTest`).

- O botão "Tirar foto do gasto" parecia abrir a câmera, mas apagava a foto. Virou "Remover foto".
- Tocar em Repetir abria as opções fora da vista. A tela agora rola até elas.
- "Semanas" aparecia cortado com letra grande. Os intervalos viraram botões que quebram a linha.
- A linha do prazo do lembrete ficava colada nas bordas, e não dizia no título que eram dias.
- Exportar usava o ícone de copiar, e tirar foto, o de somar. Entraram cinco ícones no traço do Open Design (`ui/Icones.kt`).

### Rodada 4: desempenho

Medido no servidor, não num celular, com 5.000 gastos e 200 fotos (`DesempenhoTest`).

- O formulário de gasto refazia a fila do rodízio, que percorre todos os gastos, a cada letra digitada. Agora só quando os dados ou as pessoas mudam. Medida: 33 ms por vez com 5.000 gastos, que num celular seria uma travada visível.
- Ao abrir, o app lia o banco inteiro mais uma vez só para achar fotos sem uso. Virou uma consulta só dos nomes das fotos.
- Tempos: saldos 0,2 s; comprimir foto de 12 MP 0,2 s; salvar backup com 200 fotos (80 MB) 1,4 s e abrir 0,4 s; imagem de 110 gastos 2 s; lançar 366 recorrentes atrasados de uma vez 3,5 s, fora da linha da tela.
- Memória: as fotos do backup passam direto de arquivo para arquivo; a imagem do rolê tem no máximo 14.000 pontos de altura (perto de 30 MB); a foto é lida já reduzida.
- Bateria: uma conferência por dia, só com o lembrete ligado. Os recorrentes não acordam o celular.
- APK sem assinatura: 4.051.391 bytes, contra 3.951.571 da versão anterior (mais 100 KB). Nenhuma biblioteca nova.

### Rodada 5: revisão final

- Saíram três funções sem uso (`motivosDoPar`, `paresEvento`, `Espaco`) e os imports que sobravam.
- Entrou um teste do começo ao fim como pessoa nova: app vazio, pessoas, rolê, gasto com observação, arquivo, e a importação num celular vazio, com o mesmo saldo para cada pessoa.
- Conferidos os textos do app, README, notas, CLAUDE.md, PLANO.md, PENDENCIAS.md e os créditos.

# Histórico: 15 ciclos de crítica e melhoria (versão 0.5.0)

Início: 25/12/2026 13:33 UTC. Ponto de volta: tag `pre-melhorias`. Versão de partida: 0.4.0 (versionCode 5).

Como retomar: ler esta tabela, `git log`, e seguir no próximo ciclo. Fotos de cada tela sem emulador:
`./gradlew testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta`. Um Gradle por vez no servidor.

| Ciclo | Área | O que mudou |
|---|---|---|
| base | testes | Testes de tela com Robolectric e Roborazzi: abrem o app inteiro com o banco de verdade |
| 1 | início e navegação | Formulário e telas abertas sobrevivem a girar a tela e a o sistema encerrar o app; voltar mantém rolagem, aba e filtros; transição curta entre telas; evento novo não volta mais sozinho ao início |
| 2 | dados e fluidez | Banco lido numa transação só e saldos calculados fora da linha da interface (3.000 lançamentos: 300 ms que travavam a tela); gasto pago não pisca mais como não pago; dois toques em Salvar gravam um só |
| 3 | lançar gasto | Salvar fixo acima do teclado, com um resumo do que vai ser salvo; a busca de pessoas virou um chip (dois campos grandes a menos); Enter no valor fecha o teclado e mostra as pessoas |
| 4 | lançar gasto | Títulos de sempre em chips; "Mesmos de…" repete o grupo do último gasto; "Dividir os R$ X que faltam" completa os valores; partes alinhadas |
| 5 | pagamento e dívida | Saldos existentes sugeridos: um toque preenche valor e pessoas; na tela da pessoa, "Já me pagou" e "Paguei R$ X"; o resumo diz o que ainda falta ou quem passa a dever |
| 6 | acerto direto e otimizado | Tocar numa transferência explica o motivo; as suas vêm primeiro; "Pagou outro valor"; pagamento marcado tem Desfazer; dívidas que se anulam em círculo (sobravam depois de pagar tudo pelo Otimizado) são avisadas e podem ser zeradas |
| 7 | eventos | Sua parte e seu saldo no cartão do evento; participantes entram com um toque cada, sem reabrir o menu; apagar e fechar evento têm Desfazer; prévia do fechamento em lista; nome já com o teclado aberto |
| 8 | início e saldos | Cada saldo diz de onde vem (te deve · Uber, Açaí); seu saldo no cartão do evento; listas mais compactas; datas curtas (hoje, ontem); "Você pagou" no lugar de "Pago por Eu"; tocar no topo abre o detalhe |
| 9 | pessoas | Cadastro em série ("Salvar e pôr outra"), nome já com o teclado aberto, busca com mais de 8 pessoas, saldo comigo na lista e em primeiro na tela da pessoa, arquivar e apagar com Desfazer, textos sem supor gênero |
| 10 | cobrar e mensagens com Pix | WhatsApp abre mesmo com zero antes do DDD (048…) e avisa quando falta o DDD; mensagem curta sem "Pelo pizza"; botão Copiar; "Mandar o acerto no grupo" no evento |
| 11 | histórico | Agrupado por mês, com busca por título ou pessoa, total do que foi filtrado, Limpar filtros; só desenha o que está à vista (2.000 lançamentos abrem na hora) |
| 12 | backup e configurações | Arquivo danificado ou de versão mais nova é recusado (antes entrava e o app não abria mais); importar tem Desfazer; mostra a data do último backup; sobrescrever um arquivo maior não deixa restos; teste da migração do banco |
| 13 | lançar gasto (de novo) | Voltar com algo preenchido pergunta antes de descartar (em todos os formulários); valores muito altos com vários pagadores ou partes não estouram mais a conta |
| 14 | telas pequenas e fonte grande | Nenhum texto cortado nem alvo menor que 48 dp em tela de 360 dp com fonte 1,3 (o botão mostrava "Cobrar R$" sem o valor); botões lado a lado se empilham; o R$ não se separa do número; teste que confere isso em todas as telas |
| 15 | um rolê inteiro (revisão geral) | "Onde lançar?" logo depois do valor quando há evento aberto (antes ficava no fim do formulário, e o gasto do rolê ia para a conta geral sem perceber); teste que faz um rolê inteiro pela tela, do app vazio até cobrar |

## Decisões conservadoras (para o André rever)

- Nada vem pré-marcado no gasto (pagador e divisão), como já era: só atalhos de um toque ("Mesmos de…", "Todos").
- Dívidas que se anulam em círculo só são zeradas com um toque explícito, nunca sozinhas.
- O título do gasto continua obrigatório.
- O texto da mensagem curta de cobrança mudou ("Oi, Ana! Ficou R$ 23,68 entre a gente (…)."), e a asserção do teste antigo mudou junto.
- Voltar com algo preenchido agora pede confirmação.
- Fechar evento, apagar e importar continuam pedindo confirmação, mesmo com Desfazer.

## Tentado e desfeito

- Ciclo 15: deixar só o aviso (toast) mais novo na tela. A fila é interna do Open Design e a cópia não se edita aqui; virou sugestão.

## Sugestões grandes (não implementadas)

- Atalho no ícone do app e widget "Novo gasto".
- Compartilhar um evento com quem está no rolê (arquivo ou sincronização), para outra pessoa lançar também.
- Backup automático numa pasta escolhida.
- Lembrete para cobrar dívida antiga.
- Opção para já abrir o gasto com "eu paguei, dividido entre todos do evento".
- No Open Design: avisos em sequência não se empilharem (até três cobrem parte do formulário).

## Próxima área

Nenhuma: os 15 ciclos terminaram e saíram na versão 0.5.0.
