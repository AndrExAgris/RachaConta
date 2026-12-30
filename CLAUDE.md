# Racha Conta

App Android (Kotlin, Jetpack Compose, Room). Itens adiados em `PENDENCIAS.md`.

## Antes de qualquer tarefa: versão do Open Design

O visual vem do Open Design ([AndrExAgris/OpenDesign](https://github.com/AndrExAgris/OpenDesign), clone em `~/Projetos/OpenDesign`). A cópia deste projeto fica em `opendesign/` (módulo Gradle `:opendesign`) e **nunca é editada aqui**. A versão em uso está em `OPEN-DESIGN-VERSAO`.

No início de qualquer tarefa, antes do que foi pedido:

1. Atualize o clone (`git -C ~/Projetos/OpenDesign pull --ff-only`, se houver rede) e compare `OPEN-DESIGN-VERSAO` com `~/Projetos/OpenDesign/VERSION`.
2. Se a deste projeto for mais antiga, leia o `CHANGELOG.md` do OpenDesign de todas as versões depois dela, reinstale a cópia (na raiz do OpenDesign: `python3 ferramentas/instalar.py android ../RachaConta/opendesign`), faça o que a seção "Nos projetos" de cada versão pede (da mais antiga para a mais nova), rode `./gradlew assembleDebug testDebugUnitTest` e grave a versão nova em `OPEN-DESIGN-VERSAO`.
3. Só depois siga com a tarefa pedida e conte na resposta que o Open Design foi atualizado.

Componente que faltar no Open Design: crie no app seguindo as regras dele e anote em `PENDENCIAS.md` como candidato.

## Estrutura

- `app/src/main/kotlin/.../logica/`: cálculo puro (divisão, rodízio, saldos, acerto, repetição, relatório do rolê), com testes em `app/src/test`.
- `app/src/main/kotlin/.../dados/`: Room, fotos, arquivos (backup e rolê), lembrete.
- `app/src/main/kotlin/.../ui/`: telas Compose e o desenho do PDF e da imagem (`DesenhoRole.kt`).
- `app/schemas/`: esquema de cada versão do banco (gerado pelo Room; vai para o git).

## Dados salvos: o que não pode quebrar

- **Mudança de banco:** suba a versão, escreva a migração e teste a partir de um banco real da versão publicada. O exemplo é `MigracaoTest`, com os arquivos de `app/src/test/resources/v0.5.0` (gravados pelo código daquela versão).
- **Backup:** `.zip` com `dados.json` e `fotos/`. O `.json` puro (até a 0.5.0) e os campos que não existem mais, como `canal`, precisam continuar abrindo. Campo novo que um app antigo não possa ignorar: suba `Backup.VERSAO`.
- **Centavo que sobra:** a escolha fica em `participacao.sobra`. Nunca recalcule a de um gasto já salvo se a divisão dele não mudou.
- **Recorrentes:** quem lança é só `Dao_.lancarRecorrentes`, numa transação, com três travas contra repetir (`feitas`, `ultimo` e o índice único de `recorrenciaId` e `periodo`).
- **Rolê recebido (`.rachaconta`):** é arquivo de fora. Tudo passa por `lerRole`, e as fotos são refeitas antes de guardar.
- **Atalhos do ícone:** as ações de `res/xml/atalhos.xml` são as de `MainActivity.kt` (`AtalhosTest` confere).
- **Fotos:** o nome nunca é reaproveitado, e apagar um gasto não apaga o arquivo na hora (o Desfazer precisa dele).

## Release

Tag `v*` → GitHub Actions (`.github/workflows/release.yml`) gera o APK assinado e publica o Release. Suba `versionCode` e `versionName` em `app/build.gradle.kts` e escreva `notas/vX.Y.Z.md` (vira o texto do Release) antes de cada tag. O keystore (temporário, fase de testes) está em `~/ChavesApps/RachaConta/`, e os secrets do repositório são `KEYSTORE_BASE64`, `KEYSTORE_SENHA`, `CHAVE_ALIAS` e `CHAVE_SENHA`.
