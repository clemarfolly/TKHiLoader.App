# TK HiLoader para Android

Aplicativo Android para **carregamento rápido de programas no TK85** (Microdigital) e em outros
compatíveis com ZX81, tocando os arquivos `.p` como áudio pela saída de fone do celular.

É a versão móvel do [TKHiLoader para desktop](https://github.com/clemarfolly/TKHiLoader),
escrita em **Kotlin** com **Jetpack Compose**.

Exemplo de funcionamento (versão desktop): https://www.youtube.com/watch?v=my8I3zz2ac8

---

## Rotinas de carregamento

| Modo no app | Computador | Comando no micro |
|---|---|---|
| **TK85 – rotina nativa** | TK85 | `RAND USR 8630` |
| **Loader alternativo (HILOAD)** | TK82C, TK83, CP200, ZX81 e demais clones **com 48K de RAM** | `LOAD ""` |

**Passo a passo**

1. Ligue a saída de fone do celular na entrada **EAR** do micro.
2. No app, escolha o programa e a rotina de carregamento.
3. No micro, digite o comando da tabela e pressione **NEW LINE**.
4. Toque em **Play** no app.

No modo **loader alternativo**, o app toca primeiro o HILOAD em velocidade normal. Em seguida,
toca o programa em alta velocidade.

---

## Funcionalidades

### Player
- Tocar, pausar, parar, voltar e avançar 1 s, e barra de posição.
- Visualização da forma de onda durante a reprodução.
- **Inverter polaridade** do sinal.
- **Silêncio inicial** ajustável (0 a 5 s, padrão 1 s).
- **Exportar WAV** do áudio gerado.
- A tela fica ligada durante a reprodução.
- Formatos aceitos: `.p`, `.81` e `.p81`.

### Biblioteca local
- Arquivos guardados no armazenamento interno (sandbox) do app.
- Carregar no player, renomear e apagar.
- Importar arquivos do celular (Downloads, Drive etc.).

### Servidores
Cadastre quantos servidores quiser (**adicionar / editar / remover**) e navegue pelas pastas.
Para cada programa encontrado você pode:
- **▶ Carregar direto no player**, sem salvar no aparelho, ou
- **⬇ Baixar para a biblioteca local**.

| Tipo | Configuração | Observações |
|---|---|---|
| **HTTP** | URL da pasta, ex.: `http://192.168.0.10/zx81/` | A pasta precisa ter listagem de diretório (Apache, nginx, IIS, `python -m http.server`...). Usuário/senha opcionais (Basic Auth). |
| **FTP** | Host, porta (21), pasta inicial, usuário/senha | Usuário vazio = login anônimo. Usa modo passivo. |
| **FujiNet (TNFS)** | Host, porta (16384), pasta inicial | Protocolo TNFS sobre UDP, o mesmo dos servidores FujiNet (`tnfsd`). Vem cadastrado o `tnfs.fujinet.online` como exemplo. |

O ícone de filtro na tela do servidor alterna entre mostrar **só programas** e **todos os arquivos**.

### Upload Wi-Fi
O app tem um servidor HTTP embutido para trocar arquivos com o computador:

1. Abra a aba **Upload Wi-Fi** e toque em **Iniciar servidor** (porta padrão 8080).
2. No navegador do computador, conectado à mesma rede, acesse o endereço exibido,
   ex.: `http://192.168.0.25:8080/`.
3. Arraste os arquivos para a página ou clique para escolhê-los.

Pela página também é possível baixar e apagar os programas da biblioteca.
Mantenha o app aberto durante a transferência.

---

## Dicas para um bom carregamento

- Coloque o **volume de mídia no máximo**.
- Desative equalizadores, "Dolby", "efeitos sonoros" e similares do aparelho.
- Se o carregamento falhar, experimente **inverter a polaridade**.
- Prefira um cabo direto; adaptadores P2 com microfone (TRRS) podem precisar de ajuste.
- Se o micro não detectar o início, aumente o **silêncio inicial**.

---

## Compilação

Requisitos:
- **JDK 17**
- **Android SDK** com *platform 35* e *build-tools 35*
- Android 8.0 (API 26) ou superior no aparelho

Crie um `local.properties` apontando para o SDK (o Android Studio faz isso automaticamente):

```properties
sdk.dir=C:/Users/<usuario>/AppData/Local/Android/Sdk
```

Compile:

```bash
gradlew assembleDebug      # APK de debug
gradlew assembleRelease    # APK otimizado (assinado com a chave de debug)
```

Os APKs ficam em `app/build/outputs/apk/`. Para instalar via USB (depuração USB ativada):

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Também dá para copiar o APK para o celular e instalá-lo diretamente. Nesse caso, permita
"instalar apps desconhecidos".

---

## Estrutura do código

```
app/src/main/
├── assets/
│   ├── hiload.wav            # HILOAD de Kelly Abrantes Murta (loader alternativo)
│   └── Exemplo.p             # programa de exemplo
└── java/com/clemarfolly/tkhiloader/
    ├── audio/
    │   ├── TapeEncoder.kt    # geração do áudio (porta do WavHelper do desktop)
    │   ├── TapePlayer.kt     # reprodução via AudioTrack
    │   └── ProgramFormats.kt # .p / .81 / .p81
    ├── data/                 # configurações, servidores, biblioteca local
    ├── remote/               # clientes HTTP, FTP e TNFS (FujiNet)
    ├── server/UploadServer.kt# servidor HTTP de upload (NanoHTTPD)
    └── ui/                   # telas Compose e ViewModels
```

### Formato do sinal
O áudio é PCM 16 bits, mono, 44100 Hz. Ele é composto por:

1. HILOAD, somente no modo loader alternativo;
2. silêncio inicial;
3. piloto: 511 bytes `0x00` seguidos de `0x01`;
4. marcador `0x43`;
5. tamanho do programa (bytes de E_LINE do `.p`);
6. conteúdo do `.p`;
7. checksum, enviado duas vezes.

Os bits são enviados do mais significativo para o menos significativo. Cada bit é uma forma de
onda fixa: 8 amostras para "0" e 15 amostras para "1".

### Bibliotecas
- [Jetpack Compose / Material 3](https://developer.android.com/jetpack/compose)
- [Apache Commons Net](https://commons.apache.org/proper/commons-net/) (FTP)
- [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) (servidor de upload)
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)

---

## Créditos

- **TKHiLoader** (desktop e Android): Clemar Folly.
- **HILOAD para TK82C/TK83/CP200/ZX81**: **Kelly Abrantes Murta**. Obrigado!
- Protocolo TNFS: projeto [FujiNet](https://fujinet.online/).
