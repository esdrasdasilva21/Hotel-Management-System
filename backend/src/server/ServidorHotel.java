
package backend.src.server;

import backend.src.controllers.AuthController;
import backend.src.controllers.FuncionarioController;
import backend.src.controllers.PresencaController;
import backend.src.controllers.RelatorioController;

import backend.src.services.AuthService;
import backend.src.services.FuncionarioService;
import backend.src.services.PresencaService;
import backend.src.services.RelatorioService;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

public class ServidorHotel {

    private static final int PORTA = 8080;

    public static void main(String[] args) {

        try {
            HttpServer servidor = HttpServer.create(
                new InetSocketAddress(PORTA),
                0
            );

            // Serviços partilhados
            AuthService authService = new AuthService();

            FuncionarioService funcionarioService =
                new FuncionarioService();

            PresencaService presencaService =
                new PresencaService(funcionarioService);

            RelatorioService relatorioService =
                new RelatorioService(
                    funcionarioService,
                    presencaService
                );

            // Controladores
            AuthController authController =
                new AuthController(authService);

            FuncionarioController funcionarioController =
                new FuncionarioController(
                    funcionarioService,
                    authService
                );

            PresencaController presencaController =
                new PresencaController(
                    presencaService,
                    authService
                );

            RelatorioController relatorioController =
                new RelatorioController(
                    relatorioService,
                    authService
                );

            // API de autenticação
            servidor.createContext(
                "/api/auth/login",
                authController::login
            );

            // API de funcionários
            servidor.createContext(
                "/api/funcionarios",
                funcionarioController::tratarPedido
            );

            // API de presenças
            servidor.createContext(
                "/api/presencas",
                presencaController::tratarPedido
            );

            // API de relatórios
            servidor.createContext(
                "/api/relatorio/pdf",
                relatorioController::tratarPedido
            );

            // Frontend
            servidor.createContext(
                "/",
                ServidorHotel::servirFrontend
            );

            servidor.setExecutor(
                Executors.newFixedThreadPool(10)
            );

            servidor.start();

            System.out.println("==================================");
            System.out.println(" HOTEL MANAGEMENT SYSTEM");
            System.out.println(" Servidor iniciado com sucesso!");
            System.out.println("==================================");

            System.out.println(
                "Frontend: http://localhost:" + PORTA
            );

            System.out.println("API Login: /api/auth/login");
            System.out.println("API Funcionários: /api/funcionarios");
            System.out.println("API Presenças: /api/presencas");
            System.out.println("API Relatórios: /api/relatorio/pdf");

        } catch (IOException e) {
            System.err.println(
                "Erro ao iniciar servidor: " + e.getMessage()
            );
        }
    }

    private static void servirFrontend(HttpExchange exchange)
            throws IOException {

        try {
            String metodo = exchange.getRequestMethod();

            if (!"GET".equalsIgnoreCase(metodo)
                    && !"HEAD".equalsIgnoreCase(metodo)) {
                responderTexto(exchange, 405, "Método não permitido.");
                return;
            }

            String caminho = exchange.getRequestURI().getPath();

            if (caminho.equals("/")) {
                caminho = "/index.html";
            }

            Path raiz = Path.of("frontend").toRealPath();

            Path ficheiro = raiz.resolve(
                caminho.substring(1)
            ).normalize();

            if (!ficheiro.startsWith(raiz)
                    || !Files.isRegularFile(ficheiro)) {
                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );
                return;
            }

            String tipo = Files.probeContentType(ficheiro);

            if (tipo == null) {
                tipo = "application/octet-stream";
            }

            byte[] conteudo = Files.readAllBytes(ficheiro);

            exchange.getResponseHeaders().set(
                "Content-Type",
                tipo + (tipo.startsWith("text/")
                    ? "; charset=UTF-8" : "")
            );

            if ("HEAD".equalsIgnoreCase(metodo)) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }

            exchange.sendResponseHeaders(200, conteudo.length);
            exchange.getResponseBody().write(conteudo);

        } catch (IOException e) {
            System.err.println(
                "Erro ao servir frontend: " + e.getMessage()
            );

            if (exchange.getResponseCode() == -1) {
                responderTexto(
                    exchange,
                    500,
                    "Erro interno do servidor."
                );
            }

        } finally {
            exchange.close();
        }
    }

    private static void responderTexto(
            HttpExchange exchange,
            int status,
            String mensagem
    ) throws IOException {

        byte[] conteudo = mensagem.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type",
            "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, conteudo.length);
        exchange.getResponseBody().write(conteudo);
    }
}
