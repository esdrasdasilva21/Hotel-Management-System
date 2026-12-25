
package backend.src.controllers;

import backend.src.services.AuthService;
import backend.src.services.RelatorioService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class RelatorioController {

    private final RelatorioService relatorioService;
    private final AuthService authService;

    public RelatorioController(
            RelatorioService relatorioService,
            AuthService authService
    ) {
        this.relatorioService = relatorioService;
        this.authService = authService;
    }

    public void tratarPedido(HttpExchange exchange)
            throws IOException {

        try {

            String metodo = exchange.getRequestMethod();

            if (!"GET".equalsIgnoreCase(metodo)) {
                responderJson(exchange, 405, Map.of(
                    "message", "Método não permitido."
                ));
                return;
            }

            String token = obterToken(exchange);

            /*
             * Primeiro: validar a sessão.
             */
            if (!authService.validarToken(token)) {
                responderJson(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            /*
             * Segundo: verificar o perfil.
             * Apenas o administrador pode gerar relatórios.
             */
            if (!authService.esAdministrador(token)) {
                responderJson(exchange, 403, Map.of(
                    "message",
                    "Não tem permissões para consultar relatórios gerais."
                ));
                return;
            }

            /*
             * Terceiro: gerar o PDF apenas após
             * a autorização do administrador.
             */
            byte[] pdf = relatorioService.gerarPDF();

            exchange.getResponseHeaders().set(
                "Content-Type",
                "application/pdf"
            );

            exchange.getResponseHeaders().set(
                "Content-Disposition",
                "attachment; filename=\"relatorio_hotel.pdf\""
            );

            exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
            );

            exchange.getResponseHeaders().set(
                "X-Content-Type-Options",
                "nosniff"
            );

            exchange.sendResponseHeaders(200, pdf.length);

            exchange.getResponseBody().write(pdf);

        } catch (IOException e) {

            System.err.println(
                "Erro de comunicação ou geração do PDF: "
                + e.getClass().getSimpleName()
            );

            if (exchange.getResponseCode() == -1) {
                responderJson(exchange, 500, Map.of(
                    "message",
                    "Erro ao gerar o relatório PDF."
                ));
            }

        } catch (RuntimeException e) {

            System.err.println(
                "Erro interno no relatório: "
                + e.getClass().getSimpleName()
            );

            if (exchange.getResponseCode() == -1) {
                responderJson(exchange, 500, Map.of(
                    "message",
                    "Erro interno ao gerar o relatório."
                ));
            }

        } finally {
            exchange.close();
        }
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

    private void responderJson(
            HttpExchange exchange,
            int status,
            Map<String, Object> dados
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

        exchange.sendResponseHeaders(status, conteudo.length);

        exchange.getResponseBody().write(conteudo);
    }
}
