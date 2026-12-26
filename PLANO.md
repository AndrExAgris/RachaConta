# Plano: Racha Conta (RachaConta)

Este plano manda o Claude Code criar o app Android Racha Conta do zero até uma release instalável pelo Obtainium. André idealiza, desenha, decide o conteúdo e testa; o Claude Code programa.

O plano tem três partes: as **Instruções gerais**, a seção específica do app (**Racha Conta**) e o **Roteiro de execução** no final.

---

## Instruções gerais

### Nomes

Os três apps da mesma leva:

- **Rotas**: pasta e repositório RotasMobile, nome exibido "Rotas"
- **Racha Conta**: pasta e repositório RachaConta, nome exibido "Racha Conta"
- **Assistente de Trabalho**: pasta e repositório AssistenteTrabalho, nome exibido "Assistente de Trabalho"

Para trocar um nome, basta mudar esta lista antes de começar.

### Pasta de trabalho

- O app fica nesta pasta (`RachaConta`), dentro de Code, ao lado de OpenDesign, KitFerramentasMobile, JogosMobile e AssistenteTabuleiro.
- Antes de começar, ler o KitFerramentasMobile e o OpenDesign e seguir os mesmos padrões de projeto, estrutura, tema, assinatura e release.

### Tecnologia

- Kotlin com Jetpack Compose e Room para os dados salvos. Mesmas versões de JDK, Gradle, Android SDK e minSdk do KitFerramentasMobile.
- Precisa rodar no Galaxy S20 FE e no Galaxy A24.
- Tudo em português do Brasil, valores no formato R$ 1.234,56 e datas em dd/mm/aaaa.
- Sem conta, sem anúncios e sem coleta de dados. Dos três apps, só o Rotas tem permissão de internet, usada apenas para baixar o mapa da cidade.
- Toda lógica de cálculo tem testes unitários.

### Open Design

- O Open Design 2.0 em `../OpenDesign` é a fonte única do visual. Nada de Brasa.
- No início de cada tarefa, comparar o arquivo de versão do OpenDesign com a versão registrada no app e aplicar o changelog se houver atualização.
- Tema escuro, com as opções de fundo cinza neutro, cinza azulado e OLED.
- Se o app precisar de um componente que o Open Design ainda não tem (por exemplo, o mapa do Rotas), criar no próprio app seguindo as regras do Open Design e anotar em `PENDENCIAS.md` como candidato a entrar no design system.

### Repositório, README e créditos

- Rodar `gh auth status`. Se não estiver logado, pedir que André rode `gh auth login`.
- Criar o repositório público `AndrExAgris/RachaConta` com `gh repo create`, licença GPL-3.0 e `.gitignore` de Android.
- README em português: o que o app faz, lista de recursos, como instalar pelo Obtainium (URL do repositório) e licença. O README diz claramente que André idealiza e desenha o app, decide o conteúdo, tem as ideias e testa, e que a programação é feita pelo Claude Code.
- Tela Sobre com "Idealização e design: André", versão e licença.

### Chaves de assinatura (fase de testes)

- As chaves são temporárias, só para a fase antes da Play Store, e vão ser trocadas na publicação. Elas só precisam não se perder durante os testes, porque o Obtainium só atualiza um app assinado sempre com a mesma chave.
- Gerar um keystore para o app, com senha aleatória, sem perguntar nada ao André.
- Guardar em `Documentos/Backup/ChavesApps/RachaConta/`, dentro da pasta Documentos real do usuário (criar as pastas se não existirem): o arquivo do keystore e um `senhas.txt` com alias e senhas. Nunca dentro do repositório.
- Enviar o keystore em base64, as senhas e o alias como secrets do repositório com `gh secret set`.

### Release

- Copiar o fluxo de release do KitFerramentasMobile. Se ele não tiver um, criar: ao enviar uma tag `v*`, o GitHub Actions compila o APK de release assinado e publica um GitHub Release com o APK anexado.
- A primeira release é v0.1.0, e o versionCode sobe a cada release.

### Como trabalhar

- Um commit por etapa.
- O Claude Code pode perguntar ao André qualquer coisa que dependa dele (gosto, conteúdo, uma decisão que mude o app), de preferência juntando tudo numa mensagem só antes de começar. No resto, decide pelo caminho mais simples e coerente com este plano.
- Itens adiados ou ideias para depois vão para `PENDENCIAS.md` na raiz do repositório.

---

## Racha Conta

O Racha Conta registra quem pagou o quê entre amigos e mostra quem deve para quem, com o acerto no menor número de transferências. É 100% offline e não tem permissão de internet.

