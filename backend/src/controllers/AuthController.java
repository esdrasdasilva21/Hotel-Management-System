package backend.src.controllers;



package backend.src.controllers;

import backend.src.services.AuthService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public void login(HttpExchange exchange) throws IOException {

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            responder(exchange, 405, Map.of(
                "message", "Método não permitido."
            ));
            return;
        }

        try {
            String corpo = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
            );

            Map<String, Object> dados = JsonUtil.parseObject(corpo);

            Object usuarioObj = dados.get("usuario");
            Object senhaObj = dados.get("senha");

            String usuario = usuarioObj instanceof String
                ? (String) usuarioObj : null;

            String senha = senhaObj instanceof String
                ? (String) senhaObj : null;

            String token = authService.autenticar(usuario, senha);

            if (token == null) {
                responder(exchange, 401, Map.of(
                    "message", "Utilizador ou palavra-passe incorrectos."
                ));
                return;
            }

            Map<String, Object> resposta = new LinkedHashMap<>();
            resposta.put("token", token);
            resposta.put("usuario", usuario);

            responder(exchange, 200, resposta);

        } catch (IllegalArgumentException e) {
            responder(exchange, 400, Map.of(
                "message", "Pedido JSON inválido."
            ));
        }
    }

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

        exchange.sendResponseHeaders(status, resposta.length);
        exchange.getResponseBody().write(resposta);
        exchange.close();
    }
}
