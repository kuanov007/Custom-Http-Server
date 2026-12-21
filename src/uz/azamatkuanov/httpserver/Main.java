package uz.azamatkuanov.httpserver;

import uz.azamatkuanov.httpserver.core.HttpServer;

public class Main {
    private static final int PORT = 8080;

    public static void main(String[] args) {
        HttpServer server = new HttpServer(PORT);
        server.start();
    }
}