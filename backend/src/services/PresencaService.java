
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
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PresencaService {

    private final List<Presenca> presencas = new ArrayList<>();

    private final Path ficheiro =
        Path.of("data", "presencas.txt");

    private final Path ficheiroSequencia =
        Path.of("data", "presencas.seq");

    private final FuncionarioService funcionarioService;

    private int proximoId = 1;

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

        validarEstado(estado);

        if (proximoId >= Integer.MAX_VALUE) {
            throw new IllegalStateException(
                "Limite de identificadores de presenças atingido."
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

        int idAnterior = proximoId;
        proximoId++;

        try {
            guardarSequencia();
            presencas.add(presenca);
            guardarDados();

        } catch (RuntimeException e) {

            presencas.remove(presenca);

            // O identificador não é reutilizado nesta execução.
            throw e;
        }

        return presenca;
    }

    public synchronized void eliminarHistorico() {

        List<Presenca> copia =
            new ArrayList<>(presencas);

        presencas.clear();

        try {
            guardarDados();

        } catch (RuntimeException e) {

            presencas.clear();
            presencas.addAll(copia);

            throw e;
        }
    }

    private void carregarDados() {

        try {
            Files.createDirectories(ficheiro.getParent());

            Set<Integer> ids = new HashSet<>();

            int maiorId = 0;

            if (Files.exists(ficheiro)) {

                List<String> linhas = Files.readAllLines(
                    ficheiro,
                    StandardCharsets.UTF_8
                );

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
                    int idFuncionario =
                        Integer.parseInt(campos[1]);

                    if (id <= 0 || idFuncionario <= 0) {
                        throw new IOException(
                            "Identificador de presença inválido."
                        );
                    }

                    if (!ids.add(id)) {
                        throw new IOException(
                            "Existem identificadores de presença duplicados."
                        );
                    }

                    String nome = descodificar(campos[2]);
                    String estado = descodificar(campos[3]);
                    String dataHora = descodificar(campos[4]);

                    if (nome.isBlank()) {
                        throw new IOException(
                            "Nome de funcionário inválido no histórico."
                        );
                    }

                    validarEstado(estado);

                    LocalDateTime.parse(
                        dataHora,
                        FORMATO_DATA
                    );

                    presencas.add(new Presenca(
                        id,
                        idFuncionario,
                        nome,
                        estado,
                        dataHora
                    ));

                    maiorId = Math.max(maiorId, id);
                }
            }

            if (maiorId >= Integer.MAX_VALUE - 1) {
                throw new IOException(
                    "Limite de identificadores atingido."
                );
            }

            int proximoCalculado = maiorId + 1;

            if (Files.exists(ficheiroSequencia)) {

                List<String> linhasSequencia =
                    Files.readAllLines(
                        ficheiroSequencia,
                        StandardCharsets.UTF_8
                    );

                if (linhasSequencia.size() != 1) {
                    throw new IOException(
                        "Ficheiro de sequência inválido."
                    );
                }

                int sequenciaGuardada =
                    Integer.parseInt(linhasSequencia.get(0).trim());

                if (sequenciaGuardada <= 0
                        || sequenciaGuardada >= Integer.MAX_VALUE) {
                    throw new IOException(
                        "Sequência de identificadores inválida."
                    );
                }

                proximoCalculado = Math.max(
                    proximoCalculado,
                    sequenciaGuardada
                );
            }

            proximoId = proximoCalculado;

            presencas.sort(
                Comparator.comparingInt(Presenca::getId)
            );

            guardarSequencia();

        } catch (IOException | RuntimeException e) {

            throw new IllegalStateException(
                "Não foi possível carregar o histórico de presenças.",
                e
            );
        }
    }

    private void guardarDados() {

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

        escreverAtomicamente(ficheiro, linhas);
    }

    private void guardarSequencia() {

        escreverAtomicamente(
            ficheiroSequencia,
            List.of(String.valueOf(proximoId))
        );
    }

    private void escreverAtomicamente(
            Path destino,
            List<String> linhas
    ) {

        Path temporario = destino.resolveSibling(
            destino.getFileName() + ".tmp"
        );

        try {

            Files.createDirectories(destino.getParent());

            Files.write(
                temporario,
                linhas,
                StandardCharsets.UTF_8
            );

            try {

                Files.move(
                    temporario,
                    destino,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException e) {

                Files.move(
                    temporario,
                    destino,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

        } catch (IOException e) {

            throw new IllegalStateException(
                "Erro ao guardar os dados de presenças.",
                e
            );

        } finally {

            try {
                Files.deleteIfExists(temporario);

            } catch (IOException e) {
                System.err.println(
                    "Não foi possível remover um ficheiro temporário."
                );
            }
        }
    }

    private void validarEstado(String estado) {

        if (!"Presente".equals(estado)
                && !"Faltou".equals(estado)) {

            throw new IllegalArgumentException(
                "O estado deve ser Presente ou Faltou."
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
