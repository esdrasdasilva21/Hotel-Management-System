
package backend.src.services;

import backend.src.models.Funcionario;
import backend.src.models.Presenca;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.PDColor;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RelatorioService {

    private final FuncionarioService funcionarioService;
    private final PresencaService presencaService;

    private static final float LARGURA = PDRectangle.A4.getWidth();
    private static final float ALTURA = PDRectangle.A4.getHeight();

    private static final float MARGEM = 40;
    private static final float LARGURA_UTIL = LARGURA - (MARGEM * 2);
    private static final float LIMITE_INFERIOR = 65;

    private static final float ESPACAMENTO = 8;

    private static final PDColor AZUL_ESCURO =
        new PDColor(
            new float[]{0.08f, 0.16f, 0.29f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor AZUL =
        new PDColor(
            new float[]{0.13f, 0.32f, 0.55f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor AZUL_CLARO =
        new PDColor(
            new float[]{0.91f, 0.94f, 0.98f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor CINZA =
        new PDColor(
            new float[]{0.40f, 0.44f, 0.50f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor CINZA_CLARO =
        new PDColor(
            new float[]{0.95f, 0.96f, 0.97f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor BRANCO =
        new PDColor(
            new float[]{1f, 1f, 1f},
            PDDeviceRGB.INSTANCE
        );

    private static final PDColor PRETO =
        new PDColor(
            new float[]{0.12f, 0.14f, 0.17f},
            PDDeviceRGB.INSTANCE
        );

    public RelatorioService(
            FuncionarioService funcionarioService,
            PresencaService presencaService
    ) {
        this.funcionarioService = funcionarioService;
        this.presencaService = presencaService;
    }

    // =========================================================
    // GERAÇÃO DO RELATÓRIO
    // =========================================================

    public byte[] gerarPDF() throws IOException {

        List<Funcionario> funcionarios = funcionarioService.listar();
        List<Presenca> presencas = presencaService.listar();

        long totalPresentes = presencas.stream()
            .filter(p -> "Presente".equals(p.getEstado()))
            .count();

        long totalFaltas = presencas.stream()
            .filter(p -> "Faltou".equals(p.getEstado()))
            .count();

        double taxaAssiduidade = presencas.isEmpty()
            ? 0
            : (totalPresentes * 100.0) / presencas.size();

        LocalDateTime agora = LocalDateTime.now();

        try (
            PDDocument documento = new PDDocument();
            ByteArrayOutputStream saida = new ByteArrayOutputStream()
        ) {

            Path pastaFontes = Path.of(
                "backend",
                "resources",
                "fonts"
            );

            PDType0Font fonteNormal;
            PDType0Font fonteNegrito;

            try (
                InputStream entradaNormal = Files.newInputStream(
                    pastaFontes.resolve("arial.ttf")
                );
                InputStream entradaNegrito = Files.newInputStream(
                    pastaFontes.resolve("arialbd.ttf")
                )
            ) {

                fonteNormal = PDType0Font.load(
                    documento,
                    entradaNormal
                );

                fonteNegrito = PDType0Font.load(
                    documento,
                    entradaNegrito
                );
            }

            documento.getDocumentInformation().setTitle(
                "Relatório Geral do Hotel"
            );

            documento.getDocumentInformation().setAuthor(
                "Hotel Management System"
            );

            documento.getDocumentInformation().setSubject(
                "Relatório de funcionários e assiduidade"
            );

            GerenciadorPaginas paginas = new GerenciadorPaginas(
                documento,
                fonteNormal,
                fonteNegrito
            );

            desenharTitulo(paginas, agora);

            desenharResumo(
                paginas,
                funcionarios.size(),
                presencas.size(),
                totalPresentes,
                totalFaltas,
                taxaAssiduidade
            );

            desenharTabelaFuncionarios(
                paginas,
                funcionarios
            );

            desenharTabelaPresencas(
                paginas,
                presencas
            );

            paginas.fecharPaginaAtual();

            desenharRodapes(
                documento,
                fonteNormal
            );

            documento.save(saida);

            return saida.toByteArray();
        }
    }

    // =========================================================
    // TÍTULO DO RELATÓRIO
    // =========================================================

    private void desenharTitulo(
            GerenciadorPaginas paginas,
            LocalDateTime data
    ) throws IOException {

        paginas.garantirEspaco(105);

        float y = paginas.getY();

        texto(
            paginas.stream(),
            paginas.negrito(),
            17,
            MARGEM,
            y,
            AZUL_ESCURO,
            "RELATÓRIO GERAL DO HOTEL"
        );

        y -= 23;

        texto(
            paginas.stream(),
            paginas.normal(),
            9,
            MARGEM,
            y,
            CINZA,
            "Hotel Management System | Gestão e controlo operacional"
        );

        y -= 19;

        String emissao = data.format(
            DateTimeFormatter.ofPattern(
                "dd/MM/yyyy 'às' HH:mm"
            )
        );

        texto(
            paginas.stream(),
            paginas.normal(),
            9,
            MARGEM,
            y,
            CINZA,
            "Data de emissão: " + emissao
        );

        linha(
            paginas.stream(),
            MARGEM,
            y - 10,
            LARGURA_UTIL,
            AZUL
        );

        paginas.setY(y - 30);
    }

    // =========================================================
    // RESUMO EXECUTIVO
    // =========================================================

    private void desenharResumo(
            GerenciadorPaginas paginas,
            int funcionarios,
            int registos,
            long presentes,
            long faltas,
            double taxa
    ) throws IOException {

        paginas.garantirEspaco(100);

        texto(
            paginas.stream(),
            paginas.negrito(),
            11,
            MARGEM,
            paginas.getY(),
            AZUL_ESCURO,
            "RESUMO EXECUTIVO"
        );

        paginas.setY(paginas.getY() - 17);

        float larguraCartao =
            (LARGURA_UTIL - 3 * ESPACAMENTO) / 4;

        float alturaCartao = 55;

        String[] valores = {
            String.valueOf(funcionarios),
            String.valueOf(registos),
            String.valueOf(presentes),
            String.format(Locale.US, "%.1f%%", taxa)
        };

        String[] etiquetas = {
            "Funcionários",
            "Registos",
            "Presenças",
            "Assiduidade"
        };

        for (int i = 0; i < 4; i++) {

            float x = MARGEM
                + i * (larguraCartao + ESPACAMENTO);

            float y = paginas.getY();

            caixa(
                paginas.stream(),
                x,
                y - alturaCartao,
                larguraCartao,
                alturaCartao,
                AZUL_CLARO
            );

            texto(
                paginas.stream(),
                paginas.negrito(),
                16,
                x + 9,
                y - 23,
                AZUL_ESCURO,
                valores[i]
            );

            texto(
                paginas.stream(),
                paginas.normal(),
                7.5f,
                x + 9,
                y - 40,
                CINZA,
                etiquetas[i]
            );
        }

        paginas.setY(
            paginas.getY() - alturaCartao - 23
        );

        texto(
            paginas.stream(),
            paginas.normal(),
            9,
            MARGEM,
            paginas.getY(),
            PRETO,
            "Total de faltas registadas: " + faltas
        );

        paginas.setY(paginas.getY() - 25);
    }

    // =========================================================
    // TABELA DE FUNCIONÁRIOS
    // =========================================================

    private void desenharTabelaFuncionarios(
            GerenciadorPaginas paginas,
            List<Funcionario> funcionarios
    ) throws IOException {

        String[] cabecalhos = {
            "ID",
            "Nome",
            "Cargo",
            "BI",
            "Telefone",
            "Turno",
            "Salário (AOA)"
        };

        float[] larguras = {
            25, 105, 75, 85, 72, 65, 88
        };

        tituloSecao(
            paginas,
            "01. LISTA DE FUNCIONÁRIOS"
        );

        desenharCabecalhoTabela(
            paginas,
            cabecalhos,
            larguras
        );

        if (funcionarios.isEmpty()) {

            desenharMensagemVazia(
                paginas,
                "Não existem funcionários registados."
            );

            return;
        }

        for (Funcionario funcionario : funcionarios) {

            String[] dados = {
                String.valueOf(funcionario.getId()),
                valor(funcionario.getNome()),
                valor(funcionario.getCargo()),
                valor(funcionario.getBi()),
                valor(funcionario.getTelefone()),
                valor(funcionario.getTurno()),
                formatarMoeda(funcionario.getSalario())
            };

            desenharLinhaTabela(
                paginas,
                dados,
                cabecalhos,
                larguras
            );
        }

        paginas.setY(paginas.getY() - 25);
    }

    // =========================================================
    // TABELA DE PRESENÇAS
    // =========================================================

    private void desenharTabelaPresencas(
            GerenciadorPaginas paginas,
            List<Presenca> presencas
    ) throws IOException {

        String[] cabecalhos = {
            "ID",
            "Funcionário",
            "ID Func.",
            "Estado",
            "Data e hora"
        };

        float[] larguras = {
            35, 165, 65, 85, 165
        };

        tituloSecao(
            paginas,
            "02. HISTÓRICO DE PRESENÇAS"
        );

        desenharCabecalhoTabela(
            paginas,
            cabecalhos,
            larguras
        );

        if (presencas.isEmpty()) {

            desenharMensagemVazia(
                paginas,
                "Não existem registos de presença."
            );

            return;
        }

        for (Presenca presenca : presencas) {

            String[] dados = {
                String.valueOf(presenca.getId()),
                valor(presenca.getNomeFuncionario()),
                String.valueOf(presenca.getIdFuncionario()),
                valor(presenca.getEstado()),
                formatarData(presenca.getDataHora())
            };

            desenharLinhaTabela(
                paginas,
                dados,
                cabecalhos,
                larguras
            );
        }
    }

    // =========================================================
    // TÍTULOS DAS SECÇÕES
    // =========================================================

    private void tituloSecao(
            GerenciadorPaginas paginas,
            String titulo
    ) throws IOException {

        // Reserva espaço para o título e o cabeçalho da tabela.
        paginas.garantirEspaco(65);

        texto(
            paginas.stream(),
            paginas.negrito(),
            11,
            MARGEM,
            paginas.getY(),
            AZUL_ESCURO,
            titulo
        );

        paginas.setY(paginas.getY() - 17);
    }

    // =========================================================
    // CABEÇALHO DA TABELA
    // =========================================================

    private void desenharCabecalhoTabela(
            GerenciadorPaginas paginas,
            String[] cabecalhos,
            float[] larguras
    ) throws IOException {

        float alturaLinha = 25;

        paginas.garantirEspaco(alturaLinha + 5);

        float x = MARGEM;
        float y = paginas.getY();

        caixa(
            paginas.stream(),
            MARGEM,
            y - alturaLinha,
            LARGURA_UTIL,
            alturaLinha,
            AZUL_ESCURO
        );

        for (int i = 0; i < cabecalhos.length; i++) {

            textoAjustado(
                paginas.stream(),
                paginas.negrito(),
                7.5f,
                x + 5,
                y - 16,
                larguras[i] - 9,
                BRANCO,
                cabecalhos[i]
            );

            x += larguras[i];
        }

        paginas.setY(y - alturaLinha);
    }

    // =========================================================
    // LINHAS DA TABELA
    // =========================================================

    
private void desenharLinhaTabela(
        GerenciadorPaginas paginas,
        String[] dados,
        String[] cabecalhos,
        float[] larguras
) throws IOException {

    List<List<String>> celulas = new ArrayList<>();

    float alturaTexto = 9.5f;
    float padding = 7;

    int maxLinhas = 1;

    // Prepara o conteúdo de cada célula.
    for (int i = 0; i < dados.length; i++) {

        List<String> linhas = quebrarTexto(
            paginas.normal(),
            7.5f,
            dados[i],
            larguras[i] - 10
        );

        celulas.add(linhas);

        maxLinhas = Math.max(
            maxLinhas,
            linhas.size()
        );
    }

    int indiceLinha = 0;

    // Mantém a mesma cor em todas as partes da linha.
    PDColor corFundo =
        paginas.numeroLinha() % 2 == 0
            ? CINZA_CLARO
            : BRANCO;

    // Desenha a linha, dividindo-a quando necessário.
    while (indiceLinha < maxLinhas) {

        int paginaAnterior = paginas.numeroPagina();

        // Garante espaço para pelo menos uma linha de texto.
        paginas.garantirEspaco(
            alturaTexto + (padding * 2)
        );

        // Se mudou de página, repete o cabeçalho.
        if (paginas.numeroPagina() != paginaAnterior) {

            desenharCabecalhoTabela(
                paginas,
                cabecalhos,
                larguras
            );
        }

        float espacoDisponivel =
            paginas.getY() - LIMITE_INFERIOR;

        int linhasDisponiveis = (int) Math.floor(
            (espacoDisponivel - (padding * 2))
            / alturaTexto
        );

        // Protecção adicional contra falta de espaço.
        if (linhasDisponiveis < 1) {
            throw new IOException(
                "Não foi possível reservar espaço para a linha da tabela."
            );
        }

        int quantidadeLinhas = Math.min(
            maxLinhas - indiceLinha,
            linhasDisponiveis
        );

        float alturaFragmento = Math.max(
            23,
            (quantidadeLinhas * alturaTexto)
                + (padding * 2)
        );

        float x = MARGEM;
        float y = paginas.getY();

        // Desenha o fundo da parte actual da linha.
        caixa(
            paginas.stream(),
            MARGEM,
            y - alturaFragmento,
            LARGURA_UTIL,
            alturaFragmento,
            corFundo
        );

        // Desenha as células.
        for (int i = 0; i < dados.length; i++) {

            float posicaoY = y - 14;

            List<String> linhasCelula = celulas.get(i);

            int limite = Math.min(
                indiceLinha + quantidadeLinhas,
                linhasCelula.size()
            );

            for (
                int j = indiceLinha;
                j < limite;
                j++
            ) {

                texto(
                    paginas.stream(),
                    paginas.normal(),
                    7.5f,
                    x + 5,
                    posicaoY,
                    PRETO,
                    linhasCelula.get(j)
                );

                posicaoY -= alturaTexto;
            }

            x += larguras[i];
        }

        // Actualiza a posição vertical.
        paginas.setY(
            y - alturaFragmento
        );

        indiceLinha += quantidadeLinhas;
    }

    // Conta apenas uma linha lógica, mesmo que ocupe
    // várias páginas.
    paginas.incrementarLinha();
}


    // =========================================================
    // MENSAGENS DE TABELAS VAZIAS
    // =========================================================

    private void desenharMensagemVazia(
            GerenciadorPaginas paginas,
            String mensagem
    ) throws IOException {

        paginas.garantirEspaco(35);

        texto(
            paginas.stream(),
            paginas.normal(),
            9,
            MARGEM + 5,
            paginas.getY() - 15,
            CINZA,
            mensagem
        );

        paginas.setY(paginas.getY() - 35);
    }

    // =========================================================
    // RODAPÉS E NUMERAÇÃO
    // =========================================================

    private void desenharRodapes(
            PDDocument documento,
            PDType0Font fonte
    ) throws IOException {

        int total = documento.getNumberOfPages();

        for (int i = 0; i < total; i++) {

            PDPage pagina = documento.getPage(i);

            try (
                PDPageContentStream stream =
                    new PDPageContentStream(
                        documento,
                        pagina,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    )
            ) {

                linha(
                    stream,
                    MARGEM,
                    48,
                    LARGURA_UTIL,
                    CINZA
                );

                texto(
                    stream,
                    fonte,
                    7.5f,
                    MARGEM,
                    34,
                    CINZA,
                    "Hotel Management System | Documento gerado automaticamente"
                );

                String numeracao =
                    "Página " + (i + 1) + " de " + total;

                float larguraTexto =
                    fonte.getStringWidth(numeracao)
                    * 7.5f / 1000;

                texto(
                    stream,
                    fonte,
                    7.5f,
                    LARGURA - MARGEM - larguraTexto,
                    34,
                    CINZA,
                    numeracao
                );
            }
        }
    }

    // =========================================================
    // DESENHO DE TEXTO
    // =========================================================

    private void texto(
            PDPageContentStream stream,
            PDType0Font fonte,
            float tamanho,
            float x,
            float y,
            PDColor cor,
            String valor
    ) throws IOException {

        stream.beginText();

        stream.setFont(fonte, tamanho);
        stream.setNonStrokingColor(cor);

        stream.newLineAtOffset(x, y);

        stream.showText(
            valor == null ? "" : valor
        );

        stream.endText();
    }

    // =========================================================
    // TEXTO COM LARGURA LIMITADA
    // =========================================================

   
private void textoAjustado(
        PDPageContentStream stream,
        PDType0Font fonte,
        float tamanho,
        float x,
        float y,
        float larguraMaxima,
        PDColor cor,
        String valor
) throws IOException {

    String original = valor == null ? "" : valor;
    String ajustado = original;

    float larguraOriginal =
        fonte.getStringWidth(original) * tamanho / 1000;

    if (larguraOriginal > larguraMaxima) {

        String reticencias = "…";

        float larguraReticencias =
            fonte.getStringWidth(reticencias) * tamanho / 1000;

        if (larguraReticencias > larguraMaxima) {
            ajustado = "";
        } else {

            ajustado = reticencias;
            int fim = original.length();

            while (fim > 0) {

                String candidato =
                    original.substring(0, fim) + reticencias;

                float larguraCandidato =
                    fonte.getStringWidth(candidato) * tamanho / 1000;

                if (larguraCandidato <= larguraMaxima) {
                    ajustado = candidato;
                    break;
                }

                fim = original.offsetByCodePoints(fim, -1);
            }
        }
    }

    texto(
        stream,
        fonte,
        tamanho,
        x,
        y,
        cor,
        ajustado
    );
}


    // =========================================================
    // DESENHO DE CAIXAS
    // =========================================================

    private void caixa(
            PDPageContentStream stream,
            float x,
            float y,
            float largura,
            float altura,
            PDColor cor
    ) throws IOException {

        stream.setNonStrokingColor(cor);

        stream.addRect(
            x,
            y,
            largura,
            altura
        );

        stream.fill();
    }

    // =========================================================
    // DESENHO DE LINHAS
    // =========================================================

    private void linha(
            PDPageContentStream stream,
            float x,
            float y,
            float largura,
            PDColor cor
    ) throws IOException {

        stream.setStrokingColor(cor);
        stream.setLineWidth(0.6f);

        stream.moveTo(x, y);
        stream.lineTo(x + largura, y);

        stream.stroke();
    }

    // =========================================================
    // QUEBRA DE TEXTO
    // =========================================================

    


private List<String> quebrarTexto(
        PDType0Font fonte,
        float tamanho,
        String conteudo,
        float larguraMaxima
) throws IOException {

    List<String> linhas = new ArrayList<>();

    if (conteudo == null || conteudo.isBlank()) {
        linhas.add("-");
        return linhas;
    }

    if (fonte == null || tamanho <= 0 || larguraMaxima <= 0) {
        throw new IOException(
            "Parâmetros inválidos para a quebra de texto."
        );
    }

    StringBuilder linhaAtual = new StringBuilder();

    for (String palavra : conteudo.trim().split("\\s+")) {

        String tentativa = linhaAtual.length() == 0
            ? palavra
            : linhaAtual + " " + palavra;

        float larguraTentativa =
            fonte.getStringWidth(tentativa)
            * tamanho / 1000f;

        // A palavra cabe na linha actual.
        if (larguraTentativa <= larguraMaxima) {
            linhaAtual.setLength(0);
            linhaAtual.append(tentativa);
            continue;
        }

        // Guarda a linha anterior antes de tratar a palavra.
        if (linhaAtual.length() > 0) {
            linhas.add(linhaAtual.toString());
            linhaAtual.setLength(0);
        }

        // Se a palavra não couber sozinha, divide-a por code points.
        StringBuilder fragmento = new StringBuilder();

        int[] caracteres = palavra.codePoints().toArray();

        for (int codigo : caracteres) {

            String caractere = new String(
                Character.toChars(codigo)
            );

            String teste = fragmento.toString() + caractere;

            float larguraFragmento =
                fonte.getStringWidth(teste)
                * tamanho / 1000f;

            if (larguraFragmento > larguraMaxima) {

                if (fragmento.length() == 0) {
                    throw new IOException(
                        "Um carácter excede a largura máxima da célula."
                    );
                }

                linhas.add(fragmento.toString());
                fragmento.setLength(0);

                float larguraCaractere =
                    fonte.getStringWidth(caractere)
                    * tamanho / 1000f;

                if (larguraCaractere > larguraMaxima) {
                    throw new IOException(
                        "Um carácter excede a largura máxima da célula."
                    );
                }
            }

            fragmento.append(caractere);
        }

        // Mantém o último fragmento disponível para a próxima palavra.
        linhaAtual.append(fragmento);
    }

    if (linhaAtual.length() > 0) {
        linhas.add(linhaAtual.toString());
    }

    if (linhas.isEmpty()) {
        linhas.add("-");
    }

    return linhas;
}




    // =========================================================
    // FORMATAÇÃO DE DADOS
    // =========================================================

    private String formatarMoeda(double valor) {

        NumberFormat formato = NumberFormat.getNumberInstance(
            Locale.forLanguageTag("pt-AO")
        );

        formato.setMinimumFractionDigits(2);
        formato.setMaximumFractionDigits(2);

        return formato.format(valor);
    }

    private String formatarData(String data) {

        if (data == null || data.isBlank()) {
            return "-";
        }

        try {

            return LocalDateTime.parse(data).format(
                DateTimeFormatter.ofPattern(
                    "dd/MM/yyyy HH:mm"
                )
            );

        } catch (Exception e) {

            return data;
        }
    }

    private String valor(String texto) {

        return texto == null || texto.isBlank()
            ? "-"
            : texto;
    }

    // =========================================================
    // GESTOR DE PAGINAÇÃO
    // =========================================================

    private class GerenciadorPaginas {

        private final PDDocument documento;

        private final PDType0Font normal;
        private final PDType0Font negrito;

        private PDPage pagina;
        private PDPageContentStream stream;

        private float y;

        private int linhas;
        private int numero;

        GerenciadorPaginas(
                PDDocument documento,
                PDType0Font normal,
                PDType0Font negrito
        ) throws IOException {

            this.documento = documento;
            this.normal = normal;
            this.negrito = negrito;

            novaPagina();
        }

        // -----------------------------------------------------
        // CRIA UMA NOVA PÁGINA
        // -----------------------------------------------------

        private void novaPagina() throws IOException {

            fecharPaginaAtual();

            pagina = new PDPage(PDRectangle.A4);

            documento.addPage(pagina);

            stream = new PDPageContentStream(
                documento,
                pagina
            );

            numero++;
            linhas = 0;

            // Barra superior.
            caixa(
                stream,
                0,
                ALTURA - 9,
                LARGURA,
                9,
                AZUL_ESCURO
            );

            // Identificação do sistema.
            texto(
                stream,
                negrito,
                9,
                MARGEM,
                ALTURA - 30,
                AZUL_ESCURO,
                "HOTEL MANAGEMENT SYSTEM"
            );

            texto(
                stream,
                normal,
                8,
                LARGURA - 145,
                ALTURA - 30,
                CINZA,
                "RELATÓRIO DE GESTÃO"
            );

            linha(
                stream,
                MARGEM,
                ALTURA - 42,
                LARGURA_UTIL,
                AZUL_CLARO
            );

            y = ALTURA - 65;
        }

        // -----------------------------------------------------
        // CONTROLO DE ESPAÇO
        // -----------------------------------------------------

        void garantirEspaco(float altura) throws IOException {

            if (y - altura < LIMITE_INFERIOR) {
                novaPagina();
            }
        }

        // -----------------------------------------------------
        // FECHA A PÁGINA ACTUAL
        // -----------------------------------------------------

        void fecharPaginaAtual() throws IOException {

            if (stream != null) {

                stream.close();

                stream = null;
            }
        }

        // -----------------------------------------------------
        // ACESSORES
        // -----------------------------------------------------

        PDPageContentStream stream() {
            return stream;
        }

        PDType0Font normal() {
            return normal;
        }

        PDType0Font negrito() {
            return negrito;
        }

        float getY() {
            return y;
        }

        void setY(float y) {
            this.y = y;
        }

        int numeroPagina() {
            return numero;
        }

        int numeroLinha() {
            return linhas;
        }

        void incrementarLinha() {
            linhas++;
        }
    }
}
