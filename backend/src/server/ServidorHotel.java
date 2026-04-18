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

