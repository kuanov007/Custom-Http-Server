package uz.azamatkuanov.httpserver.routing;

import uz.azamatkuanov.httpserver.http.HttpRequest;
import uz.azamatkuanov.httpserver.http.HttpResponse;

import java.nio.ByteBuffer;

public class Router {

    private StaticFileHandler staticFileHandler;

    public Router() {
        staticFileHandler = new StaticFileHandler("public");
    }

    public Router(String publicDir) {
        staticFileHandler = new StaticFileHandler(publicDir);
    }

    public ByteBuffer route(HttpRequest request, boolean keepAlive) {
        String method = request.method();
        String path = request.path();

        if ("/favicon.ico".equals(path)) {
            return HttpResponse.build(204, "No Content", "text/plain", "", keepAlive);
        }

        if ("HEAD".equals(method)) {
            return HttpResponse.buildHeadOk(keepAlive);
        }

        if ("GET".equals(request.method())) {
            ByteBuffer staticResponse = staticFileHandler.serve(request, keepAlive);
            if (staticResponse != null) {
                return staticResponse;
            }
        }

        String body = method + " " + path + " ishlayapti! (Keep-Alive: " + keepAlive + ")";
        return HttpResponse.build(200, "OK", "text/plain; charset=UTF-8", body, keepAlive);
    }
}