**Fora do app, por decisão:** Pix com valor ou QR Code (a chave em texto pode ir nas mensagens), divisão por itens (quando cada um paga o seu, não precisa do app) e cálculo de preço por trecho.

### Conceitos

- **Pessoa:** só o nome é obrigatório, e ele não pode repetir. Apelido e telefone são opcionais. "Eu" é uma pessoa fixa, criada na instalação.
- **Gasto:** título, valor, data e hora (preenchidas com o momento atual, editáveis), quem pagou, entre quem divide e evento (opcional).
  - **Quem pagou:** uma pessoa por padrão; "+ outro pagador" permite vários, cada um com seu valor, somando o total.
  - **Ainda não pago:** para a conta que vai ser paga no fim (ex.: restaurante). Esse gasto não gera dívida até alguém ser marcado como pagador.
  - **Divisão:** Igual, Valores (cada um com seu valor, somando o total) ou Partes (pesos, ex.: "conta dobrado").
- **Dívida:** atalho na tela para "A deve R$ X a B". Por baixo, é um gasto pago por B e dividido só com A. Funciona entre quaisquer duas pessoas, não só com "Eu".
- **Pagamento:** "A pagou R$ X para B". Abate o que A deve a B.
- **Evento** (um rolê): nome, data, participantes e os lançamentos feitos dentro dele. Fica aberto ou fechado.

Valores guardados em centavos inteiros. Quando uma divisão não fecha nos centavos, o centavo que sobra faz rodízio entre as pessoas (desde a 0.6.0; antes ia sempre para a primeira em ordem alfabética). A escolha fica gravada em cada gasto, e a prévia mostra isso.

### Como os saldos funcionam

- Cada gasto cria dívidas entre pares: cada participante deve sua parte a quem pagou (com vários pagadores, na proporção do que cada um pagou). Quem pagou não deve a si mesmo.
- As dívidas do mesmo par se compensam: se eu devo R$ 20 ao B e o B me deve R$ 12, fica só "eu devo R$ 8 ao B".
- Lançamentos avulsos (fora de evento) entram direto na conta geral.
- Lançamentos de evento aberto ficam só no evento e não entram na conta geral.
- **Fechar evento:** se houver gasto "ainda não pago", o app pede para resolver antes. Ao fechar, o saldo que sobrou entre os pares vira uma única linha na conta geral, com o nome do evento (ex.: "Rolê do shopping: B deve R$ 18 ao D"). Os lançamentos continuam visíveis no Histórico. Se todo mundo acertou dentro do evento, nada entra na geral.
- **Reabrir evento:** tira a linha dele da conta geral e volta a ser editável.

### Acerto de contas

Dois modos, com troca por abas:

- **Direto:** cada par acerta o saldo entre si.
- **Otimizado:** calcula o saldo líquido de cada pessoa e liga repetidamente o maior devedor ao maior credor. Dá no máximo n−1 transferências. Com até 12 pessoas com saldo, procurar o mínimo exato (o máximo de subgrupos que se zeram sozinhos); acima disso, ficar com o guloso.
- **Padrão:** Otimizado dentro de evento (todos estavam juntos) e Direto na conta geral (para ninguém ter que pagar alguém com quem nunca saiu). A outra aba fica sempre a um toque.
- Cada transferência sugerida tem **Marcar como pago**, que cria o pagamento automaticamente.
- **Testes:** soma dos saldos sempre zero, no máximo n−1 transferências, centavos sem perda, compensação entre pares, fechar e reabrir evento, e o cenário abaixo.

#### Cenário de teste

Um mês com os amigos A, B, C, D e E:

- Uber dividido comigo e A, pago por mim;
- Uber comigo, A e B, pago por mim;
- açaí de todos pago por B;
- Uber comigo, A e B, pago por mim;
- shopping com todos pago por C;
- cinema comigo e E pago por E;
- um evento com todos em que quase tudo foi acertado e sobrou B devendo a D.

O resultado tem que mostrar o açaí do B descontado dos meus Ubers, C a receber, D e E só pagando ou recebendo o que lhes cabe, e cada saldo explicado pelos lançamentos que o formam.

### Telas

Barra inferior: **Pessoas | Início | Mais**, abrindo no Início.

#### Início

1. Topo: "Você deve R$ X" e "Te devem R$ Y" (só conta geral), com uma barra simples de proporção.
2. Aviso discreto quando houver eventos abertos: "2 eventos abertos (R$ 30 pendentes)". Os eventos abertos ficam fixados logo abaixo, como cartões com nome, participantes, total gasto e alerta se houver gasto "ainda não pago".
3. Lista das pessoas com saldo em relação a mim, verde para quem me deve e laranja para quem eu devo, conforme o Open Design.
4. Botão "+" com quatro opções: Gasto, Pagamento, Dívida e Novo evento.
5. Link para o Histórico: eventos fechados e lançamentos avulsos, com filtro por pessoa e por período.

