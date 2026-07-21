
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

public class FuncionarioService {

    private final List<Funcionario> funcionarios = new ArrayList<>();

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
