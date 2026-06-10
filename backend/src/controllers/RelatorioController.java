
package backend.src.controllers;

import backend.src.services.AuthService;
import backend.src.services.RelatorioService;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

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
                responderTexto(
                    exchange,
                    405,
                    "Método não permitido."
                );
                return;
            }

            String autorizacao = exchange.getRequestHeaders()
                .getFirst("Authorization");

            if (autorizacao == null
                    || !autorizacao.startsWith("Bearer ")) {

                responderTexto(
                    exchange,
                    401,
                    "Autenticação necessária."
                );
                return;
            }

            String token = autorizacao.substring(7).trim();

            if (!authService.validarToken(token)) {

                responderTexto(
                    exchange,
                    401,
                    "Sessão inválida ou expirada."
                );
                return;
            }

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

            exchange.sendResponseHeaders(200, pdf.length);

            exchange.getResponseBody().write(pdf);

        } catch (IOException e) {

            if (exchange.getResponseCode() == -1) {
                responderTexto(
                    exchange,
                    500,
                    "Erro ao gerar o relatório PDF."
                );
            }

            System.err.println(
                "Erro no relatório PDF: " + e.getMessage()
            );

        } catch (RuntimeException e) {

            System.err.println(
                "Erro interno no relatório: " + e.getMessage()
            );

            if (exchange.getResponseCode() == -1) {
                responderTexto(
                    exchange,
                    500,
                    "Erro interno ao gerar o relatório."
                );
            }

        } finally {
            exchange.close();
        }
    }

    private void responderTexto(
            HttpExchange exchange,
            int status,
            String mensagem
    ) throws IOException {

        byte[] conteudo = mensagem.getBytes(
            StandardCharsets.UTF_8
        );

        exchange.getResponseHeaders().set(
            "Content-Type",
            "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, conteudo.length);

        exchange.getResponseBody().write(conteudo);
    }
}