#### Formulário de gasto

1. Valor grande no topo, com teclado numérico já aberto.
2. Título.
3. "Quem pagou?": fileira de chips com as pessoas, mais o chip "Ainda não pago" e o "+ outro pagador".
4. "Dividir entre": chips. Dentro de um evento, todos os participantes já vêm marcados.
5. Modo: Igual | Valores | Partes.
6. Prévia ao vivo da parte de cada um.
7. Data e hora.

Os formulários de Pagamento e Dívida seguem o mesmo estilo, com menos campos.

#### Evento

- Cabeçalho com nome, data, total e participantes. Adicionar participante da lista ou criar uma pessoa nova ali mesmo.
- Lista de lançamentos do evento e o "+" já preso a ele.
- Aba Acerto (modos acima) e botão Fechar evento e levar para a conta geral.

#### Pessoas

- Lista com o saldo geral de cada um e o botão Adicionar pessoa: nome, apelido, telefone, ou Importar dos contatos, pelo seletor de contatos do Android (que devolve só o contato escolhido, sem permissão de ler a agenda).
- Tela da pessoa: quanto ela deve a cada um e quanto cada um deve a ela; abaixo, os motivos, isto é, os lançamentos e eventos que formam cada saldo, com data e valor.
- Cobrar: se a pessoa tiver telefone, abre WhatsApp ou Telegram com um resumo pronto ("Oi, B! Pelo rolê do shopping e pelos Ubers, ficou R$ 23,50"). Sem telefone, usa a folha de compartilhar do Android.
- Uma pessoa com saldo diferente de zero não pode ser apagada, só arquivada.

#### Mais

Aparência (fundos do Open Design), backup (exportar e importar todos os dados num arquivo, com as fotos) e Sobre.

### Detalhes

- Todo lançamento pode ser editado e apagado, com "Desfazer" na snackbar, e os saldos são recalculados na hora.
- Estados vazios explicando o primeiro passo ("Adicione um amigo para começar").

**Lógica com testes deste app (etapa 4 do roteiro):** saldos e acerto.

---

## Roteiro de execução

### Etapas

O app só termina com a v0.1.0 publicada.

1. **Perguntas**: ler este plano e juntar numa mensagem só o que precisar do André. Se não houver nada, seguir direto.
2. **Base**: repositório, projeto Android, Open Design aplicado, navegação principal, Configurações, Sobre, README e licença. Pronto quando o app abre no tema certo e o primeiro push está no GitHub.
3. **Release**: workflow, keystore na pasta de backup e secrets. Pronto quando uma tag de teste gera um Release com APK assinado (a tag de teste pode ser apagada depois).
4. **Lógica com testes**: saldos e acerto (item indicado no fim da seção do app). Pronto quando todos os testes passam.
5. **Telas completas**: tudo o que a seção do app descreve.
6. **Acabamento**: backup de dados, ícone do app, estados vazios, mensagens de erro e revisão dos textos em português.
7. **Publicação**: subir o versionCode, criar a tag v0.1.0 e conferir que o Release saiu com o APK.

### Mensagem final para o André

Só depois da v0.1.0 publicada, uma única mensagem neste formato:

```
O Racha Conta está pronto. Pode colar o link no Obtainium e baixar para testar:
https://github.com/AndrExAgris/RachaConta

Chave salva em: <caminho da pasta ChavesApps/RachaConta>
O que testar primeiro: <um ou dois pontos>
Pendências: <o que ficou no PENDENCIAS.md, se houver>
```

### Prompt de início

Para começar este app, abrir esta pasta no VS Code e colar no Claude Code:

```
Leia o PLANO.md desta pasta e execute o plano inteiro: crie o app Racha Conta do zero até a release v0.1.0, pronta para o Obtainium.
- Antes de começar, leia o KitFerramentasMobile e o OpenDesign em ../ e siga os mesmos padrões de projeto, tema, assinatura e release.
- Faça toda a configuração sozinho: repositório no GitHub, workflow, keystore (guardado em Documentos/Backup/ChavesApps/RachaConta) e secrets. Só me chame se o gh pedir login.
- Pode me perguntar o que depender de mim, juntando as perguntas numa mensagem só antes de começar. Fora isso, não pare para pedir confirmação entre etapas.
- Um commit por etapa. Itens adiados vão para o PENDENCIAS.md.
- No fim, me mande só a mensagem descrita em "Mensagem final para o André".
```
