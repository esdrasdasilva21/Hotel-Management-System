package backend.src.controllers;

import backend.src.services.AuthService;
import backend.src.services.ContaFuncionarioService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

public class AuthController {

    private static final int LIMITE_CORPO = 16 * 1024;

    private final AuthService authService;
    private final ContaFuncionarioService contaFuncionarioService;

    public AuthController(
            AuthService authService,
            ContaFuncionarioService contaFuncionarioService
    ) {
        this.authService = authService;
        this.contaFuncionarioService = contaFuncionarioService;
    }

    // =========================================================
    // LOGIN
    // POST /api/auth/login
    // =========================================================

    public void login(HttpExchange exchange) throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            Map<String, Object> dados = lerDados(exchange);

            String usuario = obterTexto(dados, "usuario");
            String senha = obterTexto(dados, "senha");

            if (usuario.isBlank() || senha.isEmpty()) {
                responder(exchange, 400, Map.of(
                    "message",
                    "Os campos utilizador e palavra-passe são obrigatórios."
                ));
                return;
            }

            String token = authService.autenticar(usuario, senha);

            if (token == null) {
                responder(exchange, 401, Map.of(
                    "message",
                    "Utilizador ou palavra-passe incorrectos."
                ));
                return;
            }

            Map<String, Object> resposta = new LinkedHashMap<>();

            resposta.put("token", token);
            resposta.put("usuario", authService.obterUsuario(token));
            resposta.put("perfil", authService.obterPerfil(token));

            responder(exchange, 200, resposta);

        } catch (CorpoExcessivoException e) {

            responderSeNecessario(exchange, 413,
                "O pedido excede o tamanho permitido.");

        } catch (IllegalArgumentException e) {

            responderSeNecessario(exchange, 400,
                "Pedido JSON inválido ou campos obrigatórios em falta.");

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação no login: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro interno no login: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(exchange, 500,
                "Erro interno do servidor.");

        } finally {
            exchange.close();
        }
    }

    // =========================================================
    // ACTIVAR CONTA DE FUNCIONÁRIO
    // POST /api/auth/ativar
    // =========================================================


    // =========================================================
    // TERMINAR SESSÃO
    // POST /api/auth/logout
    // =========================================================

    public void logout(HttpExchange exchange) throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
                responder(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            authService.terminarSessao(token);

            responder(exchange, 200, Map.of(
                "message", "Sessão terminada com sucesso."
            ));

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação no logout: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro interno no logout: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(
                exchange,
                500,
                "Erro interno do servidor."
            );

        } finally {
            exchange.close();
        }
    }


    public void ativar(HttpExchange exchange) throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            Map<String, Object> dados = lerDados(exchange);

            String codigo = obterTexto(dados, "codigo");
            String usuario = obterTexto(dados, "usuario");
            String senha = obterTexto(dados, "senha");

            if (codigo.isBlank()
                    || usuario.isBlank()
                    || senha.isEmpty()) {

                responder(exchange, 400, Map.of(
                    "message",
                    "Código, utilizador e palavra-passe são obrigatórios."
                ));
                return;
            }

            boolean ativada = contaFuncionarioService.ativarConta(
                codigo,
                usuario,
                senha
            );

            if (!ativada) {
                responder(exchange, 400, Map.of(
                    "message",
                    "Código inválido, expirado ou já utilizado, ou utilizador indisponível."
                ));
                return;
            }

            responder(exchange, 200, Map.of(
                "message",
                "Conta activada com sucesso. Já pode iniciar sessão."
            ));

        } catch (CorpoExcessivoException e) {

            responderSeNecessario(exchange, 413,
                "O pedido excede o tamanho permitido.");

        } catch (IllegalArgumentException e) {

            responderSeNecessario(exchange, 400,
                e.getMessage() == null
                    ? "Dados de activação inválidos."
                    : e.getMessage());

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação na activação: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro interno na activação: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(exchange, 500,
                "Erro interno do servidor.");

        } finally {
            exchange.close();
        }
    }

    // =========================================================
    // EMITIR CÓDIGO DE ACTIVAÇÃO
    // POST /api/auth/ativacoes
    // Exclusivo do administrador
    // =========================================================

    public void emitirAtivacao(HttpExchange exchange)
            throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
    responder(exchange, 401, Map.of(
        "message", "Sessão inválida ou expirada."
    ));
    return;
}

