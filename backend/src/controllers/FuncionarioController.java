package backend.src.controllers;

import backend.src.models.Funcionario;
import backend.src.services.AuthService;
import backend.src.services.FuncionarioService;
import backend.src.services.PresencaService;
import backend.src.utils.JsonUtil;
import backend.src.services.ContaFuncionarioService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FuncionarioController {

    private static final int LIMITE_CORPO = 65536;

    private final FuncionarioService funcionarioService;
    private final PresencaService presencaService;
    private final AuthService authService;
    private final ContaFuncionarioService contaFuncionarioService;

    public FuncionarioController(
        FuncionarioService funcionarioService,
        PresencaService presencaService,
        AuthService authService,
        ContaFuncionarioService contaFuncionarioService
) {
    this.funcionarioService = funcionarioService;
    this.presencaService = presencaService;
    this.authService = authService;
    this.contaFuncionarioService = contaFuncionarioService;
}

    // =========================================================
    // TRATAMENTO DOS PEDIDOS
    // =========================================================

    public void tratarPedido(HttpExchange exchange)
            throws IOException {

        try {

            String metodo = exchange.getRequestMethod();
            String caminho = exchange.getRequestURI().getPath();

            String token = obterToken(exchange);

            // Validar sessão.
            if (!authService.validarToken(token)) {

                responder(exchange, 401, Map.of(
                    "message",
                    "Sessão inválida ou expirada."
                ));

                return;
            }

            // =================================================
            // PERFIL DO PRÓPRIO FUNCIONÁRIO
            // GET /api/funcionarios/me
            // =================================================

            if ("/api/funcionarios/me".equals(caminho)) {

                if (!"GET".equalsIgnoreCase(metodo)) {

                    responder(exchange, 405, Map.of(
                        "message",
                        "Método não permitido."
                    ));

                    return;
                }

                consultarMeuPerfil(exchange, token);
                return;
            }

            // =================================================
            // OPERAÇÕES ADMINISTRATIVAS
            // =================================================

            if (!authService.esAdministrador(token)) {

                responder(exchange, 403, Map.of(
                    "message",
                    "Não tem permissões para gerir funcionários."
                ));

                return;
            }

            if ("/api/funcionarios".equals(caminho)
                    && "GET".equalsIgnoreCase(metodo)) {

                listar(exchange);
                return;
            }

            if ("/api/funcionarios".equals(caminho)
                    && "POST".equalsIgnoreCase(metodo)) {

                cadastrar(exchange);
                return;
            }

            String prefixo = "/api/funcionarios/";

            if (caminho.startsWith(prefixo)) {

                String identificador =
                    caminho.substring(prefixo.length());

                int id;

                try {

                    if (!identificador.matches("[0-9]+")) {
                        throw new NumberFormatException();
                    }

                    id = Integer.parseInt(identificador);

                    if (id <= 0) {
                        throw new NumberFormatException();
                    }

                } catch (NumberFormatException e) {

                    responder(exchange, 400, Map.of(
                        "message",
                        "Identificador de funcionário inválido."
                    ));

                    return;
                }

                if ("PUT".equalsIgnoreCase(metodo)) {

                    atualizar(exchange, id);
                    return;
                }

                if ("DELETE".equalsIgnoreCase(metodo)) {

                    remover(exchange, id);
                    return;
                }
            }

            int status =
                caminho.equals("/api/funcionarios")
                || caminho.startsWith("/api/funcionarios/")
                    ? 405
                    : 404;

            responder(exchange, status, Map.of(
                "message",
                status == 405
                    ? "Método não permitido."
                    : "Endpoint não encontrado."
            ));

        } catch (UnsupportedMediaTypeException e) {

            responder(exchange, 415, Map.of(
                "message",
                "O pedido deve utilizar application/json."
            ));

        } catch (CorpoExcessivoException e) {

            responder(exchange, 413, Map.of(
                "message",
                "O corpo do pedido é demasiado grande."
            ));

        } catch (IllegalArgumentException e) {

            responder(exchange, 400, Map.of(
                "message",
                e.getMessage() == null
                    ? "Pedido inválido."
                    : e.getMessage()
            ));

        } catch (IOException e) {

            System.err.println(
                "Erro ao processar funcionários: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (IllegalStateException e) {

            System.err.println(
                "Erro no serviço de funcionários: "
                + e.getClass().getSimpleName()
            );

            responder(exchange, 500, Map.of(
                "message",
                "Não foi possível concluir a operação sobre os funcionários."
            ));

        } catch (RuntimeException e) {

            System.err.println(
                "Erro interno nos funcionários: "
                + e.getClass().getSimpleName()
            );

            responder(exchange, 500, Map.of(
                "message",
                "Erro interno ao processar o pedido."
            ));

        } finally {
            exchange.close();
        }
    }

    // =========================================================
    // CONSULTAR O PRÓPRIO PERFIL
    // =========================================================

    private void consultarMeuPerfil(
            HttpExchange exchange,
            String token
    ) throws IOException {

        String uuid = authService.obterUuidFuncionario(token);

        if (uuid == null || uuid.isBlank()) {

            responder(exchange, 403, Map.of(
                "message",
                "Esta operação está disponível apenas para funcionários."
            ));

            return;
        }

        Funcionario funcionario =
            funcionarioService.procurarPorUuid(uuid);

        if (funcionario == null) {

            responder(exchange, 404, Map.of(
                "message",
                "O seu registo de funcionário não foi encontrado."
            ));

            return;
        }

        responder(exchange, 200, converterFuncionario(funcionario));
    }

    // =========================================================
    // LISTAR FUNCIONÁRIOS
    // EXCLUSIVO DO ADMINISTRADOR
    // =========================================================

    private void listar(HttpExchange exchange)
            throws IOException {

        List<Map<String, Object>> resposta = new ArrayList<>();

        for (Funcionario f : funcionarioService.listar()) {
            resposta.add(converterFuncionario(f));
        }

        responder(exchange, 200, resposta);
    }

    // =========================================================
    // CADASTRAR FUNCIONÁRIO
    // EXCLUSIVO DO ADMINISTRADOR
    // =========================================================

    private void cadastrar(HttpExchange exchange)
            throws IOException {

        validarContentType(exchange);

        Map<String, Object> dados = lerCorpo(exchange);

        String nome = obterTexto(dados, "nome");
        String bi = obterTexto(dados, "bi");
        String cargo = obterTexto(dados, "cargo");
        double salario = obterNumero(dados, "salario");
        String telefone = obterTexto(dados, "telefone");
        String turno = obterTexto(dados, "turno");

        Funcionario funcionario = funcionarioService.cadastrar(
            nome,
            bi,
            cargo,
            salario,
            telefone,
            turno
        );

        responder(exchange, 201, Map.of(
            "message",
            "Funcionário cadastrado com sucesso.",
            "funcionario",
            converterFuncionario(funcionario)
        ));
    }

    // =========================================================
    // ACTUALIZAR FUNCIONÁRIO
    // EXCLUSIVO DO ADMINISTRADOR
    // =========================================================

    private void atualizar(
            HttpExchange exchange,
            int id
    ) throws IOException {

        validarContentType(exchange);

        Map<String, Object> dados = lerCorpo(exchange);

        String nome = obterTexto(dados, "nome");
        String cargo = obterTexto(dados, "cargo");
        double salario = obterNumero(dados, "salario");
        String telefone = obterTexto(dados, "telefone");
        String turno = obterTexto(dados, "turno");

        Funcionario funcionario = funcionarioService.atualizar(
            id,
            nome,
            cargo,
            salario,
            telefone,
            turno
        );

        if (funcionario == null) {

            responder(exchange, 404, Map.of(
                "message",
                "Funcionário não encontrado."
            ));

            return;
        }

        responder(exchange, 200, Map.of(
            "message",
            "Funcionário actualizado com sucesso.",
            "funcionario",
            converterFuncionario(funcionario)
        ));
    }

    // =========================================================
    // REMOVER FUNCIONÁRIO
    // EXCLUSIVO DO ADMINISTRADOR
    // =========================================================

private void remover(
        HttpExchange exchange,
        int id
) throws IOException {

    // Obter o funcionário antes da remoção.
    Funcionario funcionario = null;

    for (Funcionario f : funcionarioService.listar()) {
        if (f.getId() == id) {
            funcionario = f;
            break;
        }
    }

    if (funcionario == null) {
        responder(exchange, 404, Map.of(
            "message",
            "Funcionário não encontrado."
        ));
        return;
    }

    // O UUID permanece independente da renumeração.
    String uuid = funcionario.getUuid();

    // Remover funcionário e histórico associado.
    boolean removido = presencaService.removerFuncionario(id);

    if (!removido) {
        responder(exchange, 404, Map.of(
            "message",
            "Não foi possível remover o funcionário."
        ));
        return;
    }

    try {

        // Desactivar a conta, caso já exista.
       // Desactivar a conta, caso esteja activa.
if (contaFuncionarioService.temContaAtiva(uuid)) {
    contaFuncionarioService.desativarConta(uuid);
}

    } finally {

        // Invalidar todas as sessões associadas ao funcionário.
        authService.terminarSessoesFuncionario(uuid);
    }

    responder(exchange, 200, Map.of(
        "message",
        "Funcionário removido com sucesso. "
        + "A conta foi desactivada, as sessões foram invalidadas, "
        + "o histórico associado foi eliminado e os restantes "
        + "funcionários foram renumerados."
    ));
}

    // =========================================================
    // OBTER TOKEN
    // =========================================================

    private String obterToken(HttpExchange exchange) {

        String autorizacao = exchange.getRequestHeaders()
            .getFirst("Authorization");

        if (autorizacao == null
                || !autorizacao.regionMatches(
                    true, 0, "Bearer ", 0, 7
                )) {

            return null;
        }

        return autorizacao.substring(7).trim();
    }

    // =========================================================
    // VALIDAR CONTENT TYPE
    // =========================================================

    private void validarContentType(HttpExchange exchange) {

        String contentType = exchange.getRequestHeaders()
            .getFirst("Content-Type");

        if (contentType == null
                || !contentType.split(";")[0].trim()
                    .equalsIgnoreCase("application/json")) {

            throw new UnsupportedMediaTypeException();
        }
    }

    // =========================================================
    // LER CORPO JSON
    // =========================================================

    private Map<String, Object> lerCorpo(
            HttpExchange exchange
    ) throws IOException {

        byte[] bytes = exchange.getRequestBody()
            .readNBytes(LIMITE_CORPO + 1);

        if (bytes.length > LIMITE_CORPO) {
            throw new CorpoExcessivoException();
        }

        if (bytes.length == 0) {
            throw new IllegalArgumentException(
                "O corpo do pedido está vazio."
            );
        }

        String corpo = new String(
            bytes,
            StandardCharsets.UTF_8
        );

        if (corpo.isBlank()) {
            throw new IllegalArgumentException(
                "O corpo do pedido está vazio."
            );
        }

        return JsonUtil.parseObject(corpo);
    }

    // =========================================================
    // OBTER TEXTO
    // =========================================================

    private String obterTexto(
            Map<String, Object> dados,
            String campo
    ) {

        Object valor = dados.get(campo);

        if (!(valor instanceof String)) {
            throw new IllegalArgumentException(
                "O campo " + campo
                + " é obrigatório e deve ser texto."
            );
        }

        return (String) valor;
    }

    // =========================================================
    // OBTER NÚMERO
    // =========================================================

    private double obterNumero(
            Map<String, Object> dados,
            String campo
    ) {

        Object valor = dados.get(campo);

        if (!(valor instanceof Number)) {
            throw new IllegalArgumentException(
                "O campo " + campo
                + " é obrigatório e deve ser numérico."
            );
        }

        double numero = ((Number) valor).doubleValue();

        if (!Double.isFinite(numero)) {
            throw new IllegalArgumentException(
                "O campo " + campo
                + " deve conter um número válido."
            );
        }

        return numero;
    }

    // =========================================================
    // CONVERTER FUNCIONÁRIO PARA JSON
    // =========================================================

    private Map<String, Object> converterFuncionario(
            Funcionario f
    ) {

        Map<String, Object> dados = new LinkedHashMap<>();

        dados.put("id", f.getId());
        dados.put("nome", f.getNome());
        dados.put("bi", f.getBi());
        dados.put("cargo", f.getCargo());
        dados.put("salario", f.getSalario());
        dados.put("telefone", f.getTelefone());
        dados.put("turno", f.getTurno());

        return dados;
    }

    // =========================================================
    // RESPONDER
    // =========================================================

    private void responder(
            HttpExchange exchange,
            int status,
            Object dados
    ) throws IOException {

        byte[] conteudo = JsonUtil.stringify(dados)
            .getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        exchange.getResponseHeaders().set(
            "Cache-Control",
            "no-store"
        );

        exchange.sendResponseHeaders(status, conteudo.length);
        exchange.getResponseBody().write(conteudo);
    }

    // =========================================================
    // EXCEPÇÕES
    // =========================================================

    private static class CorpoExcessivoException
            extends RuntimeException {
    }

    private static class UnsupportedMediaTypeException
            extends RuntimeException {
    }
}