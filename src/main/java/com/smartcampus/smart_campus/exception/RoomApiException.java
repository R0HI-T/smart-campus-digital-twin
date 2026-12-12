package com.smartcampus.smart_campus.exception;

public class RoomApiException extends RuntimeException {

    private final Code code;

    public RoomApiException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }

    public enum Code {
        DUPLICATE_ROOM_NUMBER,
        ROOM_NOT_FOUND,
        LOCATION_NOT_FOUND,
        UNSUPPORTED_OPERATION
    }
}