if (!authService.esAdministrador(token)) {
    responder(exchange, 403, Map.of(
        "message",
        "Apenas o administrador pode emitir códigos de activação."
    ));
    return;
}
            Map<String, Object> dados = lerDados(exchange);

            String uuidFuncionario =
                obterTexto(dados, "uuidFuncionario");

            if (uuidFuncionario.isBlank()) {
                responder(exchange, 400, Map.of(
                    "message",
                    "O UUID do funcionário é obrigatório."
                ));
                return;
            }

            String codigo =
                contaFuncionarioService.gerarCodigoAtivacao(
                    uuidFuncionario
                );

            Map<String, Object> resposta = new LinkedHashMap<>();

            resposta.put("message", "Código de activação gerado com sucesso.");
            resposta.put("codigo", codigo);
            resposta.put("validadeHoras", 24);

            responder(exchange, 200, resposta);

        } catch (CorpoExcessivoException e) {

            responderSeNecessario(exchange, 413,
                "O pedido excede o tamanho permitido.");
                } catch (IllegalStateException e) {

    responderSeNecessario(
        exchange,
        409,
        e.getMessage()
    );
        } catch (IllegalArgumentException e) {

            responderSeNecessario(exchange, 400,
                e.getMessage() == null
                    ? "Dados inválidos."
                    : e.getMessage());

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação na emissão de activação: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro interno na emissão de activação: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(exchange, 500,
                "Erro interno do servidor.");

        } finally {
            exchange.close();
        }
    }

    // =========================================================
    // LEITURA E VALIDAÇÃO DO JSON
    // =========================================================


    // =========================================================
    // ALTERAR CREDENCIAIS DO FUNCIONÁRIO
    // PUT /api/auth/credenciais
    // =========================================================

    // =========================================================
    // LISTAR CONTAS DOS FUNCIONÁRIOS
    // GET /api/auth/contas
    // Exclusivo do administrador
    // =========================================================

   // =========================================================
// LISTAR CONTAS DOS FUNCIONÁRIOS
// GET /api/auth/contas
// Exclusivo do administrador
// =========================================================

