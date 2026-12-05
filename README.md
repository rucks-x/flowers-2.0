# Flowers — editor de vídeo nativo para Android (Rucks Games)

Editor de vídeo **nativo** (Kotlin + Jetpack Compose + Android Media3), offline, sem marca-d'água,
para celulares e tablets Android 8.0+. Compilado automaticamente pelo **GitHub Actions** — não é
preciso ter o Android Studio instalado.

> **Etapa 1 de um desenvolvimento em etapas.** Esta entrega é um app completo e utilizável
> (importar → editar → pré-visualizar → exportar), com arquitetura modular pronta para as próximas
> etapas. Veja [Recursos implementados](#recursos-implementados) e [Limitações](#limitações-e-próximas-etapas).

---

## 1. Como gerar o APK sem Android Studio (GitHub Actions)

1. Crie uma conta em <https://github.com> (se ainda não tiver).
2. Clique em **New repository**, dê um nome (ex.: `VideoEditorAndroid`) e crie o repositório **vazio**
   (sem README).
3. Envie o projeto (escolha **uma** das opções):

   **Opção A — pelo navegador (mais simples)**
   - Descompacte o `.zip` no computador.
   - No repositório vazio, clique em **uploading an existing file**.
   - Arraste **todo o conteúdo** da pasta `VideoEditorAndroid` (inclusive a pasta `.github`;
     no Windows/macOS ative a exibição de arquivos ocultos) e clique em **Commit changes**.

   **Opção B — pelo terminal (Git)**
   ```bash
   cd VideoEditorAndroid
   git init
   git add .
   git commit -m "Primeira versão"
   git branch -M main
   git remote add origin https://github.com/SEU_USUARIO/VideoEditorAndroid.git
   git push -u origin main
   ```
4. Abra a aba **Actions** do repositório. A compilação **Build APK** começa sozinha a cada envio
   para `main` (ou clique em **Run workflow** para iniciar manualmente).
5. Ao terminar (≈ 8–15 min na primeira vez), abra a execução e baixe o artefato
   **flowers-…**. Ele contém:
   - `app-debug.apk` — versão de testes (instala ao lado da versão final);
   - `app-release.apk` — versão otimizada (R8) e assinada;
   - `app-release.aab` — pacote para a Google Play Store.
6. Copie o APK para o celular e toque nele para instalar (permita "instalar apps desconhecidos").

### Publicar no GitHub Releases
Em **Releases › Draft a new release**, crie uma tag (ex.: `v1.0.0`) e publique. O workflow compila
e anexa os três arquivos à release automaticamente.

## 2. Assinatura digital própria (recomendado)

Sem configuração, o `app-release.apk` é assinado com a chave de **debug** (instala normalmente, mas
não serve para a Play Store e não permite atualizar um app assinado com outra chave).
Para usar sua própria chave — **que nunca vai para o repositório**:

1. Gere a chave (uma única vez; requer Java instalado, ou use o Cloud Shell do Google/GitHub Codespaces):
   ```bash
   keytool -genkeypair -v -keystore release.jks -alias rucks \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Converta para Base64:
   ```bash
   base64 -w0 release.jks > release.jks.b64      # Linux
   base64 -i release.jks -o release.jks.b64      # macOS
   ```
   No Windows (PowerShell): `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) > release.jks.b64`
3. No GitHub: **Settings › Secrets and variables › Actions › New repository secret** e crie:

   | Secret | Valor |
   |---|---|
   | `SIGNING_KEYSTORE_BASE64` | conteúdo do arquivo `release.jks.b64` |
   | `SIGNING_STORE_PASSWORD` | senha do keystore |
   | `SIGNING_KEY_ALIAS` | `rucks` (o alias usado acima) |
   | `SIGNING_KEY_PASSWORD` | senha da chave |

4. Guarde `release.jks` e as senhas em local seguro. **Perder a chave impede atualizar o app.**

## 3. Compilar localmente (opcional)

Requer JDK 17 e Android SDK (platform 35).
```bash
./gradlew :core:test testDebugUnitTest   # testes
./gradlew assembleDebug                  # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease bundleRelease  # APK release + AAB
./gradlew connectedDebugAndroidTest      # testes instrumentados (aparelho/emulador conectado)
```

---

## Recursos implementados (Etapa 2)

**Identidade visual:** nome Flowers, logo da rosa (ícone adaptativo + monocromático + abertura),
paleta preto `#0B0B0B` / carmim `#8B0D1A` (+ `#C41E2E` em detalhes) / branco gelo `#F5F2ED`,
fundo de flores apagado, transição de pontos vermelhos entre telas, faixas ornamentais na tela inicial e no fim da exportação.

**Edição**
- Dividir, cortar, duplicar, excluir, reordenar, **substituir mídia**, **congelar quadro**.
- **Velocidade:** Normal (0,1x–1x de 0,1 em 0,1, até 100x) com opção de alterar o tom; **Curva**
  (gráfico com pontos: toque adiciona, arraste muda, segure remove); 8 **efeitos de velocidade** prontos.
- **Transformar:** escala, posição, rotação, girar 90°, **espelhar** H/V, ajustar/preencher;
  **gestos direto na prévia** (arrastar, pinçar, girar) com **guias de alinhamento** no centro.
