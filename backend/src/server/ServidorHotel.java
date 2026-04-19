package backend.src.server;


import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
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

            servidor.createContext("/", exchange -> {
                try {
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

                        byte[] erro = "404 - Página não encontrada"
                            .getBytes();

                        exchange.sendResponseHeaders(404, erro.length);
                        exchange.getResponseBody().write(erro);
                        exchange.close();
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

                    exchange.sendResponseHeaders(200, conteudo.length);
                    exchange.getResponseBody().write(conteudo);

                } catch (IOException e) {
                    e.printStackTrace();
                } finally {
                    exchange.close();
                }
            });

            servidor.setExecutor(
                Executors.newFixedThreadPool(10)
            );

            servidor.start();

            System.out.println("==================================");
            System.out.println(" HOTEL MANAGEMENT SYSTEM");
            System.out.println(" Servidor iniciado com sucesso!");
            System.out.println("==================================");
            System.out.println(
                "Endereço: http://localhost:" + PORTA
            );

        } catch (IOException e) {
            System.err.println(
                "Erro ao iniciar servidor: " + e.getMessage()
            );
        }
    }
}
