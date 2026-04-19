package backend.src.server;

public class ServidorHotel {
    
}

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