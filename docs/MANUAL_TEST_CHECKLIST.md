# Checklist de teste manual (aparelho físico arm64)

O CI valida compilação, lint, testes JVM, tamanho e assinatura. O que o CI
**não** consegue validar (requer aparelho real):

## 1. Setup do ambiente
- [ ] Instalar `OpenCodex-arm64.apk` (arm64) em Android 8–15.
- [ ] Primeiro boot mostra a tela de setup e inicia o download do rootfs.
- [ ] Barra de progresso anda; matar o app e reabrir **retoma** o download (HTTP Range).
- [ ] Download do Codex (~130 MB) conclui e o smoke test `codex --version` passa
      (etapa "Teste de execução" fica verde).
- [ ] Em aparelhos onde o proot morrer cedo, o app deve reintentar com
      `PROOT_NO_SECCOMP=1` (log em Avançado).

## 2. Login real
- [ ] "Entrar com ChatGPT" abre Custom Tab com auth.openai.com; após o login no
      navegador, o app recebe `account/login/completed` e vai para a Home.
- [ ] Alternativa: colar chave `sk-…` — o auth.json é criado pelo CLI oficial.
- [ ] Settings > Conta > "Sair" limpa credenciais.

## 3. Conversa com o agente
- [ ] Novo projeto → enviar mensagem → resposta em streaming sem travar a rolagem.
- [ ] Cartões de comando aparecem com status/spinner/duração; saída recolhível.
- [ ] Edição de arquivos gera cartão com diff colorido; Revisão mostra `git diff`.
- [ ] Raciocínio recolhível; anexo de imagem enviado como `localImage`.

## 4. Aprovações
- [ ] Com aprovação "Sempre perguntar", comando do agente abre o bottom sheet branco
      (Allow/Deny). "Aprovar" executa; "Negar" dá continuidade sem executar;
      "Sempre (sessão)" aprova o restante do turno.
- [ ] Com política "never", nada é perguntado.

## 5. Sistema
- [ ] Durante um turno aparece a notificação "O agente está trabalhando…".
- [ ] Botão parar interrompe o turno (`turn/interrupt`).
- [ ] Após 10 min de ociosidade o processo Linux é encerrado (log em Avançado) e
      reabrir o projeto o reinicia.
- [ ] `git clone` pela UI funciona (com e sem token privado).
- [ ] APK: verificar tamanho (≤15 MB alvo) e sha256 do release nightly.

## Valores esperados no release
- APK: `OpenCodex-arm64.apk` assinado com keystore de release (`opencodex`).
- Rootfs: `rootfs-debian-arm64.tar.xz` + `.sha256` no release `rootfs-v1`.
