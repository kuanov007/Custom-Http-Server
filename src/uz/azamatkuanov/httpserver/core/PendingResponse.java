package uz.azamatkuanov.httpserver.core;

import java.nio.ByteBuffer;

public record PendingResponse(ByteBuffer buffer, boolean keepAlive) {
}