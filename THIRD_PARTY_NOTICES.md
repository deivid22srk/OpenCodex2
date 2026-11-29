# Avisos de terceiros (Third-party notices)

Este aplicativo distribui/utiliza componentes de terceiros. Obrigações de
licença aplicáveis e fontes:

## proot — GPL-2.0-or-later (ou superior)
- Binário: build oficial do Termux (`proot 5.1.107.102`, aarch64 bionic), do
  pacote Debian do Termux: https://packages.termux.dev/apt/termux-main/pool/main/p/proot/
  (empacotamento MIT do Termux; binário GPL).
- Fonte: https://github.com/proot-me/proot
- Licença: https://github.com/proot-me/proot/blob/master/COPYING
- O binário é distribuído **sem modificações**. O código-fonte completo está
  disponível no link acima (GPL).

## libtalloc — LGPL-3.0-or-later
- Binário: build oficial do Termux (`libtalloc 2.5.0`, aarch64), carregado
  dinamicamente como biblioteca separada (`.so`), sem linking estático.
- Fonte: https://www.samba.org/ftp/talloc/ (código em https://gitlab.com/samba-team/samba)
- Licença: LGPL-3.0-or-later. Fonte completa disponível no link acima.

## Codex CLI — Apache-2.0
- Binário oficial `codex-aarch64-unknown-linux-musl` da release
  `rust-v0.172.0` de https://github.com/openai/codex — baixado pelo app,
  **não redistribuído neste repositório**.
- Licença: https://github.com/openai/codex/blob/main/LICENSE (Apache-2.0).

## Rootfs Debian trixie
- Construído com `debootstrap` a partir de http://deb.debian.org/debian
  (pacotes: bash, coreutils, ca-certificates, git, curl, ripgrep, less, procps,
  openssh-client). Licenças individuais (maioria GPL/LGPL) — fontes e avisos
  por pacote: https://deb.debian.org/debian/pool/main/ e
  https://www.debian.org/licenses/

## Bibliotecas do app (via Gradle)
| Artefato | Licença |
|---|---|
| AndroidX (core, activity, compose, lifecycle, security-crypto, browser) | Apache-2.0 |
| Kotlin/kotlinx (coroutines, serialization) | Apache-2.0 |
| Material Icons | Apache-2.0 |
| OkHttp | Apache-2.0 |
| Apache Commons Compress | Apache-2.0 |
| XZ for Java (org.tukaani:xz) | Domínio público |

Os arquivos `.sha256` fixados em `scripts/fetch-proot.sh` garantem que os
binários de terceiros são idênticos aos publicados pelas fontes acima.
