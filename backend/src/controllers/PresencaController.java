
package backend.src.controllers;

import backend.src.models.Presenca;
import backend.src.services.AuthService;
import backend.src.services.PresencaService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PresencaController {

    private static final int LIMITE_CORPO = 65536;

    private static final String ROTA = "/api/presencas";
    private static final String ROTA_PROPRIA = ROTA + "/me";

    private final PresencaService presencaService;
    private final AuthService authService;

    public PresencaController(
            PresencaService presencaService,
            AuthService authService
    ) {
        this.presencaService = presencaService;
        this.authService = authService;
    }

    public void tratarPedido(HttpExchange exchange)
            throws IOException {

        try {

            String metodo = exchange.getRequestMethod();
            String caminho = exchange.getRequestURI().getPath();

            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
                responder(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            if (!caminho.equals(ROTA)
                    && !caminho.startsWith(ROTA + "/")) {

                responder(exchange, 404, Map.of(
                    "message", "Endpoint não encontrado."
                ));
                return;
            }

            /*
             * Funcionário: consultar exclusivamente
             * o próprio histórico de presenças.
             */
            if (caminho.equals(ROTA_PROPRIA)) {

                if (!"GET".equalsIgnoreCase(metodo)) {
                    responder(exchange, 405, Map.of(
                        "message", "Método não permitido."
                    ));
                    return;
                }

                if (!authService.esFuncionario(token)) {
                    responder(exchange, 403, Map.of(
                        "message",
                        "Apenas funcionários podem consultar esta rota."
                    ));
                    return;
                }

                String uuid =
                    authService.obterUuidFuncionario(token);

                if (uuid == null || uuid.isBlank()) {
                    responder(exchange, 403, Map.of(
                        "message",
                        "Não foi possível identificar o funcionário."
                    ));
                    return;
                }

                listarPropriasPresencas(exchange, uuid);
                return;
            }

            /*
             * Todas as restantes operações são exclusivas
             * do administrador.
             */
            if (!authService.esAdministrador(token)) {
                responder(exchange, 403, Map.of(
                    "message",
                    "Não tem permissões para gerir presenças."
                ));
                return;
            }

            if (caminho.equals(ROTA)) {

                if ("GET".equalsIgnoreCase(metodo)) {
                    listar(exchange);
                    return;
                }

                if ("POST".equalsIgnoreCase(metodo)) {
                    registar(exchange);
                    return;
                }

                if ("DELETE".equalsIgnoreCase(metodo)) {
                    eliminarHistorico(exchange);
                    return;
                }

                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));

                return;
            }

            if ("DELETE".equalsIgnoreCase(metodo)) {
                eliminarPresenca(exchange, caminho);
                return;
            }

            responder(exchange, 405, Map.of(
                "message", "Método não permitido."
            ));

        } catch (UnsupportedMediaTypeException e) {

            responder(exchange, 415, Map.of(
                "message", e.getMessage()
            ));

        } catch (IllegalArgumentException e) {

            responder(exchange, 400, Map.of(
                "message", e.getMessage()
            ));

        } catch (IllegalStateException e) {

            System.err.println(
                "Erro no serviço de presenças: "
                + e.getClass().getSimpleName()
            );

            responder(exchange, 500, Map.of(
                "message",
                "Erro ao processar o histórico de presenças."
            ));

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação nas presenças: "
                + e.getClass().getSimpleName()
            );

            throw e;

        } catch (RuntimeException e) {

            System.err.println(
                "Erro interno nas presenças: "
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

    /*
     * Consulta exclusiva do histórico do funcionário autenticado.
     */
    private void listarPropriasPresencas(
            HttpExchange exchange,
            String uuid
    ) throws IOException {

        List<Map<String, Object>> resposta =
            new ArrayList<>();

        for (Presenca p :
                presencaService.listarPorFuncionarioUuid(uuid)) {

            resposta.add(converterPresenca(p));
        }

        responder(exchange, 200, resposta);
    }

    /*
     * Consulta administrativa de todo o histórico.
     */
    private void listar(HttpExchange exchange)
            throws IOException {

        List<Map<String, Object>> resposta =
            new ArrayList<>();

        for (Presenca p : presencaService.listar()) {
            resposta.add(converterPresenca(p));
        }

        responder(exchange, 200, resposta);
    }

    private void registar(HttpExchange exchange)
            throws IOException {

        Map<String, Object> dados = lerCorpo(exchange);

        Object idValor = dados.get("idFuncionario");
        Object estadoValor = dados.get("estado");

        if (!(idValor instanceof Number)) {
            throw new IllegalArgumentException(
                "O identificador do funcionário é obrigatório."
            );
        }

        double numero = ((Number) idValor).doubleValue();

        if (!Double.isFinite(numero)
                || numero <= 0
                || numero != Math.rint(numero)
                || numero > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                "Identificador de funcionário inválido."
            );
        }

        if (!(estadoValor instanceof String)) {
            throw new IllegalArgumentException(
                "O estado da presença é obrigatório."
            );
        }

        int idFuncionario = (int) numero;

        String estado = (String) estadoValor;

        Presenca presenca = presencaService.registar(
            idFuncionario,
            estado
        );

        responder(exchange, 201, Map.of(
            "message", "Presença registada com sucesso.",
            "presenca", converterPresenca(presenca)
        ));
    }

    private void eliminarHistorico(HttpExchange exchange)
            throws IOException {

        presencaService.eliminarHistorico();

        responder(exchange, 200, Map.of(
            "message",
            "Histórico de presenças eliminado com sucesso."
        ));
    }

    private void eliminarPresenca(
            HttpExchange exchange,
            String caminho
    ) throws IOException {

        String valorId = caminho.substring(
            (ROTA + "/").length()
        );

        if (!valorId.matches("[1-9][0-9]*")) {
            responder(exchange, 400, Map.of(
                "message", "Identificador de presença inválido."
            ));
            return;
        }

        int id;

        try {
            id = Integer.parseInt(valorId);

        } catch (NumberFormatException e) {
            responder(exchange, 400, Map.of(
                "message", "Identificador de presença inválido."
            ));
            return;
        }

        boolean removida =
            presencaService.removerPresenca(id);

        if (!removida) {
            responder(exchange, 404, Map.of(
                "message", "Presença não encontrada."
            ));
            return;
        }

        responder(exchange, 200, Map.of(
            "message", "Presença eliminada com sucesso.",
            "id", id
        ));
    }

    private String obterToken(HttpExchange exchange) {

        String autorizacao = exchange.getRequestHeaders()
            .getFirst("Authorization");

        if (autorizacao == null
                || !autorizacao.startsWith("Bearer ")) {
            return null;
        }

        return autorizacao.substring(7).trim();
    }

    private Map<String, Object> lerCorpo(HttpExchange exchange)
            throws IOException {

        validarContentType(exchange);

        byte[] bytes = exchange.getRequestBody()
            .readNBytes(LIMITE_CORPO + 1);

        if (bytes.length > LIMITE_CORPO) {
            throw new IllegalArgumentException(
                "O corpo do pedido é demasiado grande."
            );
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

    private void validarContentType(HttpExchange exchange) {

        String contentType = exchange.getRequestHeaders()
            .getFirst("Content-Type");

        if (contentType == null
                || !contentType.split(";")[0].trim()
                    .equalsIgnoreCase("application/json")) {

            throw new UnsupportedMediaTypeException(
                "O pedido deve utilizar application/json."
            );
        }
    }

    private Map<String, Object> converterPresenca(Presenca p) {

        Map<String, Object> dados = new LinkedHashMap<>();

        dados.put("id", p.getId());
        dados.put("idFuncionario", p.getIdFuncionario());
        dados.put("nomeFuncionario", p.getNomeFuncionario());
        dados.put("estado", p.getEstado());
        dados.put("dataHora", p.getDataHora());

        return dados;
    }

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

        exchange.getResponseHeaders().set(
            "X-Content-Type-Options",
            "nosniff"
        );

        exchange.sendResponseHeaders(
            status,
            conteudo.length
        );

        exchange.getResponseBody().write(conteudo);
    }

    private static class UnsupportedMediaTypeException
            extends RuntimeException {

        private UnsupportedMediaTypeException(String mensagem) {
            super(mensagem);
        }
    }
}
