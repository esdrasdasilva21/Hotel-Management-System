
package backend.src.services;

import backend.src.models.Funcionario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class FuncionarioService {

    private final List<Funcionario> funcionarios =
        new ArrayList<>();

    private final Path ficheiro =
        Path.of("data", "funcionarios.txt");

    private final Path ficheiroSequencia =
        Path.of("data", "funcionarios.seq");

    private int proximoId = 1;

    private static final String REGEX_BI =
        "^[0-9]{9}[A-Z]{2}[0-9]{3}$";

    private static final String REGEX_TELEFONE =
        "^[29][0-9]{8}$";

    public FuncionarioService() throws IOException {
        carregarFuncionarios();
    }

    // Listar funcionários
    public synchronized List<Funcionario> listar() {
        return List.copyOf(funcionarios);
    }

    // Procurar funcionário pelo ID numérico
    public synchronized Funcionario procurarPorId(int id) {

        return funcionarios.stream()
            .filter(f -> f.getId() == id)
            .findFirst()
            .orElse(null);
    }

    // Procurar funcionário pela identidade permanente
    public synchronized Funcionario procurarPorUuid(
            String uuid
    ) {

        if (uuid == null || uuid.isBlank()) {
            return null;
        }

        return funcionarios.stream()
            .filter(f -> f.getUuid().equals(uuid))
            .findFirst()
            .orElse(null);
    }

    // Cadastrar funcionário
    public synchronized Funcionario cadastrar(
            String nome,
            String bi,
            String cargo,
            double salario,
            String telefone,
            String turno
    ) throws IOException {

        validarDados(
            nome,
            bi,
            cargo,
            salario,
            telefone,
            turno
        );

        String biNormalizado = normalizarBI(bi);
        String telefoneNormalizado = telefone.trim();

        if (biExiste(biNormalizado)) {
            throw new IllegalArgumentException(
                "Já existe um funcionário com este BI."
            );
        }

        if (telefoneExiste(telefoneNormalizado, -1)) {
            throw new IllegalArgumentException(
                "Já existe um funcionário com este telefone."
            );
        }

        if (proximoId <= 0
                || proximoId == Integer.MAX_VALUE) {

            throw new IllegalStateException(
                "Não existem mais identificadores disponíveis."
            );
        }

        String uuid = UUID.randomUUID().toString();

        Funcionario funcionario = new Funcionario(
            proximoId,
            uuid,
            nome.trim(),
            biNormalizado,
            cargo.trim(),
            salario,
            telefoneNormalizado,
            turno.trim()
        );

        int proximaSequencia = proximoId + 1;

        // Reservar o próximo ID antes de guardar o funcionário.
        guardarSequencia(proximaSequencia);

        // O ID fica consumido mesmo que a gravação seguinte falhe.
        proximoId = proximaSequencia;

        List<Funcionario> novosFuncionarios =
            new ArrayList<>(funcionarios);

        novosFuncionarios.add(funcionario);

        guardarFuncionarios(novosFuncionarios);

        funcionarios.add(funcionario);

        return funcionario;
    }

    // Actualizar funcionário
    public synchronized Funcionario atualizar(
            int id,
            String nome,
            String cargo,
            double salario,
            String telefone,
            String turno
    ) throws IOException {

        Funcionario funcionario = procurarPorId(id);

        if (funcionario == null) {
            return null;
        }

        validarDados(
            nome,
            funcionario.getBi(),
            cargo,
            salario,
            telefone,
            turno
        );

        String telefoneNormalizado = telefone.trim();

        if (telefoneExiste(telefoneNormalizado, id)) {
            throw new IllegalArgumentException(
                "Este telefone já pertence a outro funcionário."
            );
        }

        Funcionario atualizado = new Funcionario(
            funcionario.getId(),
            funcionario.getUuid(),
            nome.trim(),
            funcionario.getBi(),
            cargo.trim(),
            salario,
            telefoneNormalizado,
            turno.trim()
        );

        List<Funcionario> novosFuncionarios =
            new ArrayList<>(funcionarios);

        int indice = novosFuncionarios.indexOf(funcionario);

        novosFuncionarios.set(indice, atualizado);

        guardarFuncionarios(novosFuncionarios);

        funcionarios.set(indice, atualizado);

        return atualizado;
    }

    // Remover funcionário
    // A remoção coordenada é realizada pelo PresencaService.
    public synchronized boolean remover(int id)
            throws IOException {

        Funcionario funcionario = procurarPorId(id);

        if (funcionario == null) {
            return false;
        }

        List<Funcionario> novosFuncionarios =
            prepararRenumeracao(id);

        guardarRenumeracao(novosFuncionarios);
        aplicarRenumeracao(novosFuncionarios);

        return true;
    }

    // Preparar funcionários sem o registo eliminado.
    // O UUID permanece inalterado.
    synchronized List<Funcionario> prepararRenumeracao(int id) {

        List<Funcionario> novosFuncionarios =
            new ArrayList<>();

        int novoId = 1;
        boolean encontrado = false;

        for (Funcionario funcionario : funcionarios) {

            if (funcionario.getId() == id) {
                encontrado = true;
                continue;
            }

            novosFuncionarios.add(
                new Funcionario(
                    novoId++,
                    funcionario.getUuid(),
                    funcionario.getNome(),
                    funcionario.getBi(),
                    funcionario.getCargo(),
                    funcionario.getSalario(),
                    funcionario.getTelefone(),
                    funcionario.getTurno()
                )
            );
        }

        if (!encontrado) {
            return null;
        }

        return novosFuncionarios;
    }

    // Guardar funcionários renumerados e sequência.
    synchronized void guardarRenumeracao(
            List<Funcionario> novosFuncionarios
    ) throws IOException {

        int novaSequencia = novosFuncionarios.size() + 1;

        guardarFuncionarios(novosFuncionarios);
        guardarSequencia(novaSequencia);
    }

    // Actualizar estado em memória.
    synchronized void aplicarRenumeracao(
            List<Funcionario> novosFuncionarios
    ) {

        funcionarios.clear();
        funcionarios.addAll(novosFuncionarios);

        proximoId = novosFuncionarios.size() + 1;
    }

    // Validar os dados recebidos.
    private void validarDados(
            String nome,
            String bi,
            String cargo,
            double salario,
            String telefone,
            String turno
    ) {

        if (vazio(nome)
                || vazio(bi)
                || vazio(cargo)
                || vazio(telefone)
                || vazio(turno)) {

            throw new IllegalArgumentException(
                "Todos os campos são obrigatórios."
            );
        }

        if (!normalizarBI(bi).matches(REGEX_BI)) {
            throw new IllegalArgumentException(
                "BI inválido. Formato esperado: "
                + "9 dígitos, 2 letras e 3 dígitos."
            );
        }

        if (!telefone.trim().matches(REGEX_TELEFONE)) {
            throw new IllegalArgumentException(
                "Telefone inválido. Deve conter 9 dígitos "
                + "e começar por 2 ou 9."
            );
        }

        if (!Double.isFinite(salario) || salario <= 0) {
            throw new IllegalArgumentException(
                "O salário deve ser um valor positivo."
            );
        }
    }

    private boolean vazio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    private String normalizarBI(String bi) {
        return bi.trim().toUpperCase(Locale.ROOT);
    }

    private boolean biExiste(String bi) {

        return funcionarios.stream().anyMatch(
            f -> f.getBi().equalsIgnoreCase(bi.trim())
        );
    }

    private boolean telefoneExiste(
            String telefone,
            int idIgnorado
    ) {

        return funcionarios.stream().anyMatch(
            f -> f.getTelefone().equals(telefone.trim())
                && f.getId() != idIgnorado
        );
    }

    // Carregar e migrar os dados.
    private void carregarFuncionarios() throws IOException {

        Files.createDirectories(ficheiro.getParent());

        if (!Files.exists(ficheiro)) {

            if (Files.exists(ficheiroSequencia)) {
                throw new IOException(
                    "Existe uma sequência de funcionários, "
                    + "mas o ficheiro de funcionários não existe."
                );
            }

            guardarSequencia(1);
            return;
        }

        List<String> linhas = Files.readAllLines(
            ficheiro,
            StandardCharsets.UTF_8
        );

        List<Funcionario> carregados = new ArrayList<>();

        Set<Integer> ids = new HashSet<>();
        Set<String> uuids = new HashSet<>();
        Set<String> bis = new HashSet<>();
        Set<String> telefones = new HashSet<>();

        int maiorId = 0;
        boolean migracaoNecessaria = false;

        try {

            for (String linha : linhas) {

                if (linha.isBlank()) {
                    continue;
                }

                String[] campos = linha.split(";", -1);

                if (campos.length != 7
                        && campos.length != 8) {

                    throw new IOException(
                        "Registo inválido no ficheiro de funcionários."
                    );
                }

                int id = Integer.parseInt(campos[0]);

                if (id <= 0 || !ids.add(id)) {
                    throw new IOException(
                        "Foi encontrado um ID inválido ou duplicado."
                    );
                }

                String uuid;
                String nome;
                String bi;
                String cargo;
                double salario;
                String telefone;
                String turno;

                if (campos.length == 7) {

                    // Formato antigo:
                    // id;nome;bi;cargo;salario;telefone;turno

                    uuid = UUID.randomUUID().toString();

                    nome = descodificar(campos[1]);
                    bi = descodificar(campos[2]);
                    cargo = descodificar(campos[3]);
                    salario = Double.parseDouble(campos[4]);
                    telefone = descodificar(campos[5]);
                    turno = descodificar(campos[6]);

                    migracaoNecessaria = true;

                } else {

                    // Formato novo:
                    // id;uuid;nome;bi;cargo;salario;telefone;turno

                    uuid = UUID.fromString(campos[1]).toString();

                    nome = descodificar(campos[2]);
                    bi = descodificar(campos[3]);
                    cargo = descodificar(campos[4]);
                    salario = Double.parseDouble(campos[5]);
                    telefone = descodificar(campos[6]);
                    turno = descodificar(campos[7]);
                }

                if (!uuids.add(uuid)) {
                    throw new IOException(
                        "Existem funcionários com UUID duplicado."
                    );
                }

                validarDados(
                    nome,
                    bi,
                    cargo,
                    salario,
                    telefone,
                    turno
                );

                bi = normalizarBI(bi);
                telefone = telefone.trim();

                if (!bis.add(bi)) {
                    throw new IOException(
                        "Existem funcionários com BI duplicado."
                    );
                }

                if (!telefones.add(telefone)) {
                    throw new IOException(
                        "Existem funcionários com telefone duplicado."
                    );
                }

                carregados.add(
                    new Funcionario(
                        id,
                        uuid,
                        nome.trim(),
                        bi,
                        cargo.trim(),
                        salario,
                        telefone,
                        turno.trim()
                    )
                );

                maiorId = Math.max(maiorId, id);
            }

        } catch (IOException e) {

            throw e;

        } catch (RuntimeException e) {

            throw new IOException(
                "Não foi possível interpretar os dados "
                + "dos funcionários.",
                e
            );
        }

        carregados.sort(
            Comparator.comparingInt(Funcionario::getId)
        );

        if (maiorId == Integer.MAX_VALUE) {
            throw new IOException(
                "Não existem mais identificadores disponíveis."
            );
        }

        int sequenciaMinima = maiorId + 1;
        int sequenciaCarregada;

        if (Files.exists(ficheiroSequencia)) {

            List<String> sequencias = Files.readAllLines(
                ficheiroSequencia,
                StandardCharsets.UTF_8
            );

            if (sequencias.size() != 1) {
                throw new IOException(
                    "O ficheiro de sequência de funcionários é inválido."
                );
            }

            try {

                sequenciaCarregada = Integer.parseInt(
                    sequencias.get(0).trim()
                );

            } catch (NumberFormatException e) {

                throw new IOException(
                    "A sequência de funcionários contém "
                    + "um valor inválido.",
                    e
                );
            }

            if (sequenciaCarregada < sequenciaMinima
                    || sequenciaCarregada <= 0) {

                throw new IOException(
                    "A sequência de funcionários é inferior "
                    + "ao maior ID já registado."
                );
            }

        } else {

            sequenciaCarregada = sequenciaMinima;
        }

        /*
         * Só depois de validar todos os registos e a sequência
         * é que a migração é persistida.
         */
        if (migracaoNecessaria) {
            guardarFuncionarios(carregados);
        }

        if (!Files.exists(ficheiroSequencia)) {
            guardarSequencia(sequenciaCarregada);
        }

        funcionarios.clear();
        funcionarios.addAll(carregados);

        proximoId = sequenciaCarregada;
    }

    // Guardar dados dos funcionários.
    private void guardarFuncionarios(
            List<Funcionario> lista
    ) throws IOException {

        List<String> linhas = new ArrayList<>();

        for (Funcionario f : lista) {

            String linha =
                f.getId() + ";"
                + f.getUuid() + ";"
                + codificar(f.getNome()) + ";"
                + codificar(f.getBi()) + ";"
                + codificar(f.getCargo()) + ";"
                + f.getSalario() + ";"
                + codificar(f.getTelefone()) + ";"
                + codificar(f.getTurno());

            linhas.add(linha);
        }

        escreverAtomicamente(ficheiro, linhas);
    }

    // Guardar sequência de identificadores.
    private void guardarSequencia(int sequencia)
            throws IOException {

        if (sequencia <= 0) {
            throw new IllegalArgumentException(
                "A sequência de identificadores é inválida."
            );
        }

        escreverAtomicamente(
            ficheiroSequencia,
            List.of(String.valueOf(sequencia))
        );
    }

    // Escrita atómica de ficheiros.
    private void escreverAtomicamente(
            Path destino,
            List<String> linhas
    ) throws IOException {

        Files.createDirectories(destino.getParent());

        Path temporario = destino.resolveSibling(
            destino.getFileName() + ".tmp"
        );

        try {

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

        } finally {

            Files.deleteIfExists(temporario);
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

        byte[] bytes = Base64.getUrlDecoder().decode(valor);

        return new String(
            bytes,
            StandardCharsets.UTF_8
        );
    }
}
