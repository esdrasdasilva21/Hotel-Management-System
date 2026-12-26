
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class PresencaService {

    private final List<Presenca> presencas = new ArrayList<>();

    private final Path ficheiro =
        Path.of("data", "presencas.txt");

    private final Path ficheiroSequencia =
        Path.of("data", "presencas.seq");

    private final Path ficheiroFuncionarios =
        Path.of("data", "funcionarios.txt");

    private final Path ficheiroSequenciaFuncionarios =
        Path.of("data", "funcionarios.seq");

    private final FuncionarioService funcionarioService;

    private int proximoId = 1;

    private static final DateTimeFormatter FORMATO_DATA =
        DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public PresencaService(FuncionarioService funcionarioService) {
        this.funcionarioService = funcionarioService;
        carregarDados();
    }

    public synchronized List<Presenca> listar() {
        return new ArrayList<>(presencas);
    }
    public synchronized List<Presenca> listarPorFuncionarioUuid(
        String uuid
) {

    if (uuid == null || uuid.isBlank()) {
        return List.of();
    }

    Funcionario funcionario =
        funcionarioService.procurarPorUuid(uuid);

    if (funcionario == null) {
        return List.of();
    }

    List<Presenca> resultado = new ArrayList<>();

    for (Presenca presenca : presencas) {

        if (presenca.getIdFuncionario() == funcionario.getId()) {
            resultado.add(presenca);
        }
    }

    return resultado;
}
    /*
 * Remove uma presença individual pelo seu identificador.
 *
 * Preserva os IDs dos restantes registos e não altera
 * a sequência de identificadores.
 */
public synchronized boolean removerPresenca(int idPresenca) {

    if (idPresenca <= 0) {
        throw new IllegalArgumentException(
            "Identificador de presença inválido."
        );
    }

    List<Presenca> novasPresencas =
        new ArrayList<>(presencas);

    boolean removida = novasPresencas.removeIf(
        p -> p.getId() == idPresenca
    );

    if (!removida) {
        return false;
    }

    // Persistir primeiro.
    guardarPresencas(novasPresencas);

    // Actualizar a memória apenas após a gravação.
    presencas.clear();
    presencas.addAll(novasPresencas);

    return true;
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

        if (proximoId >= Integer.MAX_VALUE - 1) {
            throw new IllegalStateException(
                "Limite de identificadores de presenças atingido."
            );
        }

        int id = proximoId;
        int proximoIdSeguinte = id + 1;

        String dataHora = LocalDateTime.now()
            .format(FORMATO_DATA);

        Presenca presenca = new Presenca(
            id,
            funcionario.getId(),
            funcionario.getNome(),
            estado,
            dataHora
        );

        guardarSequencia(proximoIdSeguinte);
        proximoId = proximoIdSeguinte;

        presencas.add(presenca);

        try {
            guardarDados();

        } catch (RuntimeException e) {
            presencas.remove(presenca);
            throw e;
        }

        return presenca;
    }

    /*
     * Remove um funcionário, elimina o seu histórico
     * e renumera os funcionários restantes.
     *
     * A ordem dos bloqueios é:
     * PresencaService -> FuncionarioService.
     */
    public synchronized boolean removerFuncionario(
            int idFuncionario
    ) throws IOException {

        if (idFuncionario <= 0) {
            throw new IllegalArgumentException(
                "Identificador de funcionário inválido."
            );
        }

        List<Funcionario> funcionariosAntigos =
            funcionarioService.listar();

        List<Funcionario> novosFuncionarios =
            funcionarioService.prepararRenumeracao(idFuncionario);

        if (novosFuncionarios == null) {
            return false;
        }

        /*
         * Construir o mapa dos identificadores antigos
         * para os novos identificadores.
         */
        Map<Integer, Integer> mapaIds = new HashMap<>();

        List<Funcionario> funcionariosOrdenados =
            new ArrayList<>(funcionariosAntigos);

        funcionariosOrdenados.sort(
            Comparator.comparingInt(Funcionario::getId)
        );

        int novoId = 1;

        for (Funcionario funcionario : funcionariosOrdenados) {

            int idAntigo = funcionario.getId();

            if (idAntigo == idFuncionario) {
                continue;
            }

            mapaIds.put(idAntigo, novoId);
            novoId++;
        }

        /*
         * Preparar o novo histórico:
         * - eliminar registos do funcionário removido;
         * - actualizar referências dos restantes;
         * - preservar os IDs dos registos de presença.
         */
        List<Presenca> novasPresencas = new ArrayList<>();

        for (Presenca presenca : presencas) {

            int idFuncionarioAntigo =
                presenca.getIdFuncionario();

            if (idFuncionarioAntigo == idFuncionario) {
                continue;
            }

            Integer novoIdFuncionario =
                mapaIds.get(idFuncionarioAntigo);

            if (novoIdFuncionario == null) {
                throw new IllegalStateException(
                    "O histórico contém uma referência a um funcionário inexistente: "
                    + idFuncionarioAntigo
                );
            }

            novasPresencas.add(
                new Presenca(
                    presenca.getId(),
                    novoIdFuncionario,
                    presenca.getNomeFuncionario(),
                    presenca.getEstado(),
                    presenca.getDataHora()
                )
            );
        }

        /*
         * Capturar o estado anterior dos quatro ficheiros.
         */
        EstadoFicheiros estadoAnterior =
            capturarEstadoFicheiros();

        try {

            /*
             * Guardar os funcionários renumerados.
             */
            funcionarioService.guardarRenumeracao(
                novosFuncionarios
            );

            /*
             * Guardar o histórico com as referências actualizadas.
             */
            guardarPresencas(novasPresencas);

            /*
             * Só actualizar a memória depois de todas
             * as gravações terem sido concluídas.
             */
            funcionarioService.aplicarRenumeracao(
                novosFuncionarios
            );

            presencas.clear();
            presencas.addAll(novasPresencas);

            return true;

        } catch (IOException | RuntimeException erro) {

            /*
             * Se alguma gravação falhar, restaurar
             * os ficheiros para o estado anterior.
             */
            try {

                restaurarEstadoFicheiros(estadoAnterior);

            } catch (IOException erroRestauro) {

                erro.addSuppressed(erroRestauro);

                throw new IllegalStateException(
                    "A operação falhou e não foi possível restaurar "
                    + "todos os ficheiros. Verifique os dados persistidos.",
                    erro
                );
            }

            if (erro instanceof IOException erroIO) {
                throw erroIO;
            }

            throw (RuntimeException) erro;
        }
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

                    presencas.add(
                        new Presenca(
                            id,
                            idFuncionario,
                            nome,
                            estado,
                            dataHora
                        )
                    );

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
                    Integer.parseInt(
                        linhasSequencia.get(0).trim()
                    );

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
        guardarPresencas(presencas);
    }

    private void guardarPresencas(List<Presenca> lista) {

        List<String> linhas = new ArrayList<>();

        for (Presenca p : lista) {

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
        guardarSequencia(proximoId);
    }

    private void guardarSequencia(int sequencia) {

        escreverAtomicamente(
            ficheiroSequencia,
            List.of(String.valueOf(sequencia))
        );
    }

    private EstadoFicheiros capturarEstadoFicheiros()
            throws IOException {

        return new EstadoFicheiros(
            capturarFicheiro(ficheiro),
            capturarFicheiro(ficheiroSequencia),
            capturarFicheiro(ficheiroFuncionarios),
            capturarFicheiro(ficheiroSequenciaFuncionarios)
        );
    }

    private byte[] capturarFicheiro(Path caminho)
            throws IOException {

        if (!Files.exists(caminho)) {
            return null;
        }

        return Files.readAllBytes(caminho);
    }

    private void restaurarEstadoFicheiros(
            EstadoFicheiros estado
    ) throws IOException {

        restaurarFicheiro(
            ficheiro,
            estado.presencas()
        );

        restaurarFicheiro(
            ficheiroSequencia,
            estado.sequenciaPresencas()
        );

        restaurarFicheiro(
            ficheiroFuncionarios,
            estado.funcionarios()
        );

        restaurarFicheiro(
            ficheiroSequenciaFuncionarios,
            estado.sequenciaFuncionarios()
        );
    }

  
private void restaurarFicheiro(
        Path caminho,
        byte[] conteudo
) throws IOException {

    if (conteudo == null) {
        Files.deleteIfExists(caminho);
        return;
    }

    Files.createDirectories(caminho.getParent());

    Path temporario = caminho.resolveSibling(
        caminho.getFileName() + ".restore.tmp"
    );

    try {

        // Escrever o conteúdo anterior num ficheiro temporário.
        Files.write(temporario, conteudo);

        try {

            // Substituir o ficheiro definitivo atomicamente.
            Files.move(
                temporario,
                caminho,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            );

        } catch (AtomicMoveNotSupportedException e) {

            // Alternativa para sistemas sem suporte a ATOMIC_MOVE.
            Files.move(
                temporario,
                caminho,
                StandardCopyOption.REPLACE_EXISTING
            );
        }

    } finally {

        Files.deleteIfExists(temporario);
    }
}


    private record EstadoFicheiros(
        byte[] presencas,
        byte[] sequenciaPresencas,
        byte[] funcionarios,
        byte[] sequenciaFuncionarios
    ) {}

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
