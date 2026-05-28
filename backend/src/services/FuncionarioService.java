package backend.src.services;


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
import java.util.List;

public class FuncionarioService {

    private final List<Funcionario> funcionarios = new ArrayList<>();

    private final Path ficheiro = Path.of("data", "funcionarios.txt");

    private int proximoId = 1;

    private static final String REGEX_BI = "^[0-9]{9}[A-Z]{2}[0-9]{3}$";
    private static final String REGEX_TELEFONE = "^[29][0-9]{8}$";

    public FuncionarioService() throws IOException {
        carregarFuncionarios();
    }

    // Listar funcionários
    public synchronized List<Funcionario> listar() {
        return List.copyOf(funcionarios);
    }

    // Procurar funcionário pelo ID
    public synchronized Funcionario procurarPorId(int id) {
        return funcionarios.stream()
            .filter(f -> f.getId() == id)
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

        validarDados(nome, bi, cargo, salario, telefone, turno);

        if (biExiste(bi)) {
            throw new IllegalArgumentException(
                "Já existe um funcionário com este BI."
            );
        }

        if (telefoneExiste(telefone, -1)) {
            throw new IllegalArgumentException(
                "Já existe um funcionário com este telefone."
            );
        }

        Funcionario funcionario = new Funcionario(
            proximoId,
            nome.trim(),
            bi.trim().toUpperCase(),
            cargo.trim(),
            salario,
            telefone.trim(),
            turno.trim()
        );

        funcionarios.add(funcionario);
        proximoId++;

        guardarFuncionarios();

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

        if (telefoneExiste(telefone, id)) {
            throw new IllegalArgumentException(
                "Este telefone já pertence a outro funcionário."
            );
        }

        funcionario.setNome(nome.trim());
        funcionario.setCargo(cargo.trim());
        funcionario.setSalario(salario);
        funcionario.setTelefone(telefone.trim());
        funcionario.setTurno(turno.trim());

        guardarFuncionarios();

        return funcionario;
    }

    // Remover funcionário
    public synchronized boolean remover(int id) throws IOException {

        Funcionario funcionario = procurarPorId(id);

        if (funcionario == null) {
            return false;
        }

        funcionarios.remove(funcionario);

        guardarFuncionarios();

        return true;
    }

    // Validar os dados recebidos
    private void validarDados(
            String nome,
            String bi,
            String cargo,
            double salario,
            String telefone,
            String turno
    ) {

        if (vazio(nome) || vazio(bi) || vazio(cargo)
                || vazio(telefone) || vazio(turno)) {
            throw new IllegalArgumentException(
                "Todos os campos são obrigatórios."
            );
        }

        if (!bi.trim().matches(REGEX_BI)) {
            throw new IllegalArgumentException(
                "BI inválido. Formato esperado: 9 dígitos, 2 letras e 3 dígitos."
            );
        }

        if (!telefone.trim().matches(REGEX_TELEFONE)) {
            throw new IllegalArgumentException(
                "Telefone inválido. Deve conter 9 dígitos e começar por 2 ou 9."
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

    private boolean biExiste(String bi) {
        return funcionarios.stream().anyMatch(
            f -> f.getBi().equalsIgnoreCase(bi.trim())
        );
    }

    private boolean telefoneExiste(String telefone, int idIgnorado) {
        return funcionarios.stream().anyMatch(
            f -> f.getTelefone().equals(telefone.trim())
                && f.getId() != idIgnorado
        );
    }

    // Carregar dados do ficheiro
    private void carregarFuncionarios() throws IOException {

        Files.createDirectories(ficheiro.getParent());

        if (!Files.exists(ficheiro)) {
            return;
        }

        List<String> linhas = Files.readAllLines(
            ficheiro,
            StandardCharsets.UTF_8
        );

        int maiorId = 0;

        try {
            for (String linha : linhas) {

                if (linha.isBlank()) {
                    continue;
                }

                String[] campos = linha.split(";", -1);

                if (campos.length != 7) {
                    throw new IOException(
                        "Registo inválido no ficheiro de funcionários."
                    );
                }

                int id = Integer.parseInt(campos[0]);

                String nome = descodificar(campos[1]);
                String bi = descodificar(campos[2]);
                String cargo = descodificar(campos[3]);
                double salario = Double.parseDouble(campos[4]);
                String telefone = descodificar(campos[5]);
                String turno = descodificar(campos[6]);

                funcionarios.add(new Funcionario(
                    id, nome, bi, cargo, salario, telefone, turno
                ));

                if (id > maiorId) {
                    maiorId = id;
                }
            }

        } catch (RuntimeException e) {
            throw new IOException(
                "Não foi possível interpretar os dados dos funcionários.",
                e
            );
        }

        funcionarios.sort(Comparator.comparingInt(Funcionario::getId));
        proximoId = maiorId + 1;
    }

    // Guardar dados no ficheiro
    private void guardarFuncionarios() throws IOException {

        Files.createDirectories(ficheiro.getParent());

        List<String> linhas = new ArrayList<>();

        for (Funcionario f : funcionarios) {

            String linha = f.getId() + ";"
                + codificar(f.getNome()) + ";"
                + codificar(f.getBi()) + ";"
                + codificar(f.getCargo()) + ";"
                + f.getSalario() + ";"
                + codificar(f.getTelefone()) + ";"
                + codificar(f.getTurno());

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
    }

    private String codificar(String valor) {
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(valor.getBytes(StandardCharsets.UTF_8));
    }

    private String descodificar(String valor) {
        byte[] bytes = Base64.getUrlDecoder().decode(valor);

        return new String(bytes, StandardCharsets.UTF_8);
    }
}
