
package backend.src.controllers;

import backend.src.services.AuthService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

public class AuthController {

    private static final int LIMITE_CORPO = 16 * 1024;

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public void login(HttpExchange exchange) throws IOException {

        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                responder(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String contentType = exchange.getRequestHeaders()
                .getFirst("Content-Type");

            if (contentType == null
                    || !contentType.split(";")[0].trim()
                        .equalsIgnoreCase("application/json")) {

                responder(exchange, 415, Map.of(
                    "message", "O pedido deve utilizar application/json."
                ));
                return;
            }

            long tamanho = exchange.getRequestHeaders()
                .getFirst("Content-Length") == null
                ? -1
                : obterContentLength(exchange);

            if (tamanho > LIMITE_CORPO) {
                responder(exchange, 413, Map.of(
                    "message", "O pedido excede o tamanho permitido."
                ));
                return;
            }

            byte[] corpoBytes = lerCorpoLimitado(
                exchange.getRequestBody()
            );

            if (corpoBytes.length == 0) {
                responder(exchange, 400, Map.of(
                    "message", "O corpo do pedido está vazio."
                ));
                return;
            }

            String corpo = new String(
                corpoBytes,
                StandardCharsets.UTF_8
            );

            Map<String, Object> dados =
                JsonUtil.parseObject(corpo);

            Object usuarioObj = dados.get("usuario");
            Object senhaObj = dados.get("senha");

         if (!(usuarioObj instanceof String)
        || !(senhaObj instanceof String)) {

    throw new IllegalArgumentException(
        "Os campos utilizador e palavra-passe são obrigatórios."
    );
}

String usuario = (String) usuarioObj;
String senha = (String) senhaObj;

if (usuario.isBlank() || senha.isEmpty()) {
    throw new IllegalArgumentException(
        "Os campos utilizador e palavra-passe são obrigatórios."
    );
}

            String token = authService.autenticar(
                usuario,
                senha
            );

            if (token == null) {
                responder(exchange, 401, Map.of(
                    "message",
                    "Utilizador ou palavra-passe incorrectos."
                ));
                return;
            }

            Map<String, Object> resposta = new LinkedHashMap<>();

            resposta.put("token", token);
            resposta.put("usuario", usuario);

            responder(exchange, 200, resposta);

        } catch (CorpoExcessivoException e) {

            if (exchange.getResponseCode() == -1) {
                responder(exchange, 413, Map.of(
                    "message", "O pedido excede o tamanho permitido."
                ));
            }

        } catch (IllegalArgumentException e) {

            if (exchange.getResponseCode() == -1) {
                responder(exchange, 400, Map.of(
                    "message", "Pedido JSON inválido."
                ));
            }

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

            if (exchange.getResponseCode() == -1) {
                responder(exchange, 500, Map.of(
                    "message", "Erro interno do servidor."
                ));
            }

        } finally {
            exchange.close();
        }
    }

    private long obterContentLength(HttpExchange exchange) {

        String valor = exchange.getRequestHeaders()
            .getFirst("Content-Length");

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

    private static class CorpoExcessivoException
            extends IllegalArgumentException {

        private CorpoExcessivoException() {
            super("Corpo do pedido demasiado grande.");
        }
    }
}
