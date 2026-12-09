# ATERPH – instruções para o Claude Code

App de celular (PWA) para **registro de visitas técnicas de ATER** da Cooperativa Terra Livre (projetos Da Terra a Mesa - Terra Livre, PNCF, PAT). Dono: Pedro Henrique Gurgel, engenheiro agrônomo. **Responda sempre em português.**

## O que o app faz
- Cadastro de beneficiários: nome, município, comunidade, projeto, telefone, documento e observações. Aceita importação por CSV.
- Câmera do próprio app (`abrirCameraApp`, getUserMedia): mostra a imagem ao vivo já com o carimbo por cima (`linhasCarimbo` + `desenharCarimbo`, os mesmos da foto salva). Se a câmera do app falhar, cai na câmera do celular (`<input capture>`).
- Visita técnica: tira fotos com GPS e **carimba na imagem** o beneficiário, a comunidade, o município, as coordenadas em graus/minutos/segundos com a precisão (±m), o projeto, a entidade, a data/hora e o técnico. O texto vai em branco com contorno escuro, **sem faixa de fundo**.
- Tela de beneficiários em níveis: Início (título ATERPH) → Cooperativa (Entidade de Configurações) → Projeto → Município → Comunidade → beneficiários (a busca procura em tudo abaixo do nível atual).
- Cópia das fotos na galeria (`salvarGaleria`, desligável em Configurações): no APK Android vai para Pictures/ATERPH pela ponte `window.ATERPH` (`gravarNoAndroid`); no iPhone fica pendente (`noFotos:false`) até o botão "Salvar no app Fotos" (folha de compartilhar); em outros navegadores é baixada para Download.
- APK Android: projeto em `android/` (WebView que abre o site publicado; a ponte só vale para esse endereço). Exportações vão para Download/ATERPH.
- Exportação em pastas `Entidade/Projeto_X/Município/Comunidade/Beneficiário/`, em .zip ou sem compactar (no computador grava as pastas numa pasta escolhida; no celular manda fotos e relatórios soltos, com o caminho no nome do arquivo) (nomes repetidos no mesmo lugar ganham `_2`, `_3`…). Em cada beneficiário: fotos, `relatorio.txt` por visita, `ficha.html` e `pontos.kml`.
- Fotos da galeria usam o GPS e a data gravados na própria foto (EXIF); o GPS atual do aparelho só entra se o técnico confirmar que está na propriedade.
- Exporta CSV geral e KML, e faz backup/restauração completos em .zip (dividido em partes de ~150 MB quando há muitas fotos; a restauração aceita várias partes de uma vez).
- Importa CSV em UTF-8 ou no formato do Excel em português (Windows-1252).
- Funciona **offline**. Os dados ficam no IndexedDB do celular.

## Estrutura
- `index.html`: o app inteiro (HTML, CSS e JS num arquivo só, sem framework e sem build).
- `sw.js`: service worker que mantém o cache offline.
- `manifest.json` e os ícones: instalação como app.
- `jszip.min.js`: biblioteca local para gerar os .zip. Fica no repositório para funcionar offline; não use CDN.

## Regras ao alterar
1. **Ao mudar qualquer arquivo, aumente a versão do cache** em `sw.js` (`ater-campo-vN`) e o texto `ATERPH · vN` em Configurações. Sem isso, o celular continua usando a versão antiga.
2. Não quebre dados já salvos. Campos novos precisam ser opcionais e ter valor padrão. Se precisar mudar o esquema do IndexedDB, aumente `DB_VER` e migre em `onupgradeneeded`.
3. Na interface use o termo **"Projeto"**, não "Programa". O campo interno continua se chamando `programa`.
4. Nos textos mostrados ao usuário, as coordenadas ficam em graus/minutos/segundos (`gms()`). No CSV, as decimais ficam junto. O KML continua em decimal.
5. Mantenha tudo em português, com a interface simples e pensada para o celular no campo (botões grandes).
   Visual: cabeçalho verde com o ícone (pino com broto); início, beneficiário e visita continuam o verde numa faixa (`hero()`); fundo claro, cartões brancos sem borda, listas agrupadas (`.lista`), visitas em linha do tempo (`.tempo`). Segunda cor: amarelo `--ouro` (sol do ícone), com moderação. Ícones de linha pela função `ic(nome)` (mapa `ICONES`); não use emojis na interface.
6. Teste antes de fazer o commit: sirva a pasta com `python3 -m http.server`, rode Playwright com viewport de celular e geolocalização simulada, e faça o fluxo cadastrar → visita → foto → exportar sem erros no console.

## Publicação
O GitHub Pages publica a branch `main` (raiz) em https://hpedrogurgel1.github.io/ater-campo/. Um commit na `main` atualiza o app em 1 a 2 minutos.

## APK Android
- Compilar: `JAVA_HOME` = JDK 17 (`C:\Program Files\Microsoft\jdk-17...`), SDK em `C:\Users\hpedr\Android\sdk`, Gradle em `C:\Users\hpedr\Android\gradle-8.7`; dentro de `android/` rode `gradle assembleRelease`. O APK sai em `android/app/build/outputs/apk/release/`.
- A chave de assinatura fica em `C:\Users\hpedr\Documents\ATERPH-chave-assinatura` (fora do repositório). `android/chave.properties` e `android/local.properties` são locais e ignorados pelo git. Nunca publique a chave.
- Cópia de segurança dentro do APK (1.3+): o Android já apagou de uma vez os dados do WebView (IndexedDB + service worker) num uso real. Por isso `salvar`/`apagar` também gravam em `filesDir/espelho` pela ponte (`guardarDados`, fotos em `fotos/<id>.jpg`), e `sincronizarEspelho()` recupera ao abrir o que faltar no IndexedDB. Exclusões vão para a cópia na hora. Não remova isso.
- O APK guarda e serve os arquivos do site sozinho (`shouldInterceptRequest`: rede com prazo curto → cópia em `filesDir/site` → cópia em `assets/site`, copiada da raiz do repositório no build). Assim abre sem internet mesmo sem service worker.
- O APK só precisa ser refeito quando mudar o código em `android/`; mudanças no site chegam sozinhas. A cada APK novo, aumente `versionCode` em `android/app/build.gradle`.
