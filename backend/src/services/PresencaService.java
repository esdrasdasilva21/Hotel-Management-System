
package backend.src.services;

import backend.src.models.Funcionario;
import backend.src.models.Presenca;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

public class PresencaService {

    private final List<Presenca> presencas = new ArrayList<>();

    private final Path ficheiro =
        Path.of("data", "presencas.txt");

    private int proximoId = 1;

    private final FuncionarioService funcionarioService;

    private static final DateTimeFormatter FORMATO_DATA =
        DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public PresencaService(
            FuncionarioService funcionarioService
    ) {
        this.funcionarioService = funcionarioService;
        carregarDados();
    }

    public synchronized List<Presenca> listar() {
        return new ArrayList<>(presencas);
    }

    public synchronized Presenca registar(
            int idFuncionario,
            String estado
    ) {

        if (idFuncionario <= 0) {
            throw new IllegalArgumentException(
                "Identificador de funcionário inválido."
            );
        }

        Funcionario funcionario =
            funcionarioService.procurarPorId(idFuncionario);

        if (funcionario == null) {
            throw new IllegalArgumentException(
                "O funcionário indicado não existe."
            );
        }

        if (!"Presente".equals(estado)
                && !"Faltou".equals(estado)) {
            throw new IllegalArgumentException(
                "O estado deve ser Presente ou Faltou."
            );
        }

        String dataHora = LocalDateTime.now()
            .format(FORMATO_DATA);

        Presenca presenca = new Presenca(
            proximoId,
            funcionario.getId(),
            funcionario.getNome(),
            estado,
            dataHora
        );

        presencas.add(presenca);
        proximoId++;

        guardarDados();

        return presenca;
    }

    public synchronized void eliminarHistorico() {

        List<Presenca> copia = new ArrayList<>(presencas);

        presencas.clear();

        try {
            guardarDados();
            proximoId = 1;

        } catch (RuntimeException e) {
            presencas.addAll(copia);

            proximoId = presencas.stream()
                .mapToInt(Presenca::getId)
                .max()
                .orElse(0) + 1;

            throw e;
        }
    }

    private void carregarDados() {

        try {

            if (!Files.exists(ficheiro)) {
                return;
            }

            List<String> linhas =
                Files.readAllLines(ficheiro, StandardCharsets.UTF_8);

            for (String linha : linhas) {

                if (linha.isBlank()) {
                    continue;
                }

                String[] campos = linha.split(";", -1);

                if (campos.length != 5) {
                    throw new IOException(
                        "Registo de presença inválido."
                    );
                }

                int id = Integer.parseInt(campos[0]);
                int idFuncionario = Integer.parseInt(campos[1]);

                String nome = descodificar(campos[2]);
                String estado = descodificar(campos[3]);
                String dataHora = descodificar(campos[4]);

                Presenca presenca = new Presenca(
                    id,
                    idFuncionario,
                    nome,
                    estado,
                    dataHora
                );

                presencas.add(presenca);

                proximoId = Math.max(proximoId, id + 1);
            }

        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(
                "Não foi possível carregar o histórico de presenças.",
                e
            );
        }
    }

    private void guardarDados() {

        try {

            Files.createDirectories(ficheiro.getParent());

            List<String> linhas = new ArrayList<>();

            for (Presenca p : presencas) {

                String linha =
                    p.getId() + ";"
                    + p.getIdFuncionario() + ";"
                    + codificar(p.getNomeFuncionario()) + ";"
                    + codificar(p.getEstado()) + ";"
                    + codificar(p.getDataHora());

                linhas.add(linha);
            }

            Path temporario = ficheiro.resolveSibling(
                ficheiro.getFileName() + ".tmp"
            );

            Files.write(
                temporario,
                linhas,
                StandardCharsets.UTF_8
            );

            try {
                Files.move(
                    temporario,
                    ficheiro,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException e) {

                Files.move(
                    temporario,
                    ficheiro,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                "Erro ao guardar o histórico de presenças.",
                e
            );
        }
    }

    private String codificar(String valor) {

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                valor.getBytes(StandardCharsets.UTF_8)
            );
    }

    private String descodificar(String valor) {

        return new String(
            Base64.getUrlDecoder().decode(valor),
            StandardCharsets.UTF_8
        );
    }
}
