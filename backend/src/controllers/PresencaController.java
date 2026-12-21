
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

            if (!"/api/presencas".equals(caminho)) {
                responder(exchange, 404, Map.of(
                    "message", "Endpoint não encontrado."
                ));
                return;
            }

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

        } catch (IllegalArgumentException e) {
            responder(exchange, 400, Map.of(
                "message", e.getMessage()
            ));

        } catch (IllegalStateException e) {
            responder(exchange, 500, Map.of(
                "message", e.getMessage()
            ));

        } catch (IOException e) {
            responder(exchange, 500, Map.of(
                "message", "Erro ao processar o pedido de presenças."
            ));
        }
    }

    private void listar(HttpExchange exchange)
            throws IOException {

        List<Map<String, Object>> resposta = new ArrayList<>();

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

        if (!(estadoValor instanceof String)) {
            throw new IllegalArgumentException(
                "O estado da presença é obrigatório."
            );
        }

        int idFuncionario =
            ((Number) idValor).intValue();

        Presenca presenca = presencaService.registar(
            idFuncionario,
            (String) estadoValor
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
            "message", "Histórico de presenças eliminado com sucesso."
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

        byte[] bytes = exchange.getRequestBody()
            .readNBytes(65537);

        if (bytes.length > 65536) {
            throw new IllegalArgumentException(
                "O corpo do pedido é demasiado grande."
            );
        }

        String corpo = new String(
            bytes,
            StandardCharsets.UTF_8
        );

        return JsonUtil.parseObject(corpo);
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

        exchange.sendResponseHeaders(status, conteudo.length);
        exchange.getResponseBody().write(conteudo);
        exchange.close();
    }
}
