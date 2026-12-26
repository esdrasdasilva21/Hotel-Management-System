
package backend.src.server;

import backend.src.controllers.AuthController;
import backend.src.controllers.FuncionarioController;
import backend.src.controllers.PresencaController;
import backend.src.controllers.RelatorioController;

import backend.src.services.ContaFuncionarioService;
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
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServidorHotel {

    private static final int PORTA = 8080;

    public static void main(String[] args) {

        ExecutorService executor = null;

        try {
            HttpServer servidor = HttpServer.create(
                new InetSocketAddress(PORTA),
                0
            );

            // =================================================
            // SERVIÇOS PARTILHADOS
            // =================================================

            FuncionarioService funcionarioService =
                new FuncionarioService();

            ContaFuncionarioService contaFuncionarioService =
                new ContaFuncionarioService(funcionarioService);

            AuthService authService =
                new AuthService(contaFuncionarioService);

            PresencaService presencaService =
                new PresencaService(funcionarioService);

            RelatorioService relatorioService =
                new RelatorioService(
                    funcionarioService,
                    presencaService
                );

            // =================================================
            // CONTROLADORES
            // =================================================

            AuthController authController =
                new AuthController(
                    authService,
                    contaFuncionarioService
                );

            FuncionarioController funcionarioController =
    new FuncionarioController(
        funcionarioService,
        presencaService,
        authService,
        contaFuncionarioService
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

            // =================================================
            // API DE AUTENTICAÇÃO
            // =================================================

                       servidor.createContext(
                "/api/auth/login",
                authController::login
            );

            servidor.createContext(
                "/api/auth/logout",
                authController::logout
            );
            servidor.createContext(
                "/api/auth/ativar",
                authController::ativar
            );

            servidor.createContext(
                "/api/auth/ativacoes",
                authController::emitirAtivacao
            );
            servidor.createContext(
    "/api/auth/credenciais",
    authController::alterarCredenciais
);

            // =================================================
            // API DE FUNCIONÁRIOS
            // =================================================

            servidor.createContext(
                "/api/funcionarios",
                funcionarioController::tratarPedido
            );

            // =================================================
            // API DE PRESENÇAS
            // =================================================

            servidor.createContext(
                "/api/presencas",
                presencaController::tratarPedido
            );
            servidor.createContext(
                "/api/auth/contas/desativar",
                authController::desativarConta
            );

            servidor.createContext(
                "/api/auth/contas",
                authController::listarContas
            );
            // =================================================
            // API DE RELATÓRIOS
            // =================================================

            servidor.createContext(
                "/api/relatorio/pdf",
                relatorioController::tratarPedido
            );

            // =================================================
            // FRONTEND
            // =================================================

            servidor.createContext(
                "/",
                ServidorHotel::servirFrontend
            );

            // =================================================
            // EXECUTOR DE PEDIDOS HTTP
            // =================================================

            executor = Executors.newFixedThreadPool(10);

            servidor.setExecutor(executor);

            servidor.start();

            ExecutorService executorFinal = executor;

            // =================================================
            // ENCERRAMENTO CONTROLADO
            // =================================================

            Runtime.getRuntime().addShutdownHook(
                new Thread(() -> {

                    System.out.println(
                        "A encerrar o servidor..."
                    );

                    servidor.stop(1);
                    executorFinal.shutdown();

                    System.out.println(
                        "Servidor encerrado."
                    );

                }, "hotel-shutdown")
            );

            // =================================================
            // INFORMAÇÕES DO SERVIDOR
            // =================================================

            System.out.println("==================================");
            System.out.println(" HOTEL MANAGEMENT SYSTEM");
            System.out.println(" Servidor iniciado com sucesso!");
            System.out.println("==================================");

            System.out.println(
                "Frontend: http://localhost:" + PORTA
            );

            System.out.println(
                "API Login: /api/auth/login"
            );

            System.out.println(
                "API Activação: /api/auth/ativar"
            );

            System.out.println(
                "API Emissão de códigos: /api/auth/ativacoes"
            );

            System.out.println(
                "API Funcionários: /api/funcionarios"
            );

            System.out.println(
                "API Presenças: /api/presencas"
            );

            System.out.println(
                "API Relatórios: /api/relatorio/pdf"
            );

        } catch (IOException e) {

            if (executor != null) {
                executor.shutdown();
            }

            System.err.println(
                "Erro ao iniciar servidor: " + e.getMessage()
            );

        }
    }

    // =========================================================
    // SERVIR FICHEIROS DO FRONTEND
    // =========================================================

    private static void servirFrontend(HttpExchange exchange)
            throws IOException {

        try {
            String metodo = exchange.getRequestMethod();

            if (!"GET".equalsIgnoreCase(metodo)
                    && !"HEAD".equalsIgnoreCase(metodo)) {

                exchange.getResponseHeaders().set(
                    "Allow",
                    "GET, HEAD"
                );

                responderTexto(
                    exchange,
                    405,
                    "Método não permitido."
                );

                return;
            }

            String caminho = exchange.getRequestURI().getPath();

            if (caminho.equals("/")) {
                caminho = "/index.html";
            }

            Path raiz = Path.of("frontend").toRealPath();

            Path relativo;

            try {
                relativo = Path.of(
                    caminho.substring(1)
                ).normalize();

            } catch (InvalidPathException e) {

                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );

                return;
            }

            // Impedir caminhos absolutos e travessia de directórios.
            if (relativo.isAbsolute()
                    || relativo.startsWith("..")) {

                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );

                return;
            }

            Path ficheiro = raiz.resolve(relativo).normalize();

            if (!ficheiro.startsWith(raiz)
                    || !Files.exists(
                        ficheiro,
                        LinkOption.NOFOLLOW_LINKS
                    )) {

                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );

                return;
            }

            // Resolver links simbólicos e validar o destino real.
            Path ficheiroReal = ficheiro.toRealPath();

            if (!ficheiroReal.startsWith(raiz)
                    || !Files.isRegularFile(ficheiroReal)) {

                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );

                return;
            }

            String tipo = Files.probeContentType(ficheiroReal);

            if (tipo == null) {
                tipo = "application/octet-stream";
            }

            long tamanho = Files.size(ficheiroReal);

            // Cabeçalhos de segurança.
            exchange.getResponseHeaders().set(
                "Content-Type",
                tipo + (tipo.startsWith("text/")
                    ? "; charset=UTF-8" : "")
            );

            exchange.getResponseHeaders().set(
                "X-Content-Type-Options",
                "nosniff"
            );

            exchange.getResponseHeaders().set(
                "Referrer-Policy",
                "strict-origin-when-cross-origin"
            );

            exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
            );

            // HEAD devolve os cabeçalhos sem conteúdo.
            if ("HEAD".equalsIgnoreCase(metodo)) {

                exchange.getResponseHeaders().set(
                    "Content-Length",
                    String.valueOf(tamanho)
                );

                exchange.sendResponseHeaders(200, -1);

                return;
            }

            // Transmitir o ficheiro sem o carregar integralmente
            // para a memória.
            try (var entrada = Files.newInputStream(ficheiroReal)) {

                exchange.sendResponseHeaders(200, tamanho);

                entrada.transferTo(
                    exchange.getResponseBody()
                );
            }

        } catch (NoSuchFileException e) {

            if (exchange.getResponseCode() == -1) {
                responderTexto(
                    exchange,
                    404,
                    "404 - Página não encontrada."
                );
            }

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

            } else {
                throw e;
            }

        } finally {
            exchange.close();
        }
    }

    // =========================================================
    // RESPONDER COM TEXTO
    // =========================================================

    private static void responderTexto(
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

        exchange.getResponseHeaders().set(
            "X-Content-Type-Options",
            "nosniff"
        );

        exchange.getResponseHeaders().set(
            "Cache-Control",
            "no-store"
        );

        exchange.sendResponseHeaders(
            status,
            conteudo.length
        );

        exchange.getResponseBody().write(conteudo);
    }
}