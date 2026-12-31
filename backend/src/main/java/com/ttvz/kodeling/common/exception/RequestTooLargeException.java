package com.ttvz.kodeling.common.exception;

import java.io.IOException;

/** The body went over the limit while it was being read (RequestBodyLimitFilter). */
public class RequestTooLargeException extends IOException {

    public RequestTooLargeException() {
        super("The request body is too large");
    }
}
