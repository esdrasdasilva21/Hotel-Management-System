
package backend.src.services;

import backend.src.models.Funcionario;
import backend.src.models.Presenca;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RelatorioService {

    private final FuncionarioService funcionarioService;
    private final PresencaService presencaService;

    private static final int LINHAS_POR_PAGINA = 45;

    public RelatorioService(
            FuncionarioService funcionarioService,
            PresencaService presencaService
    ) {
        this.funcionarioService = funcionarioService;
        this.presencaService = presencaService;
    }

    public byte[] gerarPDF() throws IOException {

        List<Funcionario> funcionarios =
            funcionarioService.listar();

        List<Presenca> presencas =
            presencaService.listar();

        long totalPresentes = presencas.stream()
            .filter(p -> "Presente".equals(p.getEstado()))
            .count();

        long totalFaltas = presencas.stream()
            .filter(p -> "Faltou".equals(p.getEstado()))
            .count();

        double assiduidade = presencas.isEmpty()
            ? 0
            : (totalPresentes * 100.0) / presencas.size();

        List<String> linhas = new ArrayList<>();

        linhas.add("HOTEL MANAGEMENT SYSTEM");
        linhas.add("RELATORIO GERAL DO HOTEL");
        linhas.add("");

        linhas.add("Data de emissao: " +
            LocalDateTime.now().format(
                DateTimeFormatter.ofPattern(
                    "dd/MM/yyyy HH:mm:ss"
                )
            )
        );

        linhas.add("");
        linhas.add("RESUMO GERAL");
        linhas.add("-----------------------------------------------");

        linhas.add("Total de funcionarios: " + funcionarios.size());
        linhas.add("Total de registos: " + presencas.size());
        linhas.add("Presencas: " + totalPresentes);
        linhas.add("Faltas: " + totalFaltas);

        linhas.add(String.format(
            Locale.US,
            "Taxa de presenca: %.2f%%",
            assiduidade
        ));

        linhas.add("");
        linhas.add("LISTA DE FUNCIONARIOS");
        linhas.add("-----------------------------------------------");

        if (funcionarios.isEmpty()) {
            linhas.add("Nenhum funcionario registado.");
        } else {
            for (Funcionario f : funcionarios) {

                linhas.add(
                    "ID: " + f.getId()
                    + " | Nome: " + f.getNome()
                );

                linhas.add(
                    "Cargo: " + f.getCargo()
                    + " | BI: " + f.getBi()
                );

                linhas.add(
                    "Telefone: " + f.getTelefone()
                    + " | Turno: " + f.getTurno()
                );

                linhas.add(String.format(
                    Locale.US,
                    "Salario: %.2f AOA",
                    f.getSalario()
                ));

                linhas.add("");
            }
        }

        linhas.add("");
        linhas.add("HISTORICO DE PRESENCAS");
        linhas.add("-----------------------------------------------");

        if (presencas.isEmpty()) {
            linhas.add("Nenhum registo de presenca encontrado.");
        } else {
            for (Presenca p : presencas) {

                linhas.add(
                    "Funcionario: " + p.getNomeFuncionario()
                );

                linhas.add(
                    "ID: " + p.getIdFuncionario()
                    + " | Estado: " + p.getEstado()
                );

                linhas.add("Data: " + p.getDataHora());
                linhas.add("");
            }
        }

        return criarDocumentoPDF(linhas);
    }

    private byte[] criarDocumentoPDF(
            List<String> linhas
    ) throws IOException {

        List<List<String>> paginas = new ArrayList<>();

        for (int i = 0; i < linhas.size(); i += LINHAS_POR_PAGINA) {

            paginas.add(
                linhas.subList(
                    i,
                    Math.min(i + LINHAS_POR_PAGINA, linhas.size())
                )
            );
        }

        if (paginas.isEmpty()) {
            paginas.add(List.of("Relatorio vazio."));
        }

        int totalPaginas = paginas.size();

        List<String> objetos = new ArrayList<>();

        objetos.add("<< /Type /Catalog /Pages 2 0 R >>");

        StringBuilder referenciasPaginas = new StringBuilder();

        for (int i = 0; i < totalPaginas; i++) {
            int idPagina = 3 + (i * 2);

            referenciasPaginas.append(idPagina)
                .append(" 0 R ");
        }

        objetos.add(
            "<< /Type /Pages /Kids ["
            + referenciasPaginas
            + "] /Count "
            + totalPaginas
            + " >>"
        );

        objetos.add(
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
        );

        objetos.add(
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>"
        );

        for (int i = 0; i < totalPaginas; i++) {

            int idPagina = 3 + (i * 2);
            int idConteudo = idPagina + 1;

            objetos.add(
                "<< /Type /Page /Parent 2 0 R "
                + "/MediaBox [0 0 595 842] "
                + "/Resources << /Font << "
                + "/F1 3 0 R /F2 4 0 R "
                + ">> >> "
                + "/Contents "
                + idConteudo
                + " 0 R >>"
            );

            StringBuilder conteudo = new StringBuilder();

            conteudo.append("BT\n");
            conteudo.append("/F2 16 Tf\n");
            conteudo.append("50 800 Td\n");
            conteudo.append("(HOTEL MANAGEMENT SYSTEM) Tj\n");

            conteudo.append("/F1 9 Tf\n");

            int posicao = 0;

            for (String linha : paginas.get(i)) {

                if (posicao == 0) {
                    conteudo.append("0 -30 Td\n");
                } else {
                    conteudo.append("0 -15 Td\n");
                }

                conteudo.append("(")
                    .append(escaparPDF(limitar(linha, 95)))
                    .append(") Tj\n");

                posicao++;
            }

            conteudo.append("ET\n");

            conteudo.append("BT\n");
            conteudo.append("/F1 8 Tf\n");
            conteudo.append("480 25 Td\n");
            conteudo.append("(Pagina ")
                .append(i + 1)
                .append(" de ")
                .append(totalPaginas)
                .append(") Tj\n");
            conteudo.append("ET\n");

            byte[] bytes = conteudo.toString()
                .getBytes(StandardCharsets.ISO_8859_1);

            objetos.add(
                "<< /Length "
                + bytes.length
                + " >>\nstream\n"
                + conteudo
                + "endstream"
            );
        }

        ByteArrayOutputStream pdf =
            new ByteArrayOutputStream();

        pdf.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));

        List<Integer> offsets = new ArrayList<>();

        offsets.add(0);

        for (int i = 0; i < objetos.size(); i++) {

            offsets.add(pdf.size());

            String objeto =
                (i + 1) + " 0 obj\n"
                + objetos.get(i)
                + "\nendobj\n";

            pdf.write(
                objeto.getBytes(StandardCharsets.ISO_8859_1)
            );
        }

        int inicioXref = pdf.size();

        pdf.write(
            ("xref\n0 " + (objetos.size() + 1) + "\n")
                .getBytes(StandardCharsets.US_ASCII)
        );

        pdf.write(
            "0000000000 65535 f \n"
                .getBytes(StandardCharsets.US_ASCII)
        );

        for (int i = 1; i < offsets.size(); i++) {

            String offset = String.format(
                Locale.US,
                "%010d 00000 n \n",
                offsets.get(i)
            );

            pdf.write(
                offset.getBytes(StandardCharsets.US_ASCII)
            );
        }

        pdf.write(
            ("trailer\n<< /Size "
                + (objetos.size() + 1)
                + " /Root 1 0 R >>\n"
                + "startxref\n"
                + inicioXref
                + "\n%%EOF")
                .getBytes(StandardCharsets.US_ASCII)
        );

        return pdf.toByteArray();
    }

    private String escaparPDF(String texto) {

        return texto
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace("\r", " ")
            .replace("\n", " ");
    }

    private String limitar(String texto, int tamanho) {

        if (texto == null) {
            return "";
        }

        if (texto.length() <= tamanho) {
            return texto;
        }

        return texto.substring(0, tamanho - 3) + "...";
    }
}
