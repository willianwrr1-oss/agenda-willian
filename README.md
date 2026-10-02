# Agenda Willian

App Android nativo (Kotlin): agenda de atividades com avisos na barra de notificações,
alarme com adiar/concluir, tela de finalizadas, busca, modo noturno, cores personalizáveis
e widget de calendário configurável.

## Gerar o APK pelo GitHub (sem instalar nada no PC)

1. Crie um repositório no GitHub (ex.: `agenda-willian`) e envie **todo o conteúdo desta pasta**
   (incluindo a pasta oculta `.github`).
2. Abra a aba **Actions**. O workflow **Build APK (debug)** roda sozinho a cada push
   (ou clique em *Run workflow*).
3. Ao terminar (uns 4–8 min), abra a execução e baixe o artefato **AgendaWillian-debug-apk**.
   Dentro do zip está `app-debug.apk`.
4. Copie para o celular e instale (permita "instalar apps desconhecidos" para o navegador/gerenciador de arquivos).

### APK assinado (release), opcional
Gere uma chave uma única vez:

    keytool -genkeypair -v -keystore release.jks -alias agenda -keyalg RSA -keysize 2048 -validity 10000

Converta para base64 (`base64 -w0 release.jks`) e crie estes **Secrets** em
*Settings > Secrets and variables > Actions*:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (agenda), `KEY_PASSWORD`.
Depois rode **Build APK (release assinado)** ou publique uma tag (`git tag v1.0.0 && git push --tags`);
o APK também vai para a aba *Releases*. Guarde o `release.jks`: sem ele não dá para atualizar o app depois.

## Primeiro uso no celular
- Aceite a permissão de notificações (Android 13+).
- Configurações > "Evitar que o sistema feche o app (bateria)". No Samsung, também vale
  Ajustes > Bateria > Limites de uso em segundo plano > tirar o app da lista de apps em suspensão.
- Configurações > "Testar alarme agora" para conferir som e vibração.
- Widget: segure em área vazia da tela inicial > Widgets > Agenda Willian. Toque em **CFG** no widget para ajustar.

## Estrutura
- `alarm/`: agendamento (AlarmManager.setAlarmClock), recebedores, serviço do alarme, notificações.
- `data/`: banco SQLite, modelo, regras de repetição e busca.
- `widget/`: provider, renderizador do calendário, tela de configuração, seletor de cor.
- `ui/`: Finalizadas, Configurações, tema (claro/escuro/cores).

## Compilar localmente (opcional)
Com Gradle 8.7 e JDK 17 instalados: `gradle assembleDebug`
(ou rode `gradle wrapper` uma vez para gerar o `gradlew`).
