# ATERPH – Registro de visitas técnicas

App para celular que funciona sem internet. Ele registra fotos georreferenciadas com o nome do beneficiário, a comunidade e o município. Cada beneficiário fica numa pasta própria, junto com as observações e os resultados das visitas.

## Como publicar no GitHub Pages (uma vez só)
1. Entre em github.com e crie um repositório público, por exemplo `ater-campo`.
2. Clique em **Add file → Upload files** e envie todos os arquivos desta pasta: `index.html`, `sw.js`, `manifest.json`, `jszip.min.js` e os dois ícones.
3. Vá em **Settings → Pages**, em *Source* escolha **Deploy from a branch**, branch **main**, pasta **/ (root)**, e salve.
4. Em 1 a 2 minutos o app estará em `https://SEU-USUARIO.github.io/ater-campo/`.

## Como instalar no celular
- Abra o link no **Chrome** (Android) e toque em ⋮ → **Adicionar à tela inicial / Instalar app**.
- Na primeira vez, permita **Localização** e **Câmera**.
- Depois de instalado, o app abre sem internet.

## Onde ficam os dados
- Cada foto carimbada também vai para a pasta **Download** do celular e aparece na Galeria / Google Fotos (dá para desligar em Configurações).
- Ficam **dentro do celular**, no armazenamento do app. Não vão para o GitHub nem para a internet.
- **Exportar → Gerar pastas (.zip)** cria as pastas **Cooperativa → Projeto → Município → Comunidade → Beneficiário**. **Exportar sem compactar** faz o mesmo sem .zip: no computador grava as pastas direto; no celular envia as fotos e os relatórios soltos, com o município, a comunidade e o nome no nome de cada arquivo. Em cada beneficiário vão as fotos carimbadas, o relatório de cada visita, uma ficha completa (`ficha.html`, que pode ser impressa em PDF) e o arquivo `pontos.kml`, que abre no Google Earth.
- Na tela de compartilhar, escolha **Google Drive**. Com o Google Drive instalado no computador, as pastas aparecem lá também.
- **Configurações → Fazer backup** guarda tudo num arquivo .zip. Se houver muitas fotos, o backup é dividido em partes: guarde todas e, para restaurar, selecione todas juntas. Faça backup toda semana, porque se você limpar os dados do navegador ou perder o celular, os registros que não estiverem no backup se perdem.

## Importar beneficiários
Crie uma planilha com as colunas `nome; municipio; comunidade; telefone; documento` e salve como CSV. Depois use **Configurações → Importar CSV**.