- **Quadros-chave** com losangos ◆ na linha do tempo; mexer na prévia cria/ajusta o quadro-chave.
- **Animações:** 24 de entrada, 20 de saída, 12 combos, com nomes próprios e duração ajustável.
- **Efeitos de vídeo:** 38 em 7 categorias (Tremor, Movimento, Zoom, Luz, Glitch, Retrô, Distorção), com intensidade e velocidade.
- **Transições:** 15 (Apagão, Clarão, Mergulho, Empurrões em 4 direções, Névoa, Curto-Circuito, Redemoinho,
  Relâmpago, Impacto, Chicote, Cortina, Batida).
- **Ajustar:** 41 predefinições em 9 categorias; brilho, contraste, saturação, iluminação, temperatura, matiz,
  realces, sombras, brancos, pretos, nitidez, fade, vinheta, granulado; **HSL** com 8 cores + preto, cinza e branco;
  **Qualidade:** aprimorar automaticamente, aprimorar qualidade, reduzir ruído, ajuste automático, desfoque.
- **Máscaras:** linear, espelho, círculo, retângulo, coração, estrela — borda suave, inverter, mover/girar/redimensionar na prévia.
- **Chroma key** com conta-gotas na prévia, intensidade, suavidade e remoção de reflexo.
- **Áudio:** extrair o áudio do vídeo para uma faixa própria; faixas livres (arrastar, cortar, dividir),
  volume, **vozes** (grave, monstro, fina, esquilo), **forma de onda**, **batidas** marcadas à mão ou detectadas automaticamente.
- Textos e legendas (.srt), proporção escolhida **dentro do editor**, **capa** do projeto, proxies, IA local (cenas, cor automática).

## Estrutura

```
VideoEditorAndroid/
├── .github/workflows/build-apk.yml   CI: testes, APK debug/release, AAB, artefatos, Releases
├── app/                     Activity, navegação, início, configurações, exportação (serviço)
├── core/                    Modelo do projeto, operações puras, histórico, quadros-chave, SRT (Kotlin puro + testes)
├── storage/                 Room (projetos), JSON do projeto, preferências, recuperação
├── renderer/                Composition Media3, prévia (CompositionPlayer), exportação, proxies, miniaturas, capacidades
├── effects/                 Correção de cor e filtros (GPU)
├── transitions/             Aparência das transições
├── audio/                   Volume e velocidade de áudio
├── timeline/                Linha do tempo multifaixas (Compose)
├── editor/                  Tela do editor, painéis e ViewModel
└── artificial-intelligence/ Detecção de cenas e cor automática (local)
```

## Testes

- **Unitários (rodam no GitHub Actions):** operações de edição (dividir, cortar, mover, velocidade,
  textos, música), transições, quadros-chave, desfazer/refazer, SRT, JSON do projeto, bitrate/tamanho
  de exportação, análise de cenas.
- **Instrumentado:** salvar/carregar/excluir projeto no Room (`connectedDebugAndroidTest`).
- Os itens que dependem de um aparelho real (instalação, reprodução, exportação, consumo de memória,
  estabilidade) devem ser verificados no celular — veja o roteiro abaixo.

### Roteiro de teste no aparelho (≈ 10 min)
1. Instalar o APK e abrir → tela inicial.
2. Novo projeto 9:16 → **Mídia** → escolher 2 vídeos e 1 foto.
3. Tocar ▶ e arrastar a linha do tempo; pinçar para zoom.
4. Posicionar a agulha → **Dividir**; selecionar um trecho → **Excluir**; segurar e arrastar para reordenar.
5. Clipe → **Filtros** (Sépia) e **Ajustes**; **Velocidade** 2×; **Transformar** + quadro-chave.
6. Botão entre clipes → transição **Fade preto**.
7. **Áudio** → Adicionar música; **Texto** → Adicionar texto e arrastá-lo na prévia.
8. Fechar o app pela lista de recentes e reabrir → o projeto continua salvo.
9. **Exportar** 1080p → acompanhar a notificação → abrir na Galeria.

## Limitações e próximas etapas

Esta etapa foi escrita sem acesso a um compilador Android (o ambiente de desenvolvimento não tinha
o Android SDK). As partes em Kotlin puro foram compiladas e testadas; as APIs do Media3 usadas foram
conferidas no código-fonte da versão 1.5.1. **A primeira compilação real acontece no GitHub Actions** —
se aparecer algum erro, envie o log da aba Actions para correção.

Ainda não implementado (próximas etapas):
- **Etapa 3 — camadas:** vídeo/foto sobre vídeo, opacidade, mandar para camada/faixa principal,
  fundo novo para chroma key e máscara (hoje a área removida fica preta), dissolver cruzado.
- **Etapa 4 — IA pesada:** remover fundo automático, legenda automática por voz, contato visual,
  estabilização, remover cintilação, fluxo óptico, super resolução, modelar (liquify) com rastreio.
- Reverso, curvas e roda de cores, combinação de cores entre clipes, claridade, efeitos de áudio além do tom,
  quadros-chave de opacidade/volume/cor, prévia animada das animações nos menus.

## Licença

MIT — veja [LICENSE](LICENSE). Dependências: AndroidX/Jetpack, Media3, Room (Apache 2.0),
Kotlin (Apache 2.0), Guava (Apache 2.0).