public void listarContas(HttpExchange exchange)
        throws IOException {

    try {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            responder(exchange, 405, Map.of(
                "message", "Método não permitido."
            ));
            return;
        }

        String token = obterToken(exchange);

        if (!authService.validarToken(token)) {
            responder(exchange, 401, Map.of(
                "message", "Sessão inválida ou expirada."
            ));
            return;
        }

        if (!authService.esAdministrador(token)) {
            responder(exchange, 403, Map.of(
                "message",
                "Apenas o administrador pode consultar as contas."
            ));
            return;
        }

        List<Map<String, Object>> contasJson =
            new ArrayList<>();

        for (ContaFuncionarioService.ContaResumo conta :
                contaFuncionarioService.listarContas()) {

            Map<String, Object> resumo =
                new LinkedHashMap<>();

            resumo.put("idFuncionario", conta.idFuncionario());
            resumo.put("uuidFuncionario", conta.uuidFuncionario());
            resumo.put("nomeFuncionario", conta.nomeFuncionario());
            resumo.put("usuario", conta.usuario());
            resumo.put("estado", conta.estado());

            contasJson.add(resumo);
        }

        responder(exchange, 200, Map.of(
            "contas", contasJson
        ));

    } catch (Exception e) {

        System.err.println(
            "Erro na listagem de contas: "
            + e.getClass().getSimpleName()
        );

        responderSeNecessario(
            exchange,
            500,
            "Erro interno do servidor."
        );

    } finally {
        exchange.close();
    }
}
    // =========================================================
    // DESACTIVAR CONTA DE FUNCIONÁRIO
    // POST /api/auth/contas/desativar
    // Exclusivo do administrador
    // =========================================================

    public void desativarConta(HttpExchange exchange)
            throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
                responder(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            if (!authService.esAdministrador(token)) {
                responder(exchange, 403, Map.of(
                    "message",
                    "Apenas o administrador pode desactivar contas."
                ));
                return;
            }

            Map<String, Object> dados = lerDados(exchange);

            String uuidFuncionario =
                obterTexto(dados, "uuidFuncionario");

            if (uuidFuncionario.isBlank()) {
                responder(exchange, 400, Map.of(
                    "message",
                    "O UUID do funcionário é obrigatório."
                ));
                return;
            }

            boolean desativada =
                contaFuncionarioService.desativarConta(uuidFuncionario);

            if (!desativada) {
                responder(exchange, 404, Map.of(
                    "message",
                    "Conta de funcionário não encontrada."
                ));
                return;
            }

            authService.terminarSessoesFuncionario(uuidFuncionario);

            responder(exchange, 200, Map.of(
                "message",
                "Conta desactivada com sucesso."
            ));

        } catch (CorpoExcessivoException e) {

            responderSeNecessario(
                exchange,
                413,
                "O pedido excede o tamanho permitido."
            );

        } catch (IllegalArgumentException e) {

            responderSeNecessario(
                exchange,
                400,
                e.getMessage() == null
                    ? "Dados inválidos."
                    : e.getMessage()
            );

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação na desactivação: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro na desactivação da conta: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(
                exchange,
                500,
                "Erro interno do servidor."
            );

        } finally {
            exchange.close();
        }
    }
    













    
    public void alterarCredenciais(HttpExchange exchange)
            throws IOException {

        try {

            if (!"PUT".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
                responder(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            if (!authService.esFuncionario(token)) {
                responder(exchange, 403, Map.of(
                    "message",
                    "Apenas funcionários podem alterar as credenciais desta conta."
                ));
                return;
            }

            String uuid =
                authService.obterUuidFuncionario(token);

            if (uuid == null || uuid.isBlank()) {
                responder(exchange, 403, Map.of(
                    "message",
                    "Não foi possível identificar a conta do funcionário."
                ));
                return;
            }

            Map<String, Object> dados = lerDados(exchange);

            String senhaAtual = obterTexto(dados, "senhaAtual");
            String novoUsuario = obterTexto(dados, "novoUsuario");
            String novaSenha = obterTexto(dados, "novaSenha");

            if (senhaAtual.isEmpty()
                    || novoUsuario.isBlank()
                    || novaSenha.isEmpty()) {

                responder(exchange, 400, Map.of(
                    "message",
                    "Todos os campos são obrigatórios."
                ));
                return;
            }

            boolean alterada =
                contaFuncionarioService.alterarCredenciais(
                    uuid,
                    senhaAtual,
                    novoUsuario,
                    novaSenha
                );

            if (!alterada) {
                responder(exchange, 400, Map.of(
                    "message",
                    "Não foi possível alterar as credenciais. Verifique a palavra-passe actual e a disponibilidade do utilizador."
                ));
                return;
            }

            /*
             * Invalidar todas as sessões anteriores
             * deste funcionário.
             */
            authService.terminarSessoesFuncionario(uuid);

            responder(exchange, 200, Map.of(
                "message",
                "Credenciais alteradas com sucesso. Inicie sessão novamente."
            ));

        } catch (CorpoExcessivoException e) {

            responderSeNecessario(
                exchange,
                413,
                "O pedido excede o tamanho permitido."
            );

        } catch (IllegalArgumentException e) {

            responderSeNecessario(
                exchange,
                400,
                e.getMessage() == null
                    ? "Dados de credenciais inválidos."
                    : e.getMessage()
            );

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação na alteração de credenciais: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (Exception e) {

            System.err.println(
                "Erro interno na alteração de credenciais: "
                + e.getClass().getSimpleName()
            );

            responderSeNecessario(
                exchange,
                500,
                "Erro interno do servidor."
            );

        } finally {
            exchange.close();
        }
    }


    private Map<String, Object> lerDados(HttpExchange exchange)
            throws IOException {

        String contentType = exchange.getRequestHeaders()
            .getFirst("Content-Type");

        if (contentType == null
                || !contentType.split(";")[0].trim()
                    .equalsIgnoreCase("application/json")) {

            throw new IllegalArgumentException(
                "O pedido deve utilizar application/json."
            );
        }

        String contentLength = exchange.getRequestHeaders()
            .getFirst("Content-Length");

        if (contentLength != null) {
            long tamanho = obterContentLength(contentLength);

            if (tamanho > LIMITE_CORPO) {
                throw new CorpoExcessivoException();
            }
        }

        byte[] corpoBytes = lerCorpoLimitado(
            exchange.getRequestBody()
        );

        if (corpoBytes.length == 0) {
            throw new IllegalArgumentException(
                "O corpo do pedido está vazio."
            );
        }

        String corpo = new String(
            corpoBytes,
            StandardCharsets.UTF_8
        );

        return JsonUtil.parseObject(corpo);
    }

    private String obterTexto(
            Map<String, Object> dados,
            String campo
    ) {

        Object valor = dados.get(campo);

        if (!(valor instanceof String)) {
            throw new IllegalArgumentException(
                "O campo " + campo + " é obrigatório e deve ser texto."
            );
        }

        return (String) valor;
    }

    private String obterToken(HttpExchange exchange) {

        String autorizacao = exchange.getRequestHeaders()
            .getFirst("Authorization");

        if (autorizacao == null
                || !autorizacao.startsWith("Bearer ")) {
            return null;
        }

        String token = autorizacao.substring(7).trim();

        return token.isEmpty() ? null : token;
    }

    private long obterContentLength(String valor) {

        try {
            long tamanho = Long.parseLong(valor);

            if (tamanho < 0) {
                throw new IllegalArgumentException(
                    "Content-Length inválido."
                );
            }

            return tamanho;

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                "Content-Length inválido."
            );
        }
    }

    private byte[] lerCorpoLimitado(InputStream input)
            throws IOException {

        byte[] buffer = new byte[LIMITE_CORPO + 1];

        int total = 0;
        int quantidade;

        while ((quantidade = input.read(
                buffer,
                total,
                buffer.length - total
        )) != -1) {

            total += quantidade;

            if (total > LIMITE_CORPO) {
                throw new CorpoExcessivoException();
            }
        }

        return Arrays.copyOf(buffer, total);
    }

    // =========================================================
    // RESPOSTAS HTTP
    // =========================================================

    private void responder(
            HttpExchange exchange,
            int status,
            Map<String, Object> dados
    ) throws IOException {

        byte[] resposta = JsonUtil.stringify(dados)
            .getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        exchange.getResponseHeaders().set(
            "Cache-Control",
            "no-store"
        );

        exchange.sendResponseHeaders(status, resposta.length);
        exchange.getResponseBody().write(resposta);
    }

    private void responderSeNecessario(
            HttpExchange exchange,
            int status,
            String mensagem
    ) throws IOException {

        if (exchange.getResponseCode() == -1) {
            responder(exchange, status, Map.of(
                "message", mensagem
            ));
        }
    }

    private static class CorpoExcessivoException
            extends IllegalArgumentException {

        private CorpoExcessivoException() {
            super("Corpo do pedido demasiado grande.");
        }
    }
}