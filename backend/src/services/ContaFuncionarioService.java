
package backend.src.services;

import backend.src.models.Funcionario;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ContaFuncionarioService {

    private static final long VALIDADE_CODIGO =
            24 * 60 * 60 * 1000L;

    private static final int ITERACOES_PBKDF2 = 310_000;

    private static final int TAMANHO_CHAVE = 256;

    private static final int TAMANHO_SALT = 16;

    private static final int TAMANHO_CODIGO = 32;

    private static final int LIMITE_TENTATIVAS = 5;

    private final FuncionarioService funcionarioService;

    private final Path ficheiroContas =
            Path.of("data", "contas-funcionarios.txt");

    private final Path ficheiroAtivacoes =
            Path.of("data", "ativacoes-funcionarios.txt");

    private final Map<String, Conta> contasPorUuid =
            new HashMap<>();

    private final Map<String, Ativacao> ativacoes =
            new HashMap<>();

    private final SecureRandom random = new SecureRandom();

    public ContaFuncionarioService(
            FuncionarioService funcionarioService
    ) throws IOException {

        if (funcionarioService == null) {
            throw new IllegalArgumentException(
                "O serviço de funcionários é obrigatório."
            );
        }

        this.funcionarioService = funcionarioService;

        carregarContas();
        carregarAtivacoes();
    }

    // =====================================================
    // GERAÇÃO DE CÓDIGO DE ACTIVAÇÃO
    // =====================================================

   
public synchronized String gerarCodigoAtivacao(
        String uuid
) throws IOException {

    validarFuncionario(uuid);

    Conta contaExistente = contasPorUuid.get(uuid);

    if (contaExistente != null && contaExistente.ativa) {
        throw new IllegalStateException(
            "Este funcionário já possui uma conta activa."
        );
    }

    byte[] bytes = new byte[TAMANHO_CODIGO];

    random.nextBytes(bytes);

    String codigo = Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(bytes);

    String hashCodigo = calcularHashCodigo(codigo);

    long expiracao = System.currentTimeMillis()
        + VALIDADE_CODIGO;

    Map<String, Ativacao> anterior =
        new HashMap<>(ativacoes);

    // Revogar códigos anteriores do mesmo funcionário.
    ativacoes.entrySet().removeIf(
        entrada -> entrada.getValue().uuid.equals(uuid)
    );

    ativacoes.put(
        hashCodigo,
        new Ativacao(uuid, expiracao)
    );

    try {
        guardarAtivacoes();
    } catch (IOException e) {
        ativacoes.clear();
        ativacoes.putAll(anterior);
        throw e;
    }

    // O código original só é devolvido nesta operação.
    return codigo;
}


    // =====================================================
    // ACTIVAÇÃO DE CONTA
    // =====================================================

    
public synchronized boolean ativarConta(
        String codigo,
        String usuario,
        String senha
) throws IOException {

    if (codigo == null
            || usuario == null
            || senha == null) {
        return false;
    }

    validarUsuario(usuario);
    validarSenha(senha);

    String hashCodigo;

    try {
        hashCodigo = calcularHashCodigo(codigo);
    } catch (IllegalArgumentException e) {
        return false;
    }

    Ativacao ativacao = ativacoes.get(hashCodigo);

    if (ativacao == null) {
        return false;
    }

    if (System.currentTimeMillis() >= ativacao.expiracao) {

        ativacoes.remove(hashCodigo);
        guardarAtivacoes();

        return false;
    }

    String uuid = ativacao.uuid;

    if (funcionarioService.procurarPorUuid(uuid) == null) {
        return false;
    }

    Conta contaExistente = contasPorUuid.get(uuid);

    // Não permitir activar novamente uma conta já activa.
    // Uma conta inactiva pode ser reactivada.
    if ((contaExistente != null && contaExistente.ativa)
            || usuarioExiste(usuario, uuid)) {
        return false;
    }

    String salt = gerarSalt();

    String hashSenha = gerarHashSenha(senha, salt);

    Conta novaConta = new Conta(
        uuid,
        usuario.trim(),
        ITERACOES_PBKDF2,
        salt,
        hashSenha,
        true
    );

    Map<String, Conta> contasAnteriores =
        new HashMap<>(contasPorUuid);

    Map<String, Ativacao> ativacoesAnteriores =
        new HashMap<>(ativacoes);

    contasPorUuid.put(uuid, novaConta);
    ativacoes.remove(hashCodigo);

    try {

        guardarContas();
        guardarAtivacoes();

    } catch (IOException e) {

        contasPorUuid.clear();
        contasPorUuid.putAll(contasAnteriores);

        ativacoes.clear();
        ativacoes.putAll(ativacoesAnteriores);

        try {
            guardarContas();
            guardarAtivacoes();
        } catch (IOException erroRestauro) {
            e.addSuppressed(erroRestauro);
        }

        throw e;
    }

    return true;
}


    // =====================================================
    // AUTENTICAÇÃO DE FUNCIONÁRIO
    // =====================================================

    public synchronized ContaAutenticada autenticar(
            String usuario,
            String senha
    ) {

        if (usuario == null || senha == null) {
            return null;
        }

        String normalizado = normalizarUsuario(usuario);

        Conta conta = procurarPorUsuario(normalizado);

        if (conta == null || !conta.ativa) {
            return null;
        }

        if (funcionarioService.procurarPorUuid(
                conta.uuid
        ) == null) {
            return null;
        }

        String hashCalculado = gerarHashSenha(
            senha,
            conta.salt,
            conta.iteracoes
        );

        if (hashCalculado == null) {
            return null;
        }

        byte[] esperado = descodificarBase64(conta.hashSenha);
        byte[] recebido = descodificarBase64(hashCalculado);

        if (!MessageDigest.isEqual(esperado, recebido)) {
            return null;
        }

        return new ContaAutenticada(
            conta.uuid,
            conta.usuario
        );
    }

    // =====================================================
    // ALTERAÇÃO DE CREDENCIAIS
    // =====================================================

    public synchronized boolean alterarCredenciais(
            String uuid,
            String senhaAtual,
            String novoUsuario,
            String novaSenha
    ) throws IOException {

        if (uuid == null
                || senhaAtual == null
                || novoUsuario == null
                || novaSenha == null) {
            return false;
        }

        Conta conta = contasPorUuid.get(uuid);

        if (conta == null || !conta.ativa) {
            return false;
        }

        validarUsuario(novoUsuario);
        validarSenha(novaSenha);

        if (usuarioExiste(novoUsuario, uuid)) {
            return false;
        }

        String hashAtual = gerarHashSenha(
            senhaAtual,
            conta.salt,
            conta.iteracoes
        );

        if (hashAtual == null
                || !MessageDigest.isEqual(
                    descodificarBase64(conta.hashSenha),
                    descodificarBase64(hashAtual)
                )) {
            return false;
        }

        String novoSalt = gerarSalt();

        String novoHash = gerarHashSenha(
            novaSenha,
            novoSalt
        );

        Conta contaAtualizada = new Conta(
            uuid,
            novoUsuario.trim(),
            ITERACOES_PBKDF2,
            novoSalt,
            novoHash,
            true
        );

        contasPorUuid.put(uuid, contaAtualizada);

        try {
            guardarContas();
        } catch (IOException e) {
            contasPorUuid.put(uuid, conta);
            throw e;
        }

        return true;
    }

    // =====================================================
    // DESACTIVAÇÃO DE CONTA
    // =====================================================

    public synchronized boolean desativarConta(
            String uuid
    ) throws IOException {

        if (uuid == null) {
            return false;
        }

        Conta conta = contasPorUuid.get(uuid);

        if (conta == null) {
            return false;
        }

        Conta contaAnterior = conta;

        Map<String, Ativacao> ativacoesAnteriores =
            new HashMap<>(ativacoes);

        Conta contaDesativada = new Conta(
            conta.uuid,
            conta.usuario,
            conta.iteracoes,
            conta.salt,
            conta.hashSenha,
            false
        );

        contasPorUuid.put(uuid, contaDesativada);

        ativacoes.entrySet().removeIf(
            entrada -> entrada.getValue().uuid.equals(uuid)
        );

        try {

            guardarContas();
            guardarAtivacoes();

        } catch (IOException e) {

            contasPorUuid.put(uuid, contaAnterior);

            ativacoes.clear();
            ativacoes.putAll(ativacoesAnteriores);

            try {
                guardarContas();
                guardarAtivacoes();
            } catch (IOException erroRestauro) {
                e.addSuppressed(erroRestauro);
            }

            throw e;
        }

        return true;
    }

    // =====================================================
    // REMOÇÃO DEFINITIVA DA CONTA
    // =====================================================

    @FunctionalInterface
    public interface OperacaoRemocaoFuncionario {
        boolean executar() throws IOException;
    }

    public synchronized boolean removerContaDefinitivamente(
            String uuid,
            OperacaoRemocaoFuncionario operacao
    ) throws IOException {

        if (uuid == null || uuid.isBlank()) {
            throw new IllegalArgumentException(
                "O UUID do funcionário é obrigatório."
            );
        }

        if (operacao == null) {
            throw new IllegalArgumentException(
                "A operação de remoção é obrigatória."
            );
        }

        Conta contaAnterior = contasPorUuid.remove(uuid);

        Map<String, Ativacao> ativacoesAnteriores =
            new HashMap<>(ativacoes);

        // Eliminar todos os códigos associados ao UUID.
        ativacoes.entrySet().removeIf(
            entrada -> entrada.getValue().uuid.equals(uuid)
        );

        try {

            // Persistir a remoção da conta e das activações.
            guardarContas();
            guardarAtivacoes();

            // Executar a remoção do funcionário e do histórico.
            boolean removido = operacao.executar();

            if (!removido) {
                restaurarContaEAktivacoes(
                    uuid,
                    contaAnterior,
                    ativacoesAnteriores
                );

                return false;
            }

            return true;

        } catch (IOException | RuntimeException erro) {

            try {

                restaurarContaEAktivacoes(
                    uuid,
                    contaAnterior,
                    ativacoesAnteriores
                );

            } catch (IOException erroRestauro) {

                erro.addSuppressed(erroRestauro);

                throw new IllegalStateException(
                    "A remoção falhou e não foi possível restaurar "
                    + "todos os dados da conta. Verifique os ficheiros.",
                    erro
                );
            }

            if (erro instanceof IOException erroIO) {
                throw erroIO;
            }

            throw (RuntimeException) erro;
        }
    }

    private void restaurarContaEAktivacoes(
            String uuid,
            Conta contaAnterior,
            Map<String, Ativacao> ativacoesAnteriores
    ) throws IOException {

        // Restaurar a conta anterior, se existia.
        if (contaAnterior != null) {
            contasPorUuid.put(uuid, contaAnterior);
        } else {
            contasPorUuid.remove(uuid);
        }

        // Restaurar todas as activações anteriores.
        ativacoes.clear();
        ativacoes.putAll(ativacoesAnteriores);

        guardarContas();
        guardarAtivacoes();
    }


    // =====================================================
    // CONSULTAS
    // =====================================================

    public synchronized boolean temContaAtiva(String uuid) {

        Conta conta = contasPorUuid.get(uuid);

        return conta != null && conta.ativa;
    }

  
public synchronized List<ContaResumo> listarContas() {

    List<ContaResumo> resultado = new ArrayList<>();

    long agora = System.currentTimeMillis();

    for (Funcionario funcionario : funcionarioService.listar()) {

        String uuid = funcionario.getUuid();

        Conta conta = contasPorUuid.get(uuid);

        boolean ativacaoPendente = ativacoes.values().stream()
            .anyMatch(ativacao ->
                ativacao.uuid.equals(uuid)
                && ativacao.expiracao > agora
            );

        String estado;
        String usuario = "";

        if (conta != null) {
            usuario = conta.usuario;
        }

        if (conta != null && conta.ativa) {
            estado = "ACTIVA";
        } else if (ativacaoPendente) {
            estado = "PENDENTE";
        } else if (conta != null) {
            estado = "INACTIVA";
        } else {
            estado = "SEM_CONTA";
        }

        resultado.add(
            new ContaResumo(
                funcionario.getId(),
                uuid,
                funcionario.getNome(),
                usuario,
                estado
            )
        );
    }

    return resultado;
}


    // =====================================================
    // VALIDAÇÕES
    // =====================================================

    private void validarFuncionario(String uuid) {

        if (uuid == null || uuid.isBlank()) {
            throw new IllegalArgumentException(
                "O UUID do funcionário é obrigatório."
            );
        }

        Funcionario funcionario =
            funcionarioService.procurarPorUuid(uuid);

        if (funcionario == null) {
            throw new IllegalArgumentException(
                "Funcionário não encontrado."
            );
        }
    }

    private void validarUsuario(String usuario) {

        String valor = usuario.trim();

        if (!valor.matches(
                "^[a-zA-Z0-9._-]{3,40}$"
        )) {
            throw new IllegalArgumentException(
                "O utilizador deve conter entre 3 e 40 caracteres "
                + "alfanuméricos, pontos, hífenes ou underscores."
            );
        }
    }

    private void validarSenha(String senha) {

        if (senha.length() < 12 || senha.length() > 128) {
            throw new IllegalArgumentException(
                "A palavra-passe deve conter entre 12 e 128 caracteres."
            );
        }
    }

    
private boolean usuarioExiste(
        String usuario,
        String uuidIgnorado
) {

    String normalizado = normalizarUsuario(usuario);

    return contasPorUuid.values().stream()
        .anyMatch(conta ->
            !conta.uuid.equals(uuidIgnorado)
            && normalizarUsuario(conta.usuario)
                .equals(normalizado)
        );
}


    private String normalizarUsuario(String usuario) {

        return usuario.trim().toLowerCase(Locale.ROOT);
    }

    private Conta procurarPorUsuario(String usuario) {

        return contasPorUuid.values().stream()
            .filter(conta ->
                normalizarUsuario(conta.usuario).equals(usuario)
            )
            .findFirst()
            .orElse(null);
    }

    // =====================================================
    // HASH DE PALAVRAS-PASSE
    // =====================================================

    private String gerarSalt() {

        byte[] salt = new byte[TAMANHO_SALT];

        random.nextBytes(salt);

        return Base64.getEncoder().encodeToString(salt);
    }

    private String gerarHashSenha(
            String senha,
            String salt
    ) {

        return gerarHashSenha(
            senha,
            salt,
            ITERACOES_PBKDF2
        );
    }

    private String gerarHashSenha(
            String senha,
            String salt,
            int iteracoes
    ) {

        PBEKeySpec especificacao = new PBEKeySpec(
            senha.toCharArray(),
            descodificarBase64(salt),
            iteracoes,
            TAMANHO_CHAVE
        );

        try {

            SecretKeyFactory fabrica =
                SecretKeyFactory.getInstance(
                    "PBKDF2WithHmacSHA256"
                );

            byte[] hash = fabrica
                .generateSecret(especificacao)
                .getEncoded();

            return Base64.getEncoder()
                .encodeToString(hash);

        } catch (Exception e) {

            throw new IllegalStateException(
                "Não foi possível processar a palavra-passe.",
                e
            );

        } finally {
            especificacao.clearPassword();
        }
    }

    // =====================================================
    // HASH DOS CÓDIGOS DE ACTIVAÇÃO
    // =====================================================

    private String calcularHashCodigo(String codigo) {

        try {

            byte[] bytes = Base64.getUrlDecoder()
                .decode(codigo);

            if (bytes.length != TAMANHO_CODIGO) {
                throw new IllegalArgumentException(
                    "Código de activação inválido."
                );
            }

            MessageDigest digest =
                MessageDigest.getInstance("SHA-256");

            return Base64.getEncoder()
                .encodeToString(digest.digest(bytes));

        } catch (IllegalArgumentException e) {

            throw e;

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                "SHA-256 não está disponível.",
                e
            );
        }
    }

    private byte[] descodificarBase64(String valor) {

        return Base64.getDecoder().decode(valor);
    }

    // =====================================================
    // CARREGAMENTO DAS CONTAS
    // =====================================================

    private void carregarContas() throws IOException {

        if (!Files.exists(ficheiroContas)) {
            return;
        }

        List<String> linhas = Files.readAllLines(
            ficheiroContas,
            StandardCharsets.UTF_8
        );

        Map<String, Conta> carregadas = new HashMap<>();
        Set<String> utilizadores = new HashSet<>();

        for (String linha : linhas) {

            if (linha.isBlank()) {
                continue;
            }

            String[] campos = linha.split(";", -1);

            if (campos.length != 6) {
                throw new IOException(
                    "Registo inválido no ficheiro de contas."
                );
            }

            try {

                String uuid = campos[0];
                String usuario = descodificarTexto(campos[1]);

                int iteracoes = Integer.parseInt(campos[2]);

                String salt = campos[3];
                String hash = campos[4];

                boolean ativa = Boolean.parseBoolean(campos[5]);

                                if (uuid.isBlank()
                        || usuario.isBlank()
                        || iteracoes < 100_000
                        || (!campos[5].equals("true")
                            && !campos[5].equals("false"))) {
                    throw new IllegalArgumentException();
                        }

                if (!campos[5].equals("true")
                        && !campos[5].equals("false")) {
                    throw new IllegalArgumentException();
                }

                if (descodificarBase64(salt).length < 16
                        || descodificarBase64(hash).length != 32) {
                    throw new IllegalArgumentException();
                }

                if (carregadas.containsKey(uuid)
                        || !utilizadores.add(
                            normalizarUsuario(usuario)
                        )) {
                    throw new IllegalArgumentException();
                }

                carregadas.put(
                    uuid,
                    new Conta(
                        uuid,
                        usuario,
                        iteracoes,
                        salt,
                        hash,
                        ativa
                    )
                );

            } catch (RuntimeException e) {

                throw new IOException(
                    "O ficheiro de contas contém dados inválidos.",
                    e
                );
            }
        }

        contasPorUuid.putAll(carregadas);
    }

    // =====================================================
    // CARREGAMENTO DAS ACTIVAÇÕES
    // =====================================================

    private void carregarAtivacoes() throws IOException {

        if (!Files.exists(ficheiroAtivacoes)) {
            return;
        }

        List<String> linhas = Files.readAllLines(
            ficheiroAtivacoes,
            StandardCharsets.UTF_8
        );

        Map<String, Ativacao> carregadas = new HashMap<>();

        for (String linha : linhas) {

            if (linha.isBlank()) {
                continue;
            }

            String[] campos = linha.split(";", -1);

            if (campos.length != 3) {
                throw new IOException(
                    "Registo inválido no ficheiro de activações."
                );
            }

            try {

                String hash = campos[0];
                String uuid = campos[1];
                long expiracao = Long.parseLong(campos[2]);

                if (descodificarBase64(hash).length != 32
                        || uuid.isBlank()
                        || expiracao <= 0
                        || carregadas.containsKey(hash)) {
                    throw new IllegalArgumentException();
                }

                carregadas.put(
                    hash,
                    new Ativacao(uuid, expiracao)
                );

            } catch (RuntimeException e) {

                throw new IOException(
                    "O ficheiro de activações contém dados inválidos.",
                    e
                );
            }
        }

        ativacoes.putAll(carregadas);
    }

    // =====================================================
    // PERSISTÊNCIA DAS CONTAS
    // =====================================================

    private void guardarContas() throws IOException {

        List<String> linhas = new ArrayList<>();

        for (Conta conta : contasPorUuid.values()) {

            linhas.add(
                conta.uuid + ";"
                + codificarTexto(conta.usuario) + ";"
                + conta.iteracoes + ";"
                + conta.salt + ";"
                + conta.hashSenha + ";"
                + conta.ativa
            );
        }

        escreverAtomicamente(ficheiroContas, linhas);
    }

    // =====================================================
    // PERSISTÊNCIA DAS ACTIVAÇÕES
    // =====================================================

    private void guardarAtivacoes() throws IOException {

        List<String> linhas = new ArrayList<>();

        for (Map.Entry<String, Ativacao> entrada
                : ativacoes.entrySet()) {

            Ativacao ativacao = entrada.getValue();

            linhas.add(
                entrada.getKey() + ";"
                + ativacao.uuid + ";"
                + ativacao.expiracao
            );
        }

        escreverAtomicamente(ficheiroAtivacoes, linhas);
    }

    // =====================================================
    // ESCRITA ATÓMICA
    // =====================================================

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

    // =====================================================
    // CODIFICAÇÃO DE TEXTO
    // =====================================================

    private String codificarTexto(String valor) {

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                valor.getBytes(StandardCharsets.UTF_8)
            );
    }

    private String descodificarTexto(String valor) {

        return new String(
            Base64.getUrlDecoder().decode(valor),
            StandardCharsets.UTF_8
        );
    }

    // =====================================================
    // ESTRUTURAS INTERNAS
    // =====================================================

    private static class Conta {

        private final String uuid;
        private final String usuario;
        private final int iteracoes;
        private final String salt;
        private final String hashSenha;
        private final boolean ativa;

        private Conta(
                String uuid,
                String usuario,
                int iteracoes,
                String salt,
                String hashSenha,
                boolean ativa
        ) {

            this.uuid = uuid;
            this.usuario = usuario;
            this.iteracoes = iteracoes;
            this.salt = salt;
            this.hashSenha = hashSenha;
            this.ativa = ativa;
        }
    }

    private static class Ativacao {

        private final String uuid;
        private final long expiracao;

        private Ativacao(
                String uuid,
                long expiracao
        ) {

            this.uuid = uuid;
            this.expiracao = expiracao;
        }
    }

   public record ContaAutenticada(
        String uuid,
        String usuario
) {}

public record ContaResumo(
        int idFuncionario,
        String uuidFuncionario,
        String nomeFuncionario,
        String usuario,
        String estado
) { }
}