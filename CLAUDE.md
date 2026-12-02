# ATER Campo – instruções para o Claude Code

App de celular (PWA) para **registro de visitas técnicas de ATER** da Cooperativa Terra Livre (projetos Da Terra à Mesa, PNCF, PAT). Dono: Pedro Henrique Gurgel, engenheiro agrônomo. **Responda sempre em português.**

## O que o app faz
- Cadastro de beneficiários: nome, município, comunidade, projeto, telefone, documento e observações. Aceita importação por CSV.
- Visita técnica: tira fotos com GPS e **carimba na imagem** o beneficiário, a comunidade, o município, as coordenadas em graus/minutos/segundos com a precisão (±m), o projeto, a entidade, a data/hora e o técnico. O texto vai em branco com contorno escuro, **sem faixa de fundo**.
- Uma pasta por beneficiário na exportação (.zip): fotos, `relatorio.txt` por visita, `ficha.html` e `pontos.kml`.
- Exporta CSV geral e KML, e faz backup/restauração completos em .zip.
- Funciona **offline**. Os dados ficam no IndexedDB do celular.

## Estrutura
- `index.html`: o app inteiro (HTML, CSS e JS num arquivo só, sem framework e sem build).
- `sw.js`: service worker que mantém o cache offline.
- `manifest.json` e os ícones: instalação como app.
- `jszip.min.js`: biblioteca local para gerar os .zip. Fica no repositório para funcionar offline; não use CDN.

## Regras ao alterar
1. **Ao mudar qualquer arquivo, aumente a versão do cache** em `sw.js` (`ater-campo-vN`) e o texto `ATER Campo · vN` em Configurações. Sem isso, o celular continua usando a versão antiga.
2. Não quebre dados já salvos. Campos novos precisam ser opcionais e ter valor padrão. Se precisar mudar o esquema do IndexedDB, aumente `DB_VER` e migre em `onupgradeneeded`.
3. Na interface use o termo **"Projeto"**, não "Programa". O campo interno continua se chamando `programa`.
4. Nos textos mostrados ao usuário, as coordenadas ficam em graus/minutos/segundos (`gms()`). No CSV, as decimais ficam junto. O KML continua em decimal.
5. Mantenha tudo em português, com a interface simples e pensada para o celular no campo (botões grandes).
6. Teste antes de fazer o commit: sirva a pasta com `python3 -m http.server`, rode Playwright com viewport de celular e geolocalização simulada, e faça o fluxo cadastrar → visita → foto → exportar sem erros no console.

## Publicação
O GitHub Pages publica a branch `main` (raiz) em https://hpedrogurgel1.github.io/ater-campo/. Um commit na `main` atualiza o app em 1 a 2 minutos.
