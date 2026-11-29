# Avisos de terceiros (Third-party notices)

Este aplicativo distribui/utiliza componentes de terceiros. Obrigações de
licença aplicáveis e fontes:

## proot — GPL-2.0-or-later (ou superior)
- Binário: build oficial do Termux (`proot 5.1.107.102`, aarch64 bionic), do
  pacote Debian do Termux: https://packages.termux.dev/apt/termux-main/pool/main/p/proot/
  (empacotamento MIT do Termux; binário GPL).
- Fonte: https://github.com/proot-me/proot
- Licença: https://github.com/proot-me/proot/blob/master/COPYING
- **Modificação mínima no empacotamento**: `scripts/fetch-proot.sh` aplica
  `patchelf` para (a) remover o `DT_RUNPATH` que aponta para o prefixo do
  Termux (`/data/data/com.termux/files/usr/lib`) e (b) reescrever a entrada
  `DT_NEEDED` `libtalloc.so.2` → `libtalloc.so` para resolução no
  `nativeLibraryDir` do app. Nenhuma função do binário é alterada; o
  código-fonte completo (GPL) permanece disponível no link acima.

## libtalloc — LGPL-3.0-or-later
- Binário: build oficial do Termux (`libtalloc 2.5.0`, aarch64), carregado
  dinamicamente como biblioteca separada (`.so`), sem linking estático.
- Empacotado sem modificações funcionais (apenas remoção do `DT_RUNPATH` do
  Termux via `patchelf` — não afeta código).
- Fonte: https://www.samba.org/ftp/talloc/ (código em https://gitlab.com/samba-team/samba)
- Licença: LGPL-3.0-or-later. Fonte completa disponível no link acima.

## libandroid-shmem — BSD-3-Clause
- Binário: build oficial do Termux (`libandroid-shmem 0.7`, aarch64),
  dependência dinâmica do proot (shmem SysV sobre ashmem do Android).
- Fonte: https://github.com/termux/libandroid-shmem
- Licença: BSD-3-Clause (Copyright (c) 2013, Sergii Pylypenko;
  Copyright (c) 2017, Fredrik Fornwall). Empacotado sem modificações
  funcionais (apenas remoção do `DT_RUNPATH` do Termux via `patchelf`).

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
