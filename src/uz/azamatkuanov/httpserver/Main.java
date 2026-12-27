package uz.azamatkuanov.httpserver;

import uz.azamatkuanov.httpserver.core.HttpServer;
import uz.azamatkuanov.httpserver.core.ServerConfig;

public class Main {
    private static final int PORT = 8080;

    public static void main(String[] args) {
        ServerConfig config = ServerConfig.load("server.properties");
        HttpServer server = new HttpServer(config);
        server.start();
    }
